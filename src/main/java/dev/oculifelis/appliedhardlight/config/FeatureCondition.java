package dev.oculifelis.appliedhardlight.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * Data condition {@code {"type": "appliedhardlight:feature", "feature": "hardlight_bridges"}}: true while that feature
 * group is on. Recipes, advancements, loot tables and aspect entries of a group carry it so they drop out with the
 * group. Unknown names are false.
 */
public record FeatureCondition(String feature) implements ICondition {
    public static final MapCodec<FeatureCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("feature").forGetter(FeatureCondition::feature)).apply(i, FeatureCondition::new));

    @Override
    public boolean test(IContext context) {
        return AHFeatures.byKey(this.feature).map(AHFeatures::on).orElse(false);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
