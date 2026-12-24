package dev.oculifelis.appliedhardlight.compat;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.data.KeyColors;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Applied Thaumaturge support (config group appliedThaumaturgeCompat). Its classes are looked up by name only when
 * the group is on, so nothing here touches them while the mod is missing or the group is off.
 */
public final class AppliedThaumaturgeCompat {
    public static final Identifier ESSENTIA_TYPE = Identifier.fromNamespaceAndPath("appliedthaumaturge", "essentia");
    /** Arcane Assembler arcs use this aspect's color from the key color table. */
    public static final Identifier ARCANE_ASPECT = Identifier.fromNamespaceAndPath("thaumaturge", "praecantatio");
    static final String ASSEMBLER_CLASS = "com.traverse.appliedthaumaturge.assembler.ArcaneAssemblerBlockEntity";
    static final String PROVIDER_CLASS = "com.traverse.appliedthaumaturge.block.entity.InfusionProviderBlockEntity";

    private static boolean resolved;
    @Nullable private static Class<?> assemblerClass;
    @Nullable private static Class<?> providerClass;
    @Nullable private static MethodHandle assemblerBusy;
    @Nullable private static MethodHandle assemblerProgress;

    private AppliedThaumaturgeCompat() {}

    public static boolean active() {
        return AHFeatures.APPLIED_THAUMATURGE_COMPAT.on();
    }

    private static synchronized void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            assemblerClass = Class.forName(ASSEMBLER_CLASS);
            providerClass = Class.forName(PROVIDER_CLASS);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            assemblerBusy = lookup.findVirtual(assemblerClass, "isBusy", MethodType.methodType(boolean.class));
            assemblerProgress = lookup.findVirtual(assemblerClass, "getProgress", MethodType.methodType(int.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            AppliedHardlightMod.LOGGER.warn("Applied Thaumaturge machines not found, Holo-Core arcs from them are off: {}", e.toString());
            assemblerClass = null;
            providerClass = null;
        }
    }

    /** Whether both machine classes were found; for the GameTests. */
    public static boolean machinesFound() {
        if (!active()) return false;
        resolve();
        return assemblerClass != null && providerClass != null;
    }

    public static boolean isEssentia(@Nullable AEKey key) {
        return key != null && ESSENTIA_TYPE.equals(key.getType().getId());
    }

    /** Stored essentia per aspect key on the grid, for spotting what an infusion draws. */
    public static Map<AEKey, Long> essentiaSnapshot(IGrid grid) {
        Map<AEKey, Long> out = new HashMap<>();
        for (var entry : grid.getStorageService().getCachedInventory()) {
            if (isEssentia(entry.getKey())) out.put(entry.getKey(), entry.getLongValue());
        }
        return out;
    }

    /** The aspect whose stored amount fell the most between two snapshots, or null when nothing was drawn. */
    @Nullable
    public static AEKey mostDrawn(Map<AEKey, Long> before, Map<AEKey, Long> after) {
        AEKey best = null;
        long bestDrop = 0;
        for (var e : before.entrySet()) {
            long drop = e.getValue() - after.getOrDefault(e.getKey(), 0L);
            if (drop > bestDrop) {
                bestDrop = drop;
                best = e.getKey();
            }
        }
        return best;
    }

    /**
     * Adds an arc for every working Arcane Assembler and, while essentia is being drawn from the grid, every
     * Infusion Provider within 16 blocks of the Holo-Core. Each arc gets its color from the key color table.
     */
    public static void addArcs(IGrid grid, Level level, BlockPos core, @Nullable AEKey drawn,
                               List<BlockPos> arcs, List<Integer> colors, int max) {
        if (!active()) return;
        resolve();
        if (assemblerClass == null || providerClass == null) return;
        int arcane = KeyColors.tint(ESSENTIA_TYPE, ARCANE_ASPECT);
        for (Object o : grid.getMachines(assemblerClass)) {
            if (arcs.size() >= max) return;
            if (!(o instanceof BlockEntity be) || be.getLevel() != level || be.getBlockPos().distSqr(core) > 256.0) continue;
            if (assemblerWorking(o)) {
                arcs.add(be.getBlockPos());
                colors.add(arcane);
            }
        }
        if (drawn == null) return;
        int color = KeyColors.tint(drawn);
        for (Object o : grid.getMachines(providerClass)) {
            if (arcs.size() >= max) return;
            if (!(o instanceof BlockEntity be) || be.getLevel() != level || be.getBlockPos().distSqr(core) > 256.0) continue;
            arcs.add(be.getBlockPos());
            colors.add(color);
        }
    }

    private static boolean assemblerWorking(Object assembler) {
        try {
            return (boolean) assemblerBusy.invoke(assembler) || (int) assemblerProgress.invoke(assembler) > 0;
        } catch (Throwable t) {
            return false;
        }
    }
}
