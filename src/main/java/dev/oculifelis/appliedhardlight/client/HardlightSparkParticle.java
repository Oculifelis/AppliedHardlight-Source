package dev.oculifelis.appliedhardlight.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** Small four-frame hardlight spark that drifts, slows and fades. */
public class HardlightSparkParticle extends TextureSheetParticle {
    private final SpriteSet sprites;

    protected HardlightSparkParticle(ClientLevel level, double x, double y, double z,
                                     double xd, double yd, double zd, SpriteSet sprites) {
        super(level, x, y, z, xd, yd, zd);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 7 + this.random.nextInt(5);
        this.quadSize = 0.07f + this.random.nextFloat() * 0.04f;
        this.friction = 0.80f;
        this.gravity = 0.0f;
        this.hasPhysics = false;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            this.setSpriteFromAge(this.sprites);
            float life = (float) this.age / (float) this.lifetime;
            this.alpha = life < 0.6f ? 1.0f : Math.max(0.0f, 1.0f - (life - 0.6f) / 0.4f);
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new HardlightSparkParticle(level, x, y, z, xd, yd, zd, this.sprites);
        }
    }
}
