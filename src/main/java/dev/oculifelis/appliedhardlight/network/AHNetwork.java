package dev.oculifelis.appliedhardlight.network;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.client.ClientPackets;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.CraftOverride;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Server to client only: beam and lens pulses, and the datapack themes. */
public final class AHNetwork {
    private static final String VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(AppliedHardlightMod.id("main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    public record BeamPacketPulse(BlockPos emitterPos, ItemStack visualStack) {
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(emitterPos);
            buf.writeItem(visualStack);
        }

        public static BeamPacketPulse read(FriendlyByteBuf buf) {
            return new BeamPacketPulse(buf.readBlockPos(), buf.readItem());
        }
    }

    public record FluxPulse(BlockPos lensPos, int color) {
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(lensPos);
            buf.writeInt(color);
        }

        public static FluxPulse read(FriendlyByteBuf buf) {
            return new FluxPulse(buf.readBlockPos(), buf.readInt());
        }
    }

    /** Datapack themes and craft overrides, sent on join and after /reload so remote clients render them too. */
    public record DataSync(List<HardlightTheme> themes, List<CraftOverride> overrides) {
        public static DataSync fromServer() {
            return new DataSync(AHDataReload.allThemes(), AHDataReload.allCraftOverrides());
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeCollection(themes, (b, t) -> {
                b.writeResourceLocation(t.id());
                b.writeInt(t.coreColor());
                b.writeInt(t.glowColor());
                b.writeFloat(t.scanlineSpeed());
                b.writeInt(t.packetTrailColor());
                b.writeInt(t.darkColor());
            });
            buf.writeCollection(overrides, (b, o) -> {
                b.writeResourceLocation(o.itemId());
                b.writeFloat(o.scale());
                b.writeOptional(Optional.ofNullable(o.themeId()), FriendlyByteBuf::writeResourceLocation);
                b.writeBoolean(o.extraBeamArcs());
                b.writeUtf(o.completionBurst());
            });
        }

        public static DataSync read(FriendlyByteBuf buf) {
            List<HardlightTheme> themes = buf.readList(b -> new HardlightTheme(
                    b.readResourceLocation(), b.readInt(), b.readInt(), b.readFloat(), b.readInt(), b.readInt()));
            List<CraftOverride> overrides = buf.readList(b -> {
                ResourceLocation item = b.readResourceLocation();
                float scale = b.readFloat();
                ResourceLocation theme = b.readOptional(FriendlyByteBuf::readResourceLocation).orElse(null);
                return new CraftOverride(item, scale, theme, b.readBoolean(), b.readUtf());
            });
            return new DataSync(themes, overrides);
        }
    }

    public static void register() {
        toClient(0, BeamPacketPulse.class, BeamPacketPulse::write, BeamPacketPulse::read, (packet, ctx) ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.beamPulse(packet)));
        toClient(1, FluxPulse.class, FluxPulse::write, FluxPulse::read, (packet, ctx) ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.fluxPulse(packet)));
        toClient(2, DataSync.class, DataSync::write, DataSync::read, (packet, ctx) -> {
            // The singleplayer host shares the server's maps in the same JVM, so only remote clients store a copy.
            if (!ctx.getNetworkManager().isMemoryConnection()) AHDataReload.applySynced(packet.themes(), packet.overrides());
        });
    }

    private static <T> void toClient(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> write, Function<FriendlyByteBuf, T> read,
                                     BiConsumer<T, NetworkEvent.Context> handle) {
        CHANNEL.registerMessage(id, type, write, read, (packet, ctx) -> {
            NetworkEvent.Context context = ctx.get();
            context.enqueueWork(() -> handle.accept(packet, context));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** Fires for a joining player and for everyone after /reload. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        DataSync payload = DataSync.fromServer();
        List<ServerPlayer> players = event.getPlayer() != null ? List.of(event.getPlayer()) : event.getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            if (player.connection != null && CHANNEL.isRemotePresent(player.connection.connection)) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
            }
        }
    }

    public static void sendToTracking(ServerLevel level, BlockPos pos, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)), packet);
    }

    private AHNetwork() {}
}
