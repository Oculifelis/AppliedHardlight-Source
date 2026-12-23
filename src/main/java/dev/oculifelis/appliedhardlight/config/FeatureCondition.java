package dev.oculifelis.appliedhardlight.config;

import com.google.gson.JsonObject;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

/**
 * Data condition {@code {"type": "appliedhardlight:feature", "feature": "hardlight_bridges"}}: true while that feature group is
 * on. Recipes and advancements of a group carry it so they drop out with the group. Unknown names are false.
 */
public record FeatureCondition(String feature) implements ICondition {
    public static final ResourceLocation ID = AppliedHardlightMod.id("feature");

    @Override
    public ResourceLocation getID() {
        return ID;
    }

    @Override
    public boolean test(IContext context) {
        return AHFeatures.byKey(this.feature).map(AHFeatures::on).orElse(false);
    }

    public static final class Serializer implements IConditionSerializer<FeatureCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, FeatureCondition value) {
            json.addProperty("feature", value.feature());
        }

        @Override
        public FeatureCondition read(JsonObject json) {
            return new FeatureCondition(GsonHelper.getAsString(json, "feature"));
        }

        @Override
        public ResourceLocation getID() {
            return ID;
        }
    }
}
