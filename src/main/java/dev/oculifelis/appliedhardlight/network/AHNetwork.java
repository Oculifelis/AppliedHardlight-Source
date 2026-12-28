package dev.oculifelis.appliedhardlight.network;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import appeng.api.stacks.AEKey;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;
import java.util.Optional;

public final class AHNetwork {
    /** One packet along a beam: the ME stack that moved (any type, or null) and its datapack tint, or -1. */
    public record BeamPacketPulse(BlockPos emitterPos, @Nullable AEKey key, int tint) implements CustomPacketPayload {
        public static final Type<BeamPacketPulse> TYPE = new Type<>(AppliedHardlightMod.id("beam_packet_pulse"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BeamPacketPulse> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, BeamPacketPulse::emitterPos,
                AEKey.OPTIONAL_STREAM_CODEC, BeamPacketPulse::key,
                ByteBufCodecs.INT, BeamPacketPulse::tint,
                BeamPacketPulse::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record FluxPulse(BlockPos lensPos, int color) implements CustomPacketPayload {
        public static final Type<FluxPulse> TYPE = new Type<>(AppliedHardlightMod.id("flux_pulse"));
        public static final StreamCodec<RegistryFriendlyByteBuf, FluxPulse> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, FluxPulse::lensPos,
                ByteBufCodecs.INT, FluxPulse::color,
                FluxPulse::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Datapack themes and craft overrides, sent on join and after /reload so remote clients render them too. */
    public record DataSync(List<HardlightTheme> themes, List<CraftOverride> overrides) implements CustomPacketPayload {
        public static final Type<DataSync> TYPE = new Type<>(AppliedHardlightMod.id("data_sync"));

        private static final StreamCodec<ByteBuf, HardlightTheme> THEME_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, HardlightTheme::id,
                ByteBufCodecs.INT, HardlightTheme::coreColor,
                ByteBufCodecs.INT, HardlightTheme::glowColor,
                ByteBufCodecs.FLOAT, HardlightTheme::scanlineSpeed,
                ByteBufCodecs.INT, HardlightTheme::packetTrailColor,
                ByteBufCodecs.INT, HardlightTheme::darkColor,
                HardlightTheme::new
        );

        private static final StreamCodec<ByteBuf, CraftOverride> OVERRIDE_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, CraftOverride::itemId,
                ByteBufCodecs.FLOAT, CraftOverride::scale,
                ByteBufCodecs.optional(Identifier.STREAM_CODEC), o -> Optional.ofNullable(o.themeId()),
                ByteBufCodecs.BOOL, CraftOverride::extraBeamArcs,
                ByteBufCodecs.STRING_UTF8, CraftOverride::completionBurst,
                (item, scale, theme, arcs, burst) -> new CraftOverride(item, scale, theme.orElse(null), arcs, burst)
        );

        public static final StreamCodec<ByteBuf, DataSync> STREAM_CODEC = StreamCodec.composite(
                THEME_CODEC.apply(ByteBufCodecs.list()), DataSync::themes,
                OVERRIDE_CODEC.apply(ByteBufCodecs.list()), DataSync::overrides,
                DataSync::new
        );

        public static DataSync fromServer() {
            return new DataSync(AHDataReload.allThemes(), AHDataReload.allCraftOverrides());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Fires for a joining player and for everyone after /reload. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        DataSync payload = DataSync.fromServer();
        event.getRelevantPlayers()
                .filter(player -> player.connection != null && player.connection.hasChannel(DataSync.TYPE))
                .forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToClient(BeamPacketPulse.TYPE, BeamPacketPulse.STREAM_CODEC, AHNetwork::handleBeamPulse);
        registrar.playToClient(FluxPulse.TYPE, FluxPulse.STREAM_CODEC, AHNetwork::handleFluxPulse);
        registrar.playToClient(DataSync.TYPE, DataSync.STREAM_CODEC, AHNetwork::handleDataSync);
    }

    private static void handleDataSync(DataSync payload, IPayloadContext ctx) {
        // The singleplayer host shares the server's maps in the same JVM, so only remote clients store a copy.
        if (ctx.connection().isMemoryConnection()) return;
        ctx.enqueueWork(() -> AHDataReload.applySynced(payload.themes(), payload.overrides()));
    }

    private static void handleBeamPulse(BeamPacketPulse payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() != null && ctx.player().level().getBlockEntity(payload.emitterPos()) instanceof HardlightEmitterBlockEntity emitter) {
                emitter.spawnClientPacket(payload.key(), payload.tint());
            }
        });
    }

    private static void handleFluxPulse(FluxPulse payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() != null && ctx.player().level().getBlockEntity(payload.lensPos()) instanceof FluxConduitLensBlockEntity lens) {
                lens.triggerClientPulse(payload.color());
            }
        });
    }

    private AHNetwork() {}
}
