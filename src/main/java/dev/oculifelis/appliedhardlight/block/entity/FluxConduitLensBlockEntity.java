package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.networking.IStackWatcher;
import appeng.api.networking.storage.IStorageWatcherNode;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public class FluxConduitLensBlockEntity extends AbstractHardlightGridBE {
    private long lastPulseSentTick = 0;
    private long clientPulseStartTick = -100;
    private int clientPulseColor = 0x7A5CFF;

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
            clientPulseStartTick = level.getGameTime();
            clientPulseColor = color;
        }
    }

    public float getClientPulseStrength(float partialTick) {
        if (level == null) return 0f;
        float age = (level.getGameTime() - clientPulseStartTick) + partialTick;
        if (age < 0 || age > 16f) return 0f;
        return 1.0f - (age / 16f);
    }

    /** The pulse ring spreads past the block. */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return HoloBounds.lens(worldPosition);
    }

    public int getClientPulseColor() {
        return clientPulseColor;
    }
}
