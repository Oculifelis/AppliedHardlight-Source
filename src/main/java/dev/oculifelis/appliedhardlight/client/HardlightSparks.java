package dev.oculifelis.appliedhardlight.client;

import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.registry.AHParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.util.RandomSource;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client spark spawner shared by the block renderers. Renderers run every frame, so each block
 * entity gets a small {@link Slot} that limits work to once per game tick, and a global budget
 * caps the sparks spawned in a single tick. Honours the vanilla particle setting.
 */
public final class HardlightSparks {
    private static final int MAX_PER_TICK = 40;
    private static final Map<Object, Slot> SLOTS = new WeakHashMap<>();
    private static final RandomSource RNG = RandomSource.create();
    private static long budgetTick = Long.MIN_VALUE;
    private static int budget;

    public static final class Slot {
        public long lastTick = Long.MIN_VALUE;
        public int span = -1;
        public int lastSpan = -1;
        /** Game tick when the bridge span last changed (bridge moving). */
        public long spanChangedAt = Long.MIN_VALUE;
        /** The bridge tiles drawn by this projector, kept between frames. */
        public final BridgeTiles.Cache tiles = new BridgeTiles.Cache();
        /** The painted barrier panes drawn by this projector. */
        public final BarrierPanes.Cache panes = new BarrierPanes.Cache();
        /** Where an emitter's beam lights the ground below it. */
        public final BeamFloor floor = new BeamFloor();
        /** The item a Holo-Core is putting together. */
        public final CraftPixels.Build build = new CraftPixels.Build();
    }

    private HardlightSparks() {}

    public static Slot slot(Object key) {
        return SLOTS.computeIfAbsent(key, k -> new Slot());
    }

    /** True the first time it is called in a given game tick for this slot. */
    public static boolean newTick(Slot slot, long gameTime) {
        if (slot.lastTick == gameTime) return false;
        slot.lastTick = gameTime;
        return true;
    }

    /** The part of the particles to show under the game's Particles setting: all, half or none. Read anew on every call. */
    public static float share() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1.0f;
            case DECREASED -> 0.5f;
            case MINIMAL -> 0.0f;
        };
    }

    /** The share of sparks to spawn, scaled by the bloom setting. */
    public static float density() {
        return share() * AHConfig.BEAM_BLOOM_INTENSITY.get().floatValue();
    }

    public static boolean roll(float chance) {
        float d = density();
        return d > 0.0f && RNG.nextFloat() < chance * d;
    }

    public static void spark(double x, double y, double z, double vx, double vy, double vz, int rgb) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (now != budgetTick) {
            budgetTick = now;
            budget = MAX_PER_TICK;
        }
        if (budget <= 0) return;
        budget--;
        Particle p = mc.particleEngine.createParticle(AHParticles.SPARK.get(), x, y, z, vx, vy, vz);
        if (p instanceof SingleQuadParticle q) {
            int c = HardlightVfx.whiten(rgb, 0.35f + RNG.nextFloat() * 0.3f);
            q.setColor(((c >> 16) & 0xFF) / 255.0f, ((c >> 8) & 0xFF) / 255.0f, (c & 0xFF) / 255.0f);
        }
    }

    /** Single spark with a random direction, spawned with the given chance. */
    public static void maybe(double x, double y, double z, float chance, double speed, int rgb) {
        if (!roll(chance)) return;
        randomSpark(x, y, z, speed, rgb);
    }

    /** A burst of sparks, thinned by the particle setting. */
    public static void burst(double x, double y, double z, int count, double speed, int rgb) {
        int n = Math.round(count * Math.min(1.0f, density()));
        for (int i = 0; i < n; i++) randomSpark(x, y, z, speed, rgb);
    }

    private static void randomSpark(double x, double y, double z, double speed, int rgb) {
        double vx = RNG.nextDouble() * 2.0 - 1.0;
        double vy = RNG.nextDouble() * 2.0 - 1.0;
        double vz = RNG.nextDouble() * 2.0 - 1.0;
        double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (l < 1.0e-3) { vy = 1.0; l = 1.0; }
        double s = speed * (0.5 + RNG.nextDouble() * 0.5) / l;
        spark(x, y, z, vx * s, vy * s, vz * s, rgb);
    }
}
