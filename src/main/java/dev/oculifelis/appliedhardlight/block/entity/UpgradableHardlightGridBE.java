package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.core.definitions.AEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

public abstract class UpgradableHardlightGridBE extends AbstractHardlightGridBE implements IUpgradeableObject, WrenchContents {
    private final IUpgradeInventory upgrades;
    private final String legacyFlag;
    private boolean readingUpgrades;

    protected UpgradableHardlightGridBE(BlockEntityType<?> type, BlockPos pos, BlockState state, double idlePower,
                                        int capacitySlots, String legacyFlag) {
        super(type, pos, state, idlePower, true);
        this.legacyFlag = legacyFlag;
        this.upgrades = UpgradeInventories.forMachine(state.getBlock().asItem(), capacitySlots, this::onUpgradesChanged);
    }

    @Override
    public final IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    protected final int getCapacityCardCount() {
        return upgrades.getInstalledUpgrades(AEItems.CAPACITY_CARD);
    }

    protected abstract void capacityCardsChanged(ServerLevel server);

    private void onUpgradesChanged() {
        if (!readingUpgrades && level instanceof ServerLevel server) {
            capacityCardsChanged(server);
            syncToClient();
        }
    }

    /** Empties the card slots and hands back what was in them (wrench pickup puts them in the player's inventory). */
    public final java.util.List<net.minecraft.world.item.ItemStack> takeCards() {
        java.util.List<net.minecraft.world.item.ItemStack> out = new java.util.ArrayList<>();
        for (int i = 0; i < upgrades.size(); i++) {
            var stack = upgrades.getStackInSlot(i);
            if (!stack.isEmpty()) {
                out.add(stack.copy());
                upgrades.setItemDirect(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
        return out;
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> takeWrenchContents() {
        return takeCards();
    }

    public final void dropCapacityCards(Level level, BlockPos pos) {
        if (level instanceof ServerLevel) {
            Containers.dropContents(level, pos, upgrades.toContainer());
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("CapacityUpgradeSlots", true);
        upgrades.writeToNBT(tag, "Upgrades", registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readingUpgrades = true;
        try {
            upgrades.readFromNBT(tag, "Upgrades", registries);
            // Older saves consumed the card and stored only a mode flag.
            if (!tag.getBoolean("CapacityUpgradeSlots") && tag.getBoolean(legacyFlag)) {
                upgrades.setItemDirect(0, AEItems.CAPACITY_CARD.stack());
            }
        } finally {
            readingUpgrades = false;
        }
    }
}
