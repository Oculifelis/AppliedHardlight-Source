package dev.oculifelis.appliedhardlight.client;

import com.mojang.serialization.MapCodec;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Tints the prism dye card overlay with the glow colour of the theme stored on the card. */
public final class PrismThemeTint implements ItemTintSource {
    public static final PrismThemeTint INSTANCE = new PrismThemeTint();
    public static final MapCodec<PrismThemeTint> MAP_CODEC = MapCodec.unit(INSTANCE);

    private PrismThemeTint() {}

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
        return 0xFF000000 | AHDataReload.getTheme(PrismDyeCardItem.getThemeId(stack)).glowColor();
    }

    @Override
    public MapCodec<PrismThemeTint> type() {
        return MAP_CODEC;
    }
}
