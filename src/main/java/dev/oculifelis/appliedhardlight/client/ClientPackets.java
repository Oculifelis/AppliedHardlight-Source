package dev.oculifelis.appliedhardlight.client;

import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;

/** What the client does with this mod's packets. Loaded on the client only. */
public final class ClientPackets {
    private ClientPackets() {}

    /** Tells the server a window it opened cannot be shown here. */
    public static void closeMenu(int containerId) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.send(new ServerboundContainerClosePacket(containerId));
    }

    public static void beamPulse(AHNetwork.BeamPacketPulse packet) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockEntity(packet.emitterPos()) instanceof HardlightEmitterBlockEntity emitter) {
            emitter.spawnClientPacket(packet.visualStack());
        }
    }

    public static void fluxPulse(AHNetwork.FluxPulse packet) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockEntity(packet.lensPos()) instanceof FluxConduitLensBlockEntity lens) {
            lens.triggerClientPulse(packet.color());
        }
    }
}
