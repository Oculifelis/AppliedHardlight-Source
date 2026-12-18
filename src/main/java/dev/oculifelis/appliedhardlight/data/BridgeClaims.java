package dev.oculifelis.appliedhardlight.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared ownership of projected cells in this dimension, including cells in unloaded chunks. */
public final class BridgeClaims extends SavedData {
    private final Map<BlockPos, Set<BlockPos>> ownersByTile = new HashMap<>();
    private final Set<BlockPos> pendingRemoval = new HashSet<>();

    public void claim(BlockPos projector, BlockPos tile) {
        boolean added = ownersByTile.computeIfAbsent(tile, ignored -> new HashSet<>()).add(projector);
        boolean canceledRemoval = pendingRemoval.remove(tile);
        if (added || canceledRemoval) {
            setDirty();
        }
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
            pendingRemoval.add(tile);
        }
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % 20L == 0L) {
            get(level).removeLoadedTiles(level);
        }
    }

    private void removeLoadedTiles(ServerLevel level) {
        var iterator = pendingRemoval.iterator();
        while (iterator.hasNext()) {
            BlockPos tile = iterator.next();
            if (level.isLoaded(tile)) {
                iterator.remove();
                removeTile(level, tile);
                setDirty();
            }
        }
    }

    private static void removeTile(ServerLevel level, BlockPos tile) {
        if (isProjectedCell(level.getBlockState(tile))) {
            level.setBlock(tile, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** Any block a projector or barrier puts down: bridge tiles, ramp cells and barrier field cells. */
    public static boolean isProjectedCell(net.minecraft.world.level.block.state.BlockState st) {
        return (AHBlocks.HARDLIGHT_TILE.isBound() && st.is(AHBlocks.HARDLIGHT_TILE.get()))
                || (AHBlocks.HARDLIGHT_RAMP.isBound() && st.is(AHBlocks.HARDLIGHT_RAMP.get()))
                || (AHBlocks.HARDLIGHT_FIELD.isBound() && st.is(AHBlocks.HARDLIGHT_FIELD.get()));
    }

    private record Entry(BlockPos tile, List<BlockPos> owners) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("tile").forGetter(Entry::tile),
                BlockPos.CODEC.listOf().fieldOf("owners").forGetter(Entry::owners)
        ).apply(instance, Entry::new));
    }

    private static final Codec<List<Entry>> ENTRIES = Entry.CODEC.listOf();

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>(ownersByTile.size() + pendingRemoval.size());
        ownersByTile.forEach((tile, owners) -> entries.add(new Entry(tile, List.copyOf(owners))));
        pendingRemoval.forEach(tile -> entries.add(new Entry(tile, List.of())));
        return entries;
    }

    private static BridgeClaims load(List<Entry> entries) {
        BridgeClaims claims = new BridgeClaims();
        for (Entry entry : entries) {
            if (entry.owners().isEmpty()) {
                claims.pendingRemoval.add(entry.tile());
            } else {
                claims.ownersByTile.put(entry.tile(), new HashSet<>(entry.owners()));
            }
        }
        return claims;
    }

    private static final SavedData.Factory<BridgeClaims> FACTORY =
            new SavedData.Factory<>(BridgeClaims::new, BridgeClaims::read, null);

    public static BridgeClaims get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "appliedhardlight_bridge_claims");
    }

    private static BridgeClaims read(CompoundTag tag, HolderLookup.Provider registries) {
        return ENTRIES.parse(NbtOps.INSTANCE, tag.getList("entries", Tag.TAG_COMPOUND))
                .resultOrPartial(AppliedHardlightMod.LOGGER::error)
                .map(BridgeClaims::load)
                .orElseGet(BridgeClaims::new);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("entries", ENTRIES.encodeStart(NbtOps.INSTANCE, entries()).getOrThrow());
        return tag;
    }
}
