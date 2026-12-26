package dev.oculifelis.appliedhardlight.block.entity;

import appeng.api.config.Actionable;
import appeng.crafting.CraftingEvent;
import net.minecraft.world.SimpleContainer;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.inventories.ItemTransfer;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.StorageHelper;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.core.definitions.AEItems;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.item.crafting.CraftingInput;
import java.util.Arrays;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CraftingJobStatus;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import com.mojang.serialization.Codec;
import dev.oculifelis.appliedhardlight.compat.AppliedThaumaturgeCompat;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import dev.oculifelis.appliedhardlight.data.KeyColors;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class HoloCoreBlockEntity extends AbstractHardlightGridBE implements IUpgradeableObject, ICraftingMachine, WrenchContents {
    public static final int ACCELERATION_SLOTS = 4;
    /** Molecular Assembler progress per tick for 0-4 Acceleration Cards; a craft finishes at 100. */
    public static final int[] ASSEMBLER_SPEED = {10, 13, 17, 20, 25};
    /** Molecular Assembler power tax for 0-4 Acceleration Cards. */
    public static final double[] ASSEMBLER_TAX = {1.0, 1.3, 1.7, 2.0, 2.5};

    private final IUpgradeInventory upgrades;
    private boolean readingUpgrades;
    // Pattern crafting for adjacent Pattern Providers.
    private ItemStack planStack = ItemStack.EMPTY;
    private IMolecularAssemblerSupportedPattern plan;
    private final ItemStack[] craftGrid = new ItemStack[9];
    private float craftProgress = 0.0f;
    private Direction pushDirection = Direction.UP;
    private final List<ItemStack> heldOutputs = new ArrayList<>();

    private ItemStack activeOutput = ItemStack.EMPTY;
    private float progress = 0.0f;
    private ItemStack stasisStack = ItemStack.EMPTY;
    private ItemStack showcaseStack = ItemStack.EMPTY;
    private final List<BlockPos> assemblerArcs = new ArrayList<>();
    // One color per arc (0xRRGGBB), or KeyColors.NONE for the theme color.
    private final List<Integer> assemblerArcColors = new ArrayList<>();
    // Grid essentia at the last scan, server only; set while Applied Thaumaturge support is on.
    private Map<AEKey, Long> lastEssentia = Map.of();
    // The CPU whose job this core is showing; server only, rebuilt by the tick.
    private ICraftingCPU shownCpu;
    /** The crafting link of the shown job, which tells a finished job from a canceled one. */
    private ICraftingLink shownLink;
    private long completionFlashTick = -100;
    /** How long a finished craft hangs in the hologram before a set display item comes back. */
    public static final int FINISHED_SHOW_TICKS = 200;
    private long finishedTick = -FINISHED_SHOW_TICKS;
    // Progress last sent to clients, so slow jobs still update once the change adds up.
    private float sentProgress = 0.0f;
    private int tickCounter = 0;

    public HoloCoreBlockEntity(BlockPos pos, BlockState state) {
        super(AHBlockEntities.HOLO_CORE.get(), pos, state, 8.0, false);
        Arrays.fill(craftGrid, ItemStack.EMPTY);
        this.upgrades = UpgradeInventories.forMachine(state.getBlock().asItem(), ACCELERATION_SLOTS, this::onUpgradesChanged);
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgrades;
    }

    private void onUpgradesChanged() {
        if (!readingUpgrades && level != null && !level.isClientSide()) {
            setChanged();
        }
    }

    /** Crafting progress gained per tick with full power, after the Holo-Core boost. */
    public static double craftSpeed(int cards) {
        int c = Math.max(0, Math.min(ACCELERATION_SLOTS, cards));
        return ASSEMBLER_SPEED[c] * AHConfig.CRADLE_SPEED_MULTIPLIER.get();
    }

    public int getAccelerationCards() {
        return Math.min(ACCELERATION_SLOTS, upgrades.getInstalledUpgrades(AEItems.SPEED_CARD));
    }

    public boolean isCrafting() {
        return plan != null || !planStack.isEmpty() || !heldOutputs.isEmpty();
    }

    public float getCraftProgress() { return craftProgress; }

    @Override
    public PatternContainerGroup getCraftingMachineInfo() {
        return new PatternContainerGroup(AEItemKey.of(getBlockState().getBlock()), getBlockState().getBlock().getName(), List.of());
    }

    @Override
    public boolean acceptsPlans() {
        return !isCrafting() && mainNode.isActive();
    }

    @Override
    public boolean pushPattern(IPatternDetails details, KeyCounter[] table, Direction ejectionDirection) {
        if (!acceptsPlans() || !(details instanceof IMolecularAssemblerSupportedPattern pattern)) return false;
        Arrays.fill(craftGrid, ItemStack.EMPTY);
        pattern.fillCraftingGrid(table, (slot, stack) -> {
            if (slot >= 0 && slot < craftGrid.length) craftGrid[slot] = stack;
        });
        plan = pattern;
        planStack = details.getDefinition().toStack();
        pushDirection = ejectionDirection;
        craftProgress = 0.0f;
        setChanged();
        return true;
    }

    private void tickCrafting(Level level) {
        if (!heldOutputs.isEmpty()) {
            // Offered again every tick, as AE2's Molecular Assembler stays awake on a 1-tick rate while its output waits.
            pushHeldOutputs(level);
            return;
        }
        if (plan == null && !planStack.isEmpty()) {
            if (PatternDetailsHelper.decodePattern(planStack, level) instanceof IMolecularAssemblerSupportedPattern decoded) {
                plan = decoded;
            } else {
                // The pattern no longer decodes; hand the inputs back.
                for (ItemStack s : craftGrid) if (!s.isEmpty()) heldOutputs.add(s);
                Arrays.fill(craftGrid, ItemStack.EMPTY);
                planStack = ItemStack.EMPTY;
                craftProgress = 0.0f;
                setChanged();
                return;
            }
        }
        if (plan == null) return;
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isActive()) return;
        int cards = getAccelerationCards();
        double tax = ASSEMBLER_TAX[cards];
        double used = grid.getEnergyService().extractAEPower(ASSEMBLER_SPEED[cards] * tax, Actionable.MODULATE, PowerMultiplier.CONFIG);
        if (used <= 0) return;
        craftProgress += (float) (used / tax * AHConfig.CRADLE_SPEED_MULTIPLIER.get());
        if (craftProgress >= 100.0f) finishCraft(level);
        setChanged();
    }

    private void finishCraft(Level level) {
        CraftingInput input = CraftingInput.of(3, 3, Arrays.asList(craftGrid.clone()));
        ItemStack out = plan.assemble(input, level);
        if (!out.isEmpty()) {
            out.onCraftedBySystem(level);
            // same NeoForge item-crafted event AE2's Molecular Assembler fires, with the real inputs
            CraftingEvent.fireAutoCraftingEvent(level, plan, out.copy(), new SimpleContainer(input.items().toArray(ItemStack[]::new)));
            // Copied: a processed pattern can return its own stack, and what leaves here shrinks it.
            heldOutputs.add(out.copy());
            for (ItemStack rest : plan.getRemainingItems(input)) {
                if (!rest.isEmpty()) heldOutputs.add(rest.copy());
            }
        } else {
            for (ItemStack s : craftGrid) if (!s.isEmpty()) heldOutputs.add(s);
        }
        Arrays.fill(craftGrid, ItemStack.EMPTY);
        plan = null;
        planStack = ItemStack.EMPTY;
        craftProgress = 0.0f;
        setChanged();
        pushHeldOutputs(level);
    }

    public int getHeldOutputCount() {
        return heldOutputs.size();
    }

    /**
     * Results go back only to the face the pattern came from, as with a Molecular Assembler. What does not fit
     * waits here and is offered to that face again on later ticks.
     */
    private boolean pushHeldOutputs(Level level) {
        ItemTransfer target = InternalInventory.wrapExternal(level, worldPosition.relative(pushDirection), pushDirection.getOpposite());
        if (target == null) return false;
        boolean moved = false;
        for (int i = 0; i < heldOutputs.size(); i++) {
            ItemStack stack = heldOutputs.get(i);
            int before = stack.getCount();
            ItemStack left = target.addItems(stack);
            if (left.isEmpty() || left.getCount() != before) moved = true;
            heldOutputs.set(i, left);
        }
        if (moved) {
            heldOutputs.removeIf(ItemStack::isEmpty);
            setChanged();
        }
        return moved;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null) dropContents(level, pos);
        super.preRemoveSideEffects(pos, state);
    }

    /** Drops cards, unfinished inputs and outputs still waiting for room. */
    @Override
    public java.util.List<ItemStack> takeWrenchContents() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (int i = 0; i < upgrades.size(); i++) {
            ItemStack card = upgrades.getStackInSlot(i);
            if (!card.isEmpty()) {
                out.add(card.copy());
                upgrades.setItemDirect(i, ItemStack.EMPTY);
            }
        }
        out.addAll(takeCraftContents(level, worldPosition));
        return out;
    }

    /**
     * Empties the craft: unfinished inputs and outputs still waiting for room. A fluid in the grid is a wrapped stack
     * that must never reach the world, so it goes through its key, as AE2's AEBaseInvBlockEntity.addAdditionalDrops does.
     */
    private List<ItemStack> takeCraftContents(Level level, BlockPos pos) {
        List<ItemStack> out = new ArrayList<>();
        List<ItemStack> all = new ArrayList<>(Arrays.asList(craftGrid));
        all.addAll(heldOutputs);
        for (ItemStack s : all) {
            if (s.isEmpty()) continue;
            GenericStack wrapped = GenericStack.unwrapItemStack(s);
            if (wrapped != null) {
                wrapped.what().addDrops(wrapped.amount(), out, level, pos);
            } else {
                out.add(s.copy());
            }
        }
        Arrays.fill(craftGrid, ItemStack.EMPTY);
        heldOutputs.clear();
        plan = null;
        planStack = ItemStack.EMPTY;
        return out;
    }

    public void dropContents(Level level, BlockPos pos) {
        if (level.isClientSide()) return;
        Containers.dropContents(level, pos, upgrades.toContainer());
        for (ItemStack s : takeCraftContents(level, pos)) Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s);
    }


    public static void serverTick(Level level, BlockPos pos, BlockState state, HoloCoreBlockEntity be) {
        if (level.isClientSide()) return;
        be.tickCrafting(level);
        be.tickCounter++;
        if (be.tickCounter % 5 != 0) return;

        IGrid grid = be.mainNode.getGrid();
        if (grid == null || !be.mainNode.isOnline()) {
            be.shownCpu = null;
            if (!be.activeOutput.isEmpty()) {
                be.activeOutput = ItemStack.EMPTY;
                be.progress = 0.0f;
                be.assemblerArcs.clear();
                be.assemblerArcColors.clear();
                be.syncToClient();
            }
            return;
        }

        ICraftingService crafting = grid.getCraftingService();
        ItemStack foundOutput = ItemStack.EMPTY;
        float foundProgress = 0.0f;
        ICraftingCPU foundCpu = null;

        // Keep following the job already shown until it ends, so its finish is not missed when other CPUs are busy.
        boolean shownJobFinished = false;
        if (be.shownCpu != null && !be.activeOutput.isEmpty()) {
            // A CPU that was taken apart or lost its power is off the list, and its last job did not finish.
            boolean listed = crafting.getCpus().contains(be.shownCpu);
            CraftingJobStatus status = listed && be.shownCpu.isBusy() ? be.shownCpu.getJobStatus() : null;
            if (status != null && status.crafting() != null
                    && status.crafting().what().equals(KeyDisplay.keyOf(be.activeOutput))) {
                foundOutput = KeyDisplay.displayStack(status.crafting().what());
                foundProgress = jobProgress(status);
                foundCpu = be.shownCpu;
            } else {
                shownJobFinished = listed && (be.shownLink == null || !be.shownLink.isCanceled());
            }
        }
        if (foundCpu == null) {
            for (ICraftingCPU cpu : crafting.getCpus()) {
                if (!cpu.isBusy()) continue;
                CraftingJobStatus status = cpu.getJobStatus();
                // Any stack type prints: items as themselves, fluids, essentia and other add-on types by their icon.
                if (status != null && status.crafting() != null && status.crafting().what() != null) {
                    foundOutput = KeyDisplay.displayStack(status.crafting().what());
                    foundProgress = jobProgress(status);
                    foundCpu = cpu;
                    break;
                }
            }
        }

        List<BlockPos> busyAssemblers = new ArrayList<>();
        List<Integer> arcColors = new ArrayList<>();
        if (!foundOutput.isEmpty()) {
            for (MolecularAssemblerBlockEntity asm : be.nearbyAssemblers(grid)) {
                if (!asm.isRemoved() && (asm.getCraftingProgress() > 0 || asm.getCurrentPattern() != null)) {
                    busyAssemblers.add(asm.getBlockPos());
                    arcColors.add(KeyColors.NONE);
                    if (busyAssemblers.size() >= 8) break;
                }
            }
        }
        if (AppliedThaumaturgeCompat.active()) {
            Map<AEKey, Long> essentia = AppliedThaumaturgeCompat.essentiaSnapshot(grid);
            if (!foundOutput.isEmpty()) {
                AEKey drawn = AppliedThaumaturgeCompat.mostDrawn(be.lastEssentia, essentia);
                AppliedThaumaturgeCompat.addArcs(grid, level, pos, drawn, busyAssemblers, arcColors, 12);
            }
            be.lastEssentia = essentia;
        }

        if (shownJobFinished) {
            be.stasisStack = be.activeOutput.copy();
            be.completionFlashTick = level.getGameTime();
            be.finishedTick = level.getGameTime();
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f, 1.55f);
        }

        boolean changed = !ItemStack.isSameItemSameComponents(be.activeOutput, foundOutput)
                || Math.abs(be.sentProgress - foundProgress) > 0.015f
                || !be.assemblerArcs.equals(busyAssemblers)
                || !be.assemblerArcColors.equals(arcColors);

        be.activeOutput = foundOutput;
        be.shownCpu = foundCpu;
        be.shownLink = linkOf(foundCpu);
        be.progress = foundProgress;
        be.assemblerArcs.clear();
        be.assemblerArcs.addAll(busyAssemblers);
        be.assemblerArcColors.clear();
        be.assemblerArcColors.addAll(arcColors);
        be.mainNode.setIdlePowerUsage(foundOutput.isEmpty() ? 8.0 : 40.0);

        if (changed) {
            be.sentProgress = foundProgress;
            be.syncToClient();
        }
    }

    @org.jetbrains.annotations.Nullable
    private static ICraftingLink linkOf(@org.jetbrains.annotations.Nullable ICraftingCPU cpu) {
        return cpu instanceof CraftingCPUCluster cluster ? cluster.craftingLogic.getLastLink() : null;
    }

    private static float jobProgress(CraftingJobStatus status) {
        long total = Math.max(1L, status.totalItems());
        return Math.min(1.0f, Math.max(0.0f, (float) status.progress() / (float) total));
    }

    /** True while the core shows a running network autocraft (the window's cancel button is then shown). */
    public boolean isShowingJob() {
        return !activeOutput.isEmpty();
    }

    /** Whether ME storage can pay out the finished item right now, with the power for it. */
    public boolean canTakeFinished(Player player) {
        if (level == null || level.isClientSide() || stasisStack.isEmpty()) return false;
        IGrid grid = mainNode.getGrid();
        return grid != null && mainNode.isActive() && KeyDisplay.keyOf(stasisStack) instanceof AEItemKey key
                && StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(), key, 1,
                        IActionSource.ofPlayer(player, this), Actionable.SIMULATE) > 0;
    }

    /**
     * The window's finished-craft slot: hands the player one of the finished item from ME storage and clears the
     * hologram. Without an active channel the item stays in stasis for later.
     */
    public ItemStack takeFinished(Player player) {
        if (level == null || level.isClientSide() || stasisStack.isEmpty()) return ItemStack.EMPTY;
        IGrid grid = mainNode.getGrid();
        if (grid == null || !mainNode.isActive()) return ItemStack.EMPTY;
        ItemStack out = ItemStack.EMPTY;
        // Only items can be handed out; any other finished stack type just clears.
        if (KeyDisplay.keyOf(stasisStack) instanceof AEItemKey key) {
            long extracted = StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(),
                    key, 1, IActionSource.ofPlayer(player, this));
            if (extracted > 0) {
                out = key.toStack((int) extracted);
                level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.6f, 1.4f);
            } else if (grid.getStorageService().getInventory().extract(key, 1, Actionable.SIMULATE, IActionSource.ofPlayer(player, this)) > 0) {
                // Still in storage, only the power is missing: it waits here for later.
                return ItemStack.EMPTY;
            }
        }
        stasisStack = ItemStack.EMPTY;
        syncToClient();
        return out;
    }

    /** The window's showcase slot: an item shown as a looping print while no job runs (the item is not used up). */
    public void setShowcase(ItemStack stack) {
        showcaseStack = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        if (!showcaseStack.isEmpty() && level != null) {
            completionFlashTick = level.getGameTime();
            // A display item set now shows now.
            finishedTick = level.getGameTime() - FINISHED_SHOW_TICKS;
        }
        setChanged();
        syncToClient();
    }

    /** Points the display at a CPU's running job. The server tick calls this with what it finds on the grid. */
    public void showJob(ICraftingCPU cpu, ItemStack output, float jobProgress) {
        shownCpu = cpu;
        shownLink = linkOf(cpu);
        activeOutput = output.isEmpty() ? ItemStack.EMPTY : output.copyWithCount(1);
        progress = jobProgress;
        syncToClient();
    }

    /** Cancels the job on the shown CPU if that CPU is still running the shown output. */
    public boolean cancelShownJob() {
        ICraftingCPU cpu = shownCpu;
        if (cpu == null || activeOutput.isEmpty() || !cpu.isBusy()) return false;
        CraftingJobStatus status = cpu.getJobStatus();
        if (status == null || status.crafting() == null
                || !Objects.equals(status.crafting().what(), KeyDisplay.keyOf(activeOutput))) {
            return false;
        }
        cpu.cancelJob();
        shownCpu = null;
        activeOutput = ItemStack.EMPTY;
        progress = 0.0f;
        assemblerArcs.clear();
        assemblerArcColors.clear();
        syncToClient();
        return true;
    }

    public ItemStack getActiveOutput() { return activeOutput; }

    /** True while the hologram holds the finished craft: for a while after it ends, or until taken when nothing else is set. */
    public boolean isHoldingFinished() {
        if (!activeOutput.isEmpty() || stasisStack.isEmpty()) return false;
        return showcaseStack.isEmpty() || level != null && level.getGameTime() - finishedTick < FINISHED_SHOW_TICKS;
    }

    /** What the hologram shows now: the running job, then the finished craft, then the set display item. */
    public ItemStack getShownStack() {
        if (!activeOutput.isEmpty()) return activeOutput;
        return isHoldingFinished() ? stasisStack : showcaseStack;
    }
    public float getProgress() { return progress; }
    public ItemStack getStasisStack() { return stasisStack; }
    public ItemStack getShowcaseStack() { return showcaseStack; }
    public void setShowcaseStackDirect(ItemStack stack) {
        this.showcaseStack = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        syncToClient();
    }
    public List<BlockPos> getAssemblerArcs() { return assemblerArcs; }

    private final List<MolecularAssemblerBlockEntity> nearbyAssemblers = new ArrayList<>();
    @org.jetbrains.annotations.Nullable
    private dev.oculifelis.appliedhardlight.grid.HardlightTopology assemblerTopology;
    private long assemblerGeneration = -1;

    /** Assemblers within 16 blocks, rebuilt only after a node joins or leaves the grid. */
    private List<MolecularAssemblerBlockEntity> nearbyAssemblers(IGrid grid) {
        var topology = dev.oculifelis.appliedhardlight.grid.HardlightTopology.of(grid);
        if (dev.oculifelis.appliedhardlight.grid.HardlightTopology.unchanged(topology, assemblerTopology, assemblerGeneration)) {
            return nearbyAssemblers;
        }
        nearbyAssemblers.clear();
        for (MolecularAssemblerBlockEntity asm : grid.getMachines(MolecularAssemblerBlockEntity.class)) {
            if (asm.getLevel() == level && asm.getBlockPos().distSqr(worldPosition) <= 256.0) nearbyAssemblers.add(asm);
        }
        assemblerTopology = topology;
        assemblerGeneration = topology == null ? -1 : topology.generation();
        return nearbyAssemblers;
    }
    /** Color of each arc in {@link #getAssemblerArcs()} as 0xRRGGBB, or {@link KeyColors#NONE} for the theme color. */
    public int getArcColor(int index) {
        return index < assemblerArcColors.size() ? assemblerArcColors.get(index) : KeyColors.NONE;
    }

    public float getCompletionFlash(float partialTick) {
        if (level == null) return 0f;
        float age = (level.getGameTime() - completionFlashTick) + partialTick;
        if (age < 0 || age > 16f) return 0f;
        return 1.0f - (age / 16f);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!activeOutput.isEmpty()) output.store("ActiveOutput", ItemStack.CODEC, activeOutput);
        output.putFloat("Progress", progress);
        if (!stasisStack.isEmpty()) output.store("StasisStack", ItemStack.CODEC, stasisStack);
        if (!showcaseStack.isEmpty()) output.store("ShowcaseStack", ItemStack.CODEC, showcaseStack);
        output.putLong("FlashTick", completionFlashTick);
        output.putLong("FinishedTick", finishedTick);
        output.store("AssemblerArcs", BlockPos.CODEC.listOf(), assemblerArcs);
        output.store("ArcColors", Codec.INT.listOf(), assemblerArcColors);
        upgrades.writeToNBT(output, "Upgrades");
        if (!planStack.isEmpty()) output.store("CraftPattern", ItemStack.CODEC, planStack);
        for (int i = 0; i < craftGrid.length; i++) {
            if (!craftGrid[i].isEmpty()) output.store("CraftGrid" + i, ItemStack.CODEC, craftGrid[i]);
        }
        output.putFloat("CraftProgress", craftProgress);
        output.putInt("PushDirection", pushDirection.get3DDataValue());
        List<ItemStack> held = new ArrayList<>();
        for (ItemStack s : heldOutputs) if (!s.isEmpty()) held.add(s);
        output.store("HeldOutputs", ItemStack.CODEC.listOf(), held);
    }

    /** The craft under way for a Pattern Provider is server business; clients only draw the shown job. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        for (String key : new String[]{"CraftPattern", "CraftGrid", "CraftProgress", "PushDirection", "HeldOutputs"}) tag.remove(key);
        for (int i = 0; i < craftGrid.length; i++) tag.remove("CraftGrid" + i);
        return tag;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        activeOutput = input.read("ActiveOutput", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        progress = input.getFloatOr("Progress", 0f);
        stasisStack = input.read("StasisStack", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        showcaseStack = input.read("ShowcaseStack", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        completionFlashTick = input.getLongOr("FlashTick", -100L);
        finishedTick = input.getLongOr("FinishedTick", -FINISHED_SHOW_TICKS);
        assemblerArcs.clear();
        input.read("AssemblerArcs", BlockPos.CODEC.listOf()).ifPresent(assemblerArcs::addAll);
        assemblerArcColors.clear();
        input.read("ArcColors", Codec.INT.listOf()).ifPresent(assemblerArcColors::addAll);
        readingUpgrades = true;
        try {
            upgrades.readFromNBT(input, "Upgrades");
        } finally {
            readingUpgrades = false;
        }
        planStack = input.read("CraftPattern", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        plan = null;
        for (int i = 0; i < craftGrid.length; i++) {
            craftGrid[i] = input.read("CraftGrid" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        }
        // Worlds saved by the 1.21.1 build keep the grid as one list of slots.
        for (ValueInput slot : input.childrenListOrEmpty("CraftGrid")) {
            int idx = slot.getIntOr("Slot", -1);
            if (idx >= 0 && idx < craftGrid.length && craftGrid[idx].isEmpty()) {
                craftGrid[idx] = slot.read("Item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            }
        }
        craftProgress = input.getFloatOr("CraftProgress", 0f);
        pushDirection = Direction.from3DDataValue(input.getIntOr("PushDirection", Direction.UP.get3DDataValue()));
        heldOutputs.clear();
        input.read("HeldOutputs", ItemStack.CODEC.listOf()).ifPresent(list -> {
            for (ItemStack s : list) if (!s.isEmpty()) heldOutputs.add(s);
        });
    }
}
