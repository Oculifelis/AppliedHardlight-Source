package dev.oculifelis.appliedhardlight.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared ownership of projected cells in this dimension, including cells in unloaded chunks. */
public final class BridgeClaims extends SavedData {
    /** Owners of each cell in the order they claimed it: the first one decides what the cell is. */
    private final Map<BlockPos, Set<BlockPos>> ownersByTile = new HashMap<>();
    /** Released tiles in chunks that were not loaded, kept by chunk so the tick checks one entry per chunk. */
    private final Map<Long, Set<BlockPos>> pendingByChunk = new HashMap<>();

    private void addPending(BlockPos tile) {
        pendingByChunk.computeIfAbsent(ChunkPos.pack(tile), k -> new HashSet<>()).add(tile.immutable());
    }

    private boolean removePending(BlockPos tile) {
        long key = ChunkPos.pack(tile);
        Set<BlockPos> set = pendingByChunk.get(key);
        if (set == null || !set.remove(tile)) return false;
        if (set.isEmpty()) pendingByChunk.remove(key);
        return true;
    }

    /** Tiles waiting for their chunk to load before they are removed. */
    public int pendingCount() {
        int n = 0;
        for (Set<BlockPos> set : pendingByChunk.values()) n += set.size();
        return n;
    }

    /** Chunks holding tiles that wait for removal. */
    public int pendingChunkCount() {
        return pendingByChunk.size();
    }

    public void claim(BlockPos projector, BlockPos tile) {
        boolean added = ownersByTile.computeIfAbsent(tile, ignored -> new LinkedHashSet<>()).add(projector);
        boolean canceledRemoval = removePending(tile);
        if (added || canceledRemoval) {
            setDirty();
        }
    }

    /** The projector that decides a cell's block and who may pass it: the first to claim it that has not let go. */
    @Nullable
    public BlockPos decider(BlockPos tile) {
        Set<BlockPos> owners = ownersByTile.get(tile);
        return owners == null || owners.isEmpty() ? null : owners.iterator().next();
    }

    public void release(ServerLevel level, BlockPos projector, BlockPos tile) {
        Set<BlockPos> owners = ownersByTile.get(tile);
        if (owners == null || !owners.remove(projector)) {
            return;
        }
        setDirty();
        if (!owners.isEmpty()) {
            return;
        }

        ownersByTile.remove(tile);
        if (level.isLoaded(tile)) {
            removeTile(level, tile);
        } else {
            addPending(tile);
        }
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % 20L == 0L) {
            get(level).removeLoadedTiles(level);
        }
    }

    private void removeLoadedTiles(ServerLevel level) {
        var iterator = pendingByChunk.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            long key = entry.getKey();
            if (!level.hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key))) continue;
            iterator.remove();
            for (BlockPos tile : entry.getValue()) removeTile(level, tile);
            setDirty();
        }
    }

    private static void removeTile(ServerLevel level, BlockPos tile) {
        if (isProjectedCell(level.getBlockState(tile))) {
            level.setBlock(tile, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Any block a projector puts down: bridge tiles and field cells. */
    public static boolean isProjectedCell(net.minecraft.world.level.block.state.BlockState st) {
        return (AHBlocks.HARDLIGHT_TILE.isBound() && st.is(AHBlocks.HARDLIGHT_TILE.get()))
                || (AHBlocks.HARDLIGHT_BARRIER.isBound() && st.is(AHBlocks.HARDLIGHT_BARRIER.get()));
    }

    private record Entry(BlockPos tile, List<BlockPos> owners) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("tile").forGetter(Entry::tile),
                BlockPos.CODEC.listOf().fieldOf("owners").forGetter(Entry::owners)
        ).apply(instance, Entry::new));
    }

    private static final Codec<List<Entry>> ENTRIES = Entry.CODEC.listOf();

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>(ownersByTile.size() + pendingCount());
        ownersByTile.forEach((tile, owners) -> entries.add(new Entry(tile, List.copyOf(owners))));
        pendingByChunk.values().forEach(set -> set.forEach(tile -> entries.add(new Entry(tile, List.of()))));
        return entries;
    }

    private static BridgeClaims load(List<Entry> entries) {
        BridgeClaims claims = new BridgeClaims();
        for (Entry entry : entries) {
            if (entry.owners().isEmpty()) {
                claims.addPending(entry.tile());
            } else {
                claims.ownersByTile.put(entry.tile(), new LinkedHashSet<>(entry.owners()));
            }
        }
        return claims;
    }

    private static final SavedDataType<BridgeClaims> TYPE = new SavedDataType<>(
            AppliedHardlightMod.id("bridge_claims"), BridgeClaims::new,
            ENTRIES.xmap(BridgeClaims::load, BridgeClaims::entries).fieldOf("entries").codec());

    public static BridgeClaims get(ServerLevel level) {
        SavedDataStorage storage = level.getDataStorage();
        BridgeClaims claims = storage.get(TYPE);
        if (claims == null) {
            claims = importLegacy(level);
            storage.set(TYPE, claims);
        }
        return claims;
    }

    /** Claims a 1.21.1 world saved under the old file name, so tiles waiting for removal there still go away. */
    private static BridgeClaims importLegacy(ServerLevel level) {
        Path data = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("data");
        for (Path file : List.of(data.resolve(LEGACY_FILE), data.resolve("minecraft").resolve(LEGACY_FILE))) {
            if (!Files.isRegularFile(file)) continue;
            try {
                CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data");
                Tag entries = tag.get("entries");
                if (entries == null) continue;
                return ENTRIES.parse(NbtOps.INSTANCE, entries)
                        .resultOrPartial(AppliedHardlightMod.LOGGER::error)
                        .map(BridgeClaims::load)
                        .orElseGet(BridgeClaims::new);
            } catch (Exception e) {
                AppliedHardlightMod.LOGGER.warn("Could not read old bridge claims from {}", file, e);
            }
        }
        return new BridgeClaims();
    }

    private static final String LEGACY_FILE = "appliedhardlight_bridge_claims.dat";
}
