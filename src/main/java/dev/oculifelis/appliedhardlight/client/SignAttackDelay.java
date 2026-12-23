package dev.oculifelis.appliedhardlight.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/** Holding the attack key on a sign clicks it every five ticks instead of every tick, as AE2 sets it for a monitor. */
public final class SignAttackDelay {
    private SignAttackDelay() {}

    public static void apply() {
        // f_105195_ is destroyDelay.
        MultiPlayerGameMode gameMode = Minecraft.getInstance().gameMode;
        if (gameMode != null) {
            ObfuscationReflectionHelper.setPrivateValue(MultiPlayerGameMode.class, gameMode, 5, "f_105195_");
        }
    }
}
