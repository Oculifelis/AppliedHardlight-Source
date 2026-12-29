package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.client.BarrierPanes;
import dev.oculifelis.appliedhardlight.client.BridgeTiles;
import dev.oculifelis.appliedhardlight.client.HardlightGlow;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.NearRails;
import dev.oculifelis.appliedhardlight.client.LightBeam;
import dev.oculifelis.appliedhardlight.client.LightFan;
import dev.oculifelis.appliedhardlight.client.SoftBeam;
import dev.oculifelis.appliedhardlight.client.TileLight;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class BridgeProjectorBER implements BlockEntityRenderer<BridgeProjectorBlockEntity, BridgeProjectorBER.State> {
    private static final int MAX_SCAN = 64;
    /** Ticks without a span change before the bridge counts as stopped. */
    private static final int SETTLE_TICKS = 3;

    public static final class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        Direction side = Direction.EAST;
        BridgeProjectorBlockEntity.Status status = BridgeProjectorBlockEntity.Status.UNPOWERED;
        HardlightTheme theme = HardlightTheme.DEFAULT;
        double time;
        int halfWidth;
        int span;
        double sinceMove;
        double loopTime;
        BridgeTiles.@Nullable Skin skin;
        final List<BridgeTiles.Tile> tiles = new ArrayList<>();
        BridgeTiles.@Nullable Skin paneSkin;
        final List<BarrierPanes.Pane> panes = new ArrayList<>();
        double camX, camY, camZ;
        /** Not the player's world (a guide scene): its camera is not the one passed in. */
        boolean preview;
        /** A painted Classic bridge: its even fill is drawn after water. */
        boolean late;
    }

    private final BridgeTiles tileSkins = new BridgeTiles();

    public BridgeProjectorBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BridgeProjectorBlockEntity be, State s, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, s, partialTick, camera, breakProgress);
        s.facing = be.getBlockState().getValue(BridgeProjectorBlock.FACING);
        s.side = be.getSideDir();
        s.status = be.getStatus();
        s.theme = be.getTheme();
        s.halfWidth = be.getBridgeHalfWidth();
        s.span = 0;
        Level level = be.getLevel();
        if (level == null) return;
        long gameTime = level.getGameTime();
        s.time = (gameTime % 24000L) + partialTick;
        HardlightSparks.Slot slot = HardlightSparks.slot(be);
        if (HardlightSparks.newTick(slot, gameTime)) {
            scanSpan(level, be.getBlockPos(), s.facing, s.halfWidth, slot, s.theme);
        }
        s.span = Math.max(0, slot.span);
        s.sinceMove = sinceMove(slot, gameTime, partialTick);
        s.loopTime = BridgeTiles.loopTime(gameTime, partialTick);
        s.skin = null;
        s.tiles.clear();
        s.paneSkin = null;
        s.panes.clear();
        BlockPos pos = be.getBlockPos();
        s.preview = level != Minecraft.getInstance().level;
        s.camX = s.preview ? BridgeTiles.NO_CAMERA : camera.x - pos.getX();
        s.camY = camera.y - pos.getY();
        s.camZ = camera.z - pos.getZ();
        BridgeTileStyle style = be.getBridgePattern();
        boolean classic = style == BridgeTileStyle.CLASSIC;
        s.late = classic && !s.preview;
        if (classic && s.theme.id().equals(HardlightTheme.DEFAULT_ID)) {
            BridgeTiles.idle(slot.tiles);
        } else if (s.span > 0) {
            s.skin = tileSkins.skin(style, s.theme.id());
            if (s.skin != null) {
                s.tiles.addAll(BridgeTiles.cached(slot.tiles, level, pos, s.facing, s.side, s.halfWidth, s.span, style, gameTime));
            }
        }
        s.panes.addAll(BarrierPanes.cached(slot.panes, be, level, gameTime));
        if (!s.panes.isEmpty()) s.paneSkin = tileSkins.paneSkin(s.theme.id());
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        Direction facing = s.facing;
        HardlightTheme theme = s.theme;
        double time = s.time;
        int halfWidth = s.halfWidth;
        int span = s.span;
        BridgeProjectorBlockEntity.Status st = s.status;

        if (st == BridgeProjectorBlockEntity.Status.ACTIVE && span == 0) {
            // Barriers and room seals have no bridge tiles, so light fans out of the slit instead.
            double cx = s.camX, cy = s.camY, cz = s.camZ;
            double fanTime = time * theme.scanlineSpeed();
            HardlightGlow.submit(collector, pose, (p, vc) -> {
                LightBeam.camera(cx, cy, cz, p);
                LightBeam.colors(theme);
                LightFan.glow(p, vc, facing, fanTime);
            });
            collector.order(1).submitCustomGeometry(pose, SoftBeam.ADD, (p, add) -> {
                LightBeam.camera(cx, cy, cz, p);
                LightBeam.colors(theme);
                LightFan.light(p, add, facing, fanTime);
            });
        }
        if (span > 0) {
            // Pattern color draws at 0 and rims at 0 or 1. Finish the rails and sweep before line depth.
            boolean white = !s.preview && !s.late;
            // Improved Transparency ignores the order. Solid rails are drawn first there and keep their white.
            boolean solid = white && !TileLight.needsDepth();
            // The tiles tell whether the bridge has gaps.
            NearRails near = solid && s.tiles.size() == span * (2 * halfWidth + 1)
                    ? new NearRails(facing, s.side, halfWidth, span, s.camX, s.camY, s.camZ) : null;
            Bars bars = near == null ? HardlightVfx::bar : near::bar;
            if (solid) collector.submitCustomGeometry(pose, HardlightGlow.SOLID,
                    (p, vc) -> drawWalkway(p, vc, facing, s.side, halfWidth, span, theme, time, s.sinceMove, true, true, bars));
            else HardlightGlow.submit(collector, white ? 2 : 0, pose,
                    (p, vc) -> drawWalkway(p, vc, facing, s.side, halfWidth, span, theme, time, s.sinceMove, white, false, bars));
        }

        // Tiles in the projector's own pattern and theme color. Unpainted ones show the block model.
        BridgeTiles.Skin skin = s.skin;
        if (skin != null && !s.tiles.isEmpty()) {
            List<BridgeTiles.Tile> tiles = List.copyOf(s.tiles);
            double loopTime = s.loopTime;
            double cx = s.camX, cy = s.camY, cz = s.camZ;
            boolean preview = s.preview;
            SubmitNodeCollector.CustomGeometryRenderer floors = (p, vc) -> BridgeTiles.drawFloors(p, vc, tiles, skin, loopTime, cx, cy, cz, BridgeTiles.WHITE);
            if (preview) collector.submitCustomGeometry(pose, BridgeTiles.culled(skin.floor()), floors);
            else if (s.late) TileLight.submitEven(collector, pose, skin.floor(), facing,
                    (p, vc, color) -> BridgeTiles.drawFloors(p, vc, tiles, skin, loopTime, cx, cy, cz, color));
            else TileLight.submit(collector, pose, skin.floor(), floors);
            collector.submitCustomGeometry(pose, preview ? BridgeTiles.culled(skin.rim()) : RenderTypes.entityTranslucent(skin.rim()),
                    (p, vc) -> BridgeTiles.drawRims(p, vc, tiles, cx, cy, cz));
        }
        BridgeTiles.Skin paneSkin = s.paneSkin;
        if (paneSkin != null) {
            List<BarrierPanes.Pane> panes = List.copyOf(s.panes);
            double loopTime = s.loopTime;
            double cx = s.camX, cy = s.camY, cz = s.camZ;
            SubmitNodeCollector.CustomGeometryRenderer faces = (p, vc) -> BarrierPanes.draw(p, vc, panes, paneSkin, loopTime, cx, cy, cz);
            if (s.preview) collector.submitCustomGeometry(pose, BridgeTiles.culled(paneSkin.floor()), faces);
            else TileLight.submitPane(collector, pose, paneSkin.floor(), faces);
        }
    }

    /** Draws one bar. */
    private interface Bars {
        void bar(PoseStack.Pose p, VertexConsumer vc, double ax, double ay, double az,
                 double bx, double by, double bz, double half, int argb);
    }

    /** Edge rails along the projected walkway, a sweeping frame and an end frame. */
    private static void drawWalkway(PoseStack.Pose p, VertexConsumer vc, Direction facing, Direction sideDir, int halfWidth,
                                    int span, HardlightTheme theme, double time, double sinceMove, boolean white,
                                    boolean solid, Bars bars) {
        double fx = facing.getStepX(), fy = facing.getStepY(), fz = facing.getStepZ();
        double sx = sideDir.getStepX(), sy = sideDir.getStepY(), sz = sideDir.getStepZ();
        // third axis completes the frame
        double ux = fy * sz - fz * sy, uy = fz * sx - fx * sz, uz = fx * sy - fy * sx;
        double out = HardlightVfx.PX * 0.15;
        double hw = (halfWidth + 0.5) + out;
        double hu = 0.5 + out;
        double t = HardlightVfx.PX * 0.35;
        int rail = white ? 0xFFFFFFFF : HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.4f), 0.85f);

        double startD = 0.5, endD = span + 0.5;
        double[] corner = {-hw, -hu, hw, -hu, hw, hu, -hw, hu};
        for (int c = 0; c < 4; c++) {
            double ow = corner[c * 2], ou = corner[c * 2 + 1];
            double ox = 0.5 + sx * ow + ux * ou, oy = 0.5 + sy * ow + uy * ou, oz = 0.5 + sz * ow + uz * ou;
            bars.bar(p, vc, ox + fx * startD, oy + fy * startD, oz + fz * startD,
                    ox + fx * endD, oy + fy * endD, oz + fz * endD, t, rail);
        }

        // While the bridge extends or retracts the frame waits on the tip; once it stops, the sweep starts again.
        double sweep = sinceMove < 0 ? endD : startD + ((sinceMove * 0.12 * theme.scanlineSpeed()) % (endD - startD));
        frame(p, vc, fx, fy, fz, sx, sy, sz, ux, uy, uz, sweep, hw, hu, t,
                white ? 0xFFFFFFFF : HardlightVfx.rgba(HardlightVfx.whiten(theme.coreColor(), 0.5f), 0.75f), bars);
        frame(p, vc, fx, fy, fz, sx, sy, sz, ux, uy, uz, endD, hw, hu, t * 1.4,
                HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.3f), solid ? 1.0f : 0.95f), bars);
    }

    private static void frame(PoseStack.Pose p, VertexConsumer vc, double fx, double fy, double fz,
                              double sx, double sy, double sz, double ux, double uy, double uz,
                              double d, double hw, double hu, double t, int col, Bars bars) {
        double cx = 0.5 + fx * d, cy = 0.5 + fy * d, cz = 0.5 + fz * d;
        double ax = cx - sx * hw - ux * hu, ay = cy - sy * hw - uy * hu, az = cz - sz * hw - uz * hu;
        double bx = cx + sx * hw - ux * hu, by = cy + sy * hw - uy * hu, bz = cz + sz * hw - uz * hu;
        double ex = cx + sx * hw + ux * hu, ey = cy + sy * hw + uy * hu, ez = cz + sz * hw + uz * hu;
        double gx = cx - sx * hw + ux * hu, gy = cy - sy * hw + uy * hu, gz = cz - sz * hw + uz * hu;
        bars.bar(p, vc, ax, ay, az, bx, by, bz, t, col);
        bars.bar(p, vc, bx, by, bz, ex, ey, ez, t, col);
        bars.bar(p, vc, ex, ey, ez, gx, gy, gz, t, col);
        bars.bar(p, vc, gx, gy, gz, ax, ay, az, t, col);
    }

    /** Ticks since the bridge stopped moving, or -1 while it still extends or retracts. */
    private static double sinceMove(HardlightSparks.Slot slot, long gameTime, float partialTick) {
        if (slot.spanChangedAt == Long.MIN_VALUE) return gameTime + partialTick;
        long settled = slot.spanChangedAt + SETTLE_TICKS;
        return gameTime < settled ? -1.0 : (gameTime - settled) + partialTick;
    }

    private static final int MAX_CENTER_GAP = 2;

    /** Counts projected tiles in front of the projector and sparks the ones that just appeared. */
    private static void scanSpan(Level level, BlockPos pos, Direction facing, int halfWidth,
                                 HardlightSparks.Slot slot, HardlightTheme theme) {
        int span = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int k = 1; k <= MAX_SCAN; k++) {
            m.setWithOffset(pos, facing.getStepX() * k, facing.getStepY() * k, facing.getStepZ() * k);
            // Look past a short gap, so tiles beyond a block placed on the middle line are still drawn.
            if (level.getBlockState(m).is(AHBlocks.HARDLIGHT_TILE.get())) span = k;
            else if (k - span > MAX_CENTER_GAP) break;
        }
        int before = slot.span;
        slot.span = span;
        if (span != before) slot.spanChangedAt = level.getGameTime();
        if (before < 0 || span <= before) return;
        int glow = theme.glowColor();
        for (int k = before + 1; k <= span; k++) {
            double x = pos.getX() + 0.5 + facing.getStepX() * k;
            double y = pos.getY() + 0.5 + facing.getStepY() * k;
            double z = pos.getZ() + 0.5 + facing.getStepZ() * k;
            HardlightSparks.burst(x, y + 0.5, z, halfWidth > 0 ? 4 : 2, 0.07, glow);
        }
    }

    @Override
    public int getViewDistance() {
        // Tiles drawn here should stay in sight about as far as block models do.
        return 256;
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(BridgeProjectorBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        Direction f = be.getBlockState().getValue(BridgeProjectorBlock.FACING);
        double ex = f.getStepX() * (MAX_SCAN + 1), ey = f.getStepY() * (MAX_SCAN + 1), ez = f.getStepZ() * (MAX_SCAN + 1);
        AABB box = new AABB(pos.getX() + Math.min(0, ex), pos.getY() + Math.min(0, ey), pos.getZ() + Math.min(0, ez),
                pos.getX() + 1 + Math.max(0, ex), pos.getY() + 1 + Math.max(0, ey), pos.getZ() + 1 + Math.max(0, ez))
                .inflate(Math.max(2.0, be.getBridgeHalfWidth() + 1.0));
        // Room seal panes can stand on any side of the projector.
        AABB field = be.fieldBox();
        return field == null ? box : box.minmax(field);
    }
}
