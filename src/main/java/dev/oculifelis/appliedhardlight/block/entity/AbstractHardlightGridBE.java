package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.implementations.blockentities.IColorableBlockEntity;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.capabilities.Capabilities;
import appeng.items.tools.MemoryCardItem;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import net.minecraft.world.entity.player.Player;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.data.ThemeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractHardlightGridBE extends BlockEntity implements IInWorldGridNodeHost, IActionHost, IColorableBlockEntity {
    private static final IGridNodeListener<AbstractHardlightGridBE> LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(AbstractHardlightGridBE host, IGridNode node) {
            host.setChanged();
        }

        @Override
        public void onStateChanged(AbstractHardlightGridBE host, IGridNode node, State state) {
            host.onGridStateChanged(state);
        }

        @Override
        public void onInWorldConnectionChanged(AbstractHardlightGridBE host, IGridNode node) {
            host.onConnectionsChanged();
        }
    };

    protected IManagedGridNode mainNode;
    protected ResourceLocation themeId = HardlightTheme.DEFAULT_ID;

    protected AbstractHardlightGridBE(BlockEntityType<?> type, BlockPos pos, BlockState state, double idlePower, boolean requireChannel) {
        super(type, pos, state);
        mainNode = createManagedNode(idlePower);
        if (requireChannel) {
            mainNode.setFlags(GridFlags.REQUIRE_CHANNEL);
        }
    }

    protected final IManagedGridNode createManagedNode(double idlePower) {
        return GridHelper.createManagedNode(this, LISTENER)
                .setInWorldNode(true)
                .setIdlePowerUsage(idlePower)
                .setVisualRepresentation(getBlockState().getBlock().asItem());
    }

    /** A neighbor joined or left the network on one of the sides. */
    protected void onConnectionsChanged() {}

    protected void onGridStateChanged(IGridNodeListener.State state) {
        syncToClient();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            GridHelper.onFirstTick(this, be -> {
                if (be.level != null && !be.level.isClientSide && !be.isRemoved() && !be.mainNode.isReady()) {
                    be.mainNode.create(be.level, be.worldPosition);
                    be.onGridNodeReady();
                }
            });
        }
    }

    /** The placer owns this part of the network, as with AE2's own machines. */
    public void setPlacedBy(@Nullable Player placer) {
        if (placer != null) mainNode.setOwningPlayer(placer);
    }

    protected void onGridNodeReady() {
        syncToClient();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        mainNode.destroy();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        mainNode.destroy();
    }

    private final LazyOptional<IInWorldGridNodeHost> nodeHost = LazyOptional.of(() -> this);

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == Capabilities.IN_WORLD_GRID_NODE_HOST) return nodeHost.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        nodeHost.invalidate();
    }

    @Override
    @Nullable
    public IGridNode getGridNode(Direction dir) {
        return mainNode.getNode();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    @Override
    @Nullable
    public IGridNode getActionableNode() {
        return mainNode.getNode();
    }

    public IManagedGridNode getMainNode() {
        return mainNode;
    }

    public ResourceLocation getThemeId() {
        return themeId;
    }

    public HardlightTheme getTheme() {
        return AHDataReload.getTheme(themeId);
    }

    public void setThemeId(ResourceLocation id) {
        this.themeId = id != null ? id : HardlightTheme.DEFAULT_ID;
        setChanged();
        syncToClient();
    }

    /** The color AE2's Color Applicator sees. */
    @Override
    public AEColor getColor() {
        return ThemeColors.colorOf(themeId);
    }

    /** Called by AE2's Color Applicator, which takes the dye and power itself. */
    @Override
    public boolean recolourBlock(Direction side, AEColor newColor, @Nullable Player who) {
        if (level == null || !AHFeatures.PRISM_DYE_CARD.on()) return false;
        if (!level.isClientSide()) setThemeId(ThemeColors.themeOf(newColor));
        return true;
    }

    /**
     * What a Memory Card takes from this block, as AE2 machines do: Capacity and Acceleration Cards and AE2 settings
     * (through AE2's own helper), plus the Prism theme.
     */
    public void exportSettings(CompoundTag output) {
        MemoryCardItem.exportGenericSettings(this, output);
        AHDataComponents.EXPORTED_THEME.set(output, themeId);
    }

    /** Pastes a Memory Card saved from the same kind of block. Cards come from the player's inventory, as in AE2. */
    public void importSettings(CompoundTag input, @Nullable Player player) {
        MemoryCardItem.importGenericSettings(this, input, player);
        ResourceLocation theme = AHDataComponents.EXPORTED_THEME.get(input);
        if (theme != null) setThemeId(theme);
    }

    /** What clients were last told. AE2 reports every grid reboot, mostly with nothing new to show. */
    @Nullable
    private CompoundTag syncedTag;

    /** Saves, and sends this block to clients when what they see changed. True when something was sent. */
    public boolean syncToClient() {
        if (level != null && !level.isClientSide) {
            setChanged();
            CompoundTag now = getUpdateTag();
            if (now.equals(syncedTag)) return false;
            syncedTag = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            return true;
        }
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        mainNode.saveToNBT(tag);
        tag.putString("ThemeId", themeId.toString());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        mainNode.loadFromNBT(tag);
        if (tag.contains("ThemeId")) {
            ResourceLocation parsed = AHDataReload.savedThemeId(ResourceLocation.tryParse(tag.getString("ThemeId")));
            if (parsed != null) {
                themeId = parsed;
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
