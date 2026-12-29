package dev.oculifelis.appliedhardlight.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.client.BarrierPanes;
import dev.oculifelis.appliedhardlight.client.BridgeTiles;
import dev.oculifelis.appliedhardlight.client.HardlightSparks;
import dev.oculifelis.appliedhardlight.client.HardlightVfx;
import dev.oculifelis.appliedhardlight.client.LateFloors;
import dev.oculifelis.appliedhardlight.client.LateRails;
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
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class BridgeProjectorBER implements BlockEntityRenderer<BridgeProjectorBlockEntity> {
    private static final int MAX_SCAN = 64;
    /** Ticks without a span change before the bridge counts as stopped. */
    private static final int SETTLE_TICKS = 3;

    private final BridgeTiles tiles = new BridgeTiles();

    public BridgeProjectorBER(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(BridgeProjectorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buf, int packedLight, int packedOverlay) {
        Level level = be.getLevel();
        if (level == null) return;
        Direction facing = be.getBlockState().getValue(BridgeProjectorBlock.FACING);
        HardlightTheme theme = be.getTheme();
        long gameTime = level.getGameTime();
        double time = (gameTime % 24000L) + partialTick;
        int halfWidth = be.getBridgeHalfWidth();

        HardlightSparks.Slot slot = HardlightSparks.slot(be);
        if (HardlightSparks.newTick(slot, gameTime)) {
            scanSpan(level, be.getBlockPos(), facing, halfWidth, slot, theme);
        }
        int span = Math.max(0, slot.span);

        PoseStack.Pose p = pose.last();

        BridgeProjectorBlockEntity.Status st = be.getStatus();
        if (st == BridgeProjectorBlockEntity.Status.ACTIVE && span == 0) {
            LightBeam.camera(be, p);
            LightBeam.colors(theme);
            LightFan.glow(p, buf.getBuffer(HardlightVfx.GLOW), facing, time * theme.scanlineSpeed());
            LightFan.light(p, buf.getBuffer(SoftBeam.ADD), facing, time * theme.scanlineSpeed());
        }

        Direction side = be.getSideDir();
        LateRails.Lines lines = span > 0 ? drawTiles(be, level, facing, side, halfWidth, span, theme, gameTime, partialTick, pose, buf) : null;
        // A working barrier or room seal has no bridge tiles, so its span is 0 as well.
        drawPanes(be, level, slot, theme, gameTime, partialTick, pose, buf);
        if (span <= 0) return;
        boolean patterned = be.getBridgePattern() != BridgeTileStyle.CLASSIC;
        double sinceMove = sinceMove(slot, gameTime, partialTick);
        LateRails.Shape rails = (at, vc) -> drawWalkway(at, vc, facing, side, halfWidth, span, theme, patterned, sinceMove);
        // The rails come after the color of the pattern and before the depth of its lines, so it cannot cut gaps in them.
        if (lines != null && LateRails.usable()) {
            LateRails.add(be.getBlockPos(), rails, lines);
            return;
        }
        rails.draw(p, buf.getBuffer(HardlightVfx.GLOW));
        if (lines != null) lines.shape().draw(p, buf.getBuffer(TileLight.lineDepth(lines.texture())));
    }

    /** Tiles in the projector's own pattern and theme color. Unpainted ones, all of them in the plain look, show the block model. */
    @Nullable
    private LateRails.Lines drawTiles(BridgeProjectorBlockEntity be, Level level, Direction facing, Direction side, int halfWidth, int span,
                           HardlightTheme theme, long gameTime, float partialTick, PoseStack pose, MultiBufferSource buf) {
        BridgeTileStyle style = be.getBridgePattern();
        if (style == BridgeTileStyle.CLASSIC && theme.id().equals(HardlightTheme.DEFAULT_ID)) {
            BridgeTiles.idle(HardlightSparks.slot(be).tiles);
            return null;
        }
        BridgeTiles.Skin skin = tiles.skin(style, theme.id());
        if (skin == null) return null;
        List<BridgeTiles.Tile> scratch = BridgeTiles.cached(HardlightSparks.slot(be).tiles, level, be.getBlockPos(),
                facing, side, halfWidth, span, style, gameTime);
        if (scratch.isEmpty()) return null;
        BlockPos pos = be.getBlockPos();
        // A guide scene is its own level with its own camera, so the player's camera says nothing about which faces show.
        boolean preview = level != Minecraft.getInstance().level;
        double loopTime = BridgeTiles.loopTime(gameTime, partialTick);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double cx = preview ? BridgeTiles.NO_CAMERA : cam.x - pos.getX(), cy = cam.y - pos.getY(), cz = cam.z - pos.getZ();
        PoseStack.Pose p = pose.last();
        boolean late = !preview && style == BridgeTileStyle.CLASSIC;
        if (late) LateFloors.add(pos, scratch, skin, loopTime, facing);
        if (!late || LateFloors.drawnEarly()) BridgeTiles.drawFloors(p, buf.getBuffer(preview ? BridgeTiles.culled(skin.floor()) : TileLight.field(skin.floor())),
                scratch, skin, loopTime, cx, cy, cz, late ? LateFloors.HALF : BridgeTiles.WHITE);
        BridgeTiles.drawRims(p, buf.getBuffer(preview ? BridgeTiles.culled(skin.rim()) : RenderType.entityTranslucent(skin.rim())),
                scratch, cx, cy, cz);
        return preview || late ? null : new LateRails.Lines(skin.floor(),
                (at, vc) -> BridgeTiles.drawFloors(at, vc, scratch, skin, loopTime, cx, cy, cz, TileLight.LINE_CUTOFF));
    }

    private void drawPanes(BridgeProjectorBlockEntity be, Level level, HardlightSparks.Slot slot, HardlightTheme theme,
                           long gameTime, float partialTick, PoseStack pose, MultiBufferSource buf) {
        List<BarrierPanes.Pane> panes = BarrierPanes.cached(slot.panes, be, level, gameTime);
        BridgeTiles.Skin skin = panes.isEmpty() ? null : tiles.paneSkin(theme.id());
        if (skin == null) return;
        BlockPos pos = be.getBlockPos();
        boolean preview = level != Minecraft.getInstance().level;
        double loopTime = BridgeTiles.loopTime(gameTime, partialTick);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double cx = preview ? BridgeTiles.NO_CAMERA : cam.x - pos.getX(), cy = cam.y - pos.getY(), cz = cam.z - pos.getZ();
        BarrierPanes.draw(pose.last(), buf.getBuffer(preview ? BridgeTiles.culled(skin.floor()) : TileLight.field(skin.floor())),
                panes, skin, loopTime, cx, cy, cz, BridgeTiles.WHITE);
        if (!preview) BarrierPanes.draw(pose.last(), buf.getBuffer(TileLight.lineDepth(skin.floor())), panes, skin, loopTime, cx, cy, cz, TileLight.LINE_CUTOFF);
    }

    /** Edge rails along the projected walkway, a sweeping frame and an end frame. */
    private static void drawWalkway(PoseStack.Pose p, VertexConsumer vc, Direction facing, Direction sideDir, int halfWidth,
                                    int span, HardlightTheme theme, boolean patterned, double sinceMove) {
        double fx = facing.getStepX(), fy = facing.getStepY(), fz = facing.getStepZ();
        double sx = sideDir.getStepX(), sy = sideDir.getStepY(), sz = sideDir.getStepZ();
        // third axis completes the frame
        double ux = fy * sz - fz * sy, uy = fz * sx - fx * sz, uz = fx * sy - fy * sx;
        double out = HardlightVfx.PX * 0.15;
        double hw = (halfWidth + 0.5) + out;
        double hu = 0.5 + out;
        double t = HardlightVfx.PX * 0.35;
        int rail = patterned ? BridgeTiles.WHITE : HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.4f), 0.85f);

        double startD = 0.5, endD = span + 0.5;
        double[] corner = {-hw, -hu, hw, -hu, hw, hu, -hw, hu};
        for (int c = 0; c < 4; c++) {
            double ow = corner[c * 2], ou = corner[c * 2 + 1];
            double ox = 0.5 + sx * ow + ux * ou, oy = 0.5 + sy * ow + uy * ou, oz = 0.5 + sz * ow + uz * ou;
            HardlightVfx.bar(p, vc, ox + fx * startD, oy + fy * startD, oz + fz * startD,
                    ox + fx * endD, oy + fy * endD, oz + fz * endD, t, rail);
        }

        // While the bridge extends or retracts the frame waits on the tip; once it stops, the sweep starts again.
        double sweep = sinceMove < 0 ? endD : startD + ((sinceMove * 0.12 * theme.scanlineSpeed()) % (endD - startD));
        frame(p, vc, fx, fy, fz, sx, sy, sz, ux, uy, uz, sweep, hw, hu, t,
                patterned ? BridgeTiles.WHITE : HardlightVfx.rgba(HardlightVfx.whiten(theme.coreColor(), 0.5f), 0.75f));
        frame(p, vc, fx, fy, fz, sx, sy, sz, ux, uy, uz, endD, hw, hu, t * 1.4,
                HardlightVfx.rgba(HardlightVfx.whiten(theme.glowColor(), 0.3f), 0.95f));
    }

    private static void frame(PoseStack.Pose p, VertexConsumer vc, double fx, double fy, double fz,
                              double sx, double sy, double sz, double ux, double uy, double uz,
                              double d, double hw, double hu, double t, int col) {
        double cx = 0.5 + fx * d, cy = 0.5 + fy * d, cz = 0.5 + fz * d;
        double ax = cx - sx * hw - ux * hu, ay = cy - sy * hw - uy * hu, az = cz - sz * hw - uz * hu;
        double bx = cx + sx * hw - ux * hu, by = cy + sy * hw - uy * hu, bz = cz + sz * hw - uz * hu;
        double ex = cx + sx * hw + ux * hu, ey = cy + sy * hw + uy * hu, ez = cz + sz * hw + uz * hu;
        double gx = cx - sx * hw + ux * hu, gy = cy - sy * hw + uy * hu, gz = cz - sz * hw + uz * hu;
        HardlightVfx.bar(p, vc, ax, ay, az, bx, by, bz, t, col);
        HardlightVfx.bar(p, vc, bx, by, bz, ex, ey, ez, t, col);
        HardlightVfx.bar(p, vc, ex, ey, ez, gx, gy, gz, t, col);
        HardlightVfx.bar(p, vc, gx, gy, gz, ax, ay, az, t, col);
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
    public boolean shouldRenderOffScreen(BridgeProjectorBlockEntity be) {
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
