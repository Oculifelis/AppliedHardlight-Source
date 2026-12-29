package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IStackWatcher;
import appeng.api.networking.storage.IStorageWatcherNode;
import appeng.api.stacks.AEKey;
import appeng.api.util.AECableType;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import java.util.ArrayList;
import java.util.List;

public class FluxConduitLensBlockEntity extends AbstractHardlightGridBE {
    private long lastPulseSentTick = 0;
    /** How long one pulse lasts. */
    public static final int PULSE_TICKS = 16;

    /** One pulse on the client: its age in ticks and its color. */
    public record Pulse(float age, int color) {}

    /** A new pulse can start every 5 ticks, so up to four are in the air at once and each one runs to its end. */
    private final long[] clientPulseStart = {-100, -100, -100, -100};
    private final int[] clientPulseColor = new int[4];
    private int clientPulseNext;

    public FluxConduitLensBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.FLUX_CONDUIT_LENS.get(), pos, state, 0.5, false);
        mainNode.addService(IStorageWatcherNode.class, new IStorageWatcherNode() {
            @Override
            public void updateWatcher(IStackWatcher newWatcher) {
                newWatcher.reset();
                newWatcher.setWatchAll(true);
            }

            @Override
            public void onStackChange(AEKey what, long amount) {
                emitFluxPulse();
            }
        });
    }

    @Override
    protected void onGridNodeReady() {
        super.onGridNodeReady();
        onConnectionsChanged();
    }

    /** One tick later, when AE2 is done with the network. Several changes at once make one update. */
    @Override
    protected void onConnectionsChanged() {
        if (level instanceof ServerLevel server) server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    /** AE2 draws a cable no thicker than this next to the lens. Items and channels do not depend on it. */
    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.DENSE_SMART;
    }

    private void emitFluxPulse() {
        if (level instanceof ServerLevel sl && mainNode.isOnline()) {
            long now = sl.getGameTime();
            if (now - lastPulseSentTick < 5) return;
            lastPulseSentTick = now;
            AHNetwork.sendToTracking(sl, worldPosition, new AHNetwork.FluxPulse(worldPosition, getTheme().glowColor()));
        }
    }

    public void triggerClientPulse(int color) {
        if (level != null) {
            clientPulseStart[clientPulseNext] = level.getGameTime();
            clientPulseColor[clientPulseNext] = color;
            clientPulseNext = (clientPulseNext + 1) % clientPulseStart.length;
        }
    }

    /** The pulses to draw right now. */
    public List<Pulse> getClientPulses(float partialTick) {
        if (level == null) return List.of();
        List<Pulse> pulses = new ArrayList<>();
        for (int i = 0; i < clientPulseStart.length; i++) {
            float age = (level.getGameTime() - clientPulseStart[i]) + partialTick;
            if (age >= 0 && age < PULSE_TICKS) pulses.add(new Pulse(age, clientPulseColor[i]));
        }
        return pulses;
    }

    /** The pulse flies past the block. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return HoloBounds.lens(worldPosition);
    }
}
