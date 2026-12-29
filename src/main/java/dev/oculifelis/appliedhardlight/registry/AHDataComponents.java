package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.PosTag;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** What the Optic Linker, the Prism Theme Card and a Memory Card remember. Each value is one key in the item's NBT. */
public final class AHDataComponents {
    /** One value in an item's NBT, or in the data a Memory Card holds. A missing or broken entry reads as null. */
    public static final class Key<T> {
        private final String name;
        private final BiFunction<CompoundTag, String, T> reader;
        private final Function<T, Tag> writer;

        private Key(String name, BiFunction<CompoundTag, String, T> reader, Function<T, Tag> writer) {
            this.name = "appliedhardlight:" + name;
            this.reader = reader;
            this.writer = writer;
        }

        @Nullable
        public T get(@Nullable CompoundTag tag) {
            return tag != null && tag.contains(name) ? reader.apply(tag, name) : null;
        }

        public void set(CompoundTag tag, T value) {
            tag.put(name, writer.apply(value));
        }

        @Nullable
        public T get(ItemStack stack) {
            return get(stack.getTag());
        }

        public boolean has(ItemStack stack) {
            return get(stack) != null;
        }

        public void set(ItemStack stack, T value) {
            set(stack.getOrCreateTag(), value);
        }

        public void remove(ItemStack stack) {
            stack.removeTagKey(name);
        }
    }

    public static final Key<ResourceLocation> THEME_ID = new Key<>("theme_id", AHDataComponents::readTheme, id -> StringTag.valueOf(id.toString()));
    public static final Key<BlockPos> BOUND_POS = new Key<>("bound_pos", PosTag::read, PosTag::write);
    public static final Key<GlobalPos> BOUND_ORIGIN = new Key<>("bound_origin",
            AHDataComponents::readOrigin, AHDataComponents::writeOrigin);
    /** The Prism theme a Memory Card carries from one Applied Hardlight block to another. */
    public static final Key<ResourceLocation> EXPORTED_THEME = new Key<>("exported_theme", AHDataComponents::readTheme, id -> StringTag.valueOf(id.toString()));

    public static CompoundTag migrateTheme(CompoundTag tag, Key<ResourceLocation> field) {
        ResourceLocation old = readId(tag, field.name);
        ResourceLocation id = AHDataReload.savedThemeId(old);
        if (id == null || id.equals(old)) return tag;
        var copy = tag.copy();
        field.set(copy, id);
        return copy;
    }

    /** Also handle settings pasted directly, without loading an item stack first. */
    @Nullable
    private static ResourceLocation readTheme(CompoundTag tag, String key) {
        return AHDataReload.savedThemeId(readId(tag, key));
    }

    /** An id, or null when the entry is empty, not text or not a valid id (an empty text would parse as "minecraft:"). */
    @Nullable
    private static ResourceLocation readId(CompoundTag tag, String key) {
        String id = tag.getString(key);
        return id.isEmpty() ? null : ResourceLocation.tryParse(id);
    }

    @Nullable
    private static GlobalPos readOrigin(CompoundTag tag, String key) {
        CompoundTag origin = tag.getCompound(key);
        ResourceLocation dimension = readId(origin, "dimension");
        BlockPos pos = PosTag.read(origin, "pos");
        return dimension == null || pos == null ? null
                : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), pos);
    }

    private static Tag writeOrigin(GlobalPos origin) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", origin.dimension().location().toString());
        tag.put("pos", PosTag.write(origin.pos()));
        return tag;
    }

    private AHDataComponents() {}
}
