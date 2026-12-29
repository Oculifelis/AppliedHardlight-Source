package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.implementations.blockentities.IColorableBlockEntity;
import appeng.api.util.AEColor;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.data.ThemeColors;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class FluixMirrorBlockEntity extends BlockEntity implements IColorableBlockEntity {
    @Nullable
    private BlockPos nextTargetPos;
    private ResourceLocation themeId = HardlightTheme.DEFAULT_ID;
    @Nullable private ResourceLocation litThemeId;
    private long litUntil = 0L;
    private float targetYaw = 0f;
    private float targetPitch = 0f;

    public FluixMirrorBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.FLUIX_MIRROR.get(), pos, state);
    }

    @Nullable
    public BlockPos getNextTargetPos() {
        return nextTargetPos;
    }

    public void setNextTargetPos(@Nullable BlockPos target) {
        this.nextTargetPos = target;
        recomputeAngles();
        syncToClient();
    }

    /** How long a mirror keeps the passing beam's colour after the last refresh (emitters refresh every 20 ticks). */
    public static final long LIT_HOLD_TICKS = 50L;

    /** Called by an emitter each time its beam passes through this mirror. */
    public void setLit(ResourceLocation incomingTheme) {
        if (level == null || incomingTheme == null) return;
        litUntil = level.getGameTime() + LIT_HOLD_TICKS;
        if (!incomingTheme.equals(litThemeId)) {
            litThemeId = incomingTheme;
            syncToClient();
        }
    }

    public boolean isLit() { return litThemeId != null; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FluixMirrorBlockEntity be) {
        if (level.isClientSide || be.litThemeId == null || level.getGameTime() % 10L != 0L) return;
        if (level.getGameTime() > be.litUntil) {
            // The beam is gone: back to the mirror's own colour.
            be.litThemeId = null;
            be.syncToClient();
        }
    }

    public void setThemeId(ResourceLocation id) {
        this.themeId = id != null ? id : HardlightTheme.DEFAULT_ID;
        setChanged();
        syncToClient();
    }

    public ResourceLocation getThemeId() {
        return themeId;
    }

    /** The mirror's own color for AE2's Color Applicator, not the color of the beam passing through. */
    @Override
    public AEColor getColor() {
        return ThemeColors.colorOf(themeId);
    }

    @Override
    public boolean recolourBlock(Direction side, AEColor newColor, @Nullable Player who) {
        if (level == null || !AHFeatures.PRISM_DYE_CARD.on()) return false;
        if (!level.isClientSide()) setThemeId(ThemeColors.themeOf(newColor));
        return true;
    }

    public HardlightTheme getTheme() {
        return AHDataReload.getTheme(litThemeId != null ? litThemeId : themeId);
    }

    public float getTargetYaw() {
        return targetYaw;
    }

    public float getTargetPitch() {
        return targetPitch;
    }

    private void recomputeAngles() {
        if (nextTargetPos == null) return;
        double dx = nextTargetPos.getX() - worldPosition.getX();
        double dy = nextTargetPos.getY() - worldPosition.getY();
        double dz = nextTargetPos.getZ() - worldPosition.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        targetPitch = (float) Math.toDegrees(Math.atan2(dy, Math.max(0.001, horiz)));
    }

    public void syncToClient() {
        if (level != null && !level.isClientSide) {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (nextTargetPos != null) {
            tag.put("NextTarget", NbtUtils.writeBlockPos(nextTargetPos));
        }
        tag.putString("ThemeId", themeId.toString());
        if (litThemeId != null) {
            tag.putString("LitThemeId", litThemeId.toString());
            tag.putLong("LitUntil", litUntil);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        nextTargetPos = tag.contains("NextTarget") ? NbtUtils.readBlockPos(tag, "NextTarget").orElse(null) : null;
        if (tag.contains("ThemeId")) {
            ResourceLocation parsed = AHDataReload.savedThemeId(ResourceLocation.tryParse(tag.getString("ThemeId")));
            if (parsed != null) themeId = parsed;
        }
        litThemeId = tag.contains("LitThemeId") ? AHDataReload.savedThemeId(ResourceLocation.tryParse(tag.getString("LitThemeId"))) : null;
        litUntil = tag.getLong("LitUntil");
        recomputeAngles();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
