package dev.voidaperture;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VoidAperture.ID, value = Dist.CLIENT)
public final class Overlay {
    private static final String[] MAP = {"natural", "anchor_idle", "anchor_linked", "anchor_paused", "anchor_broken"};
    private static final double[] SAMPLES = {0, -.92, .92};
    private static final ResourceLocation POWER_ICON=ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"textures/item/fold_energy_cell.png");
    private static final ResourceLocation FEED_ICON=ResourceLocation.fromNamespaceAndPath("minecraft","textures/item/hopper.png");
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new BufferBuilder(2048));
    private static Visuals.Snapshot current;
    static void receive(Visuals.Snapshot packet) { current = packet; }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { current = null; }

    // Suppress predicted bucket placement after the client sends its use-on-block packet.
    @SubscribeEvent public static void click(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        if (!e.getLevel().isClientSide || current == null || !current.dimension().equals(e.getLevel().dimension().location())
                || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || !Controls.bucket(e.getItemStack())) return;
        var face = new Surface(e.getPos(), e.getHitVec().getDirection());
        var state=e.getLevel().getBlockState(face.pos());
        if (state.is(WarehouseBlocks.PORT.get()) && state.getValue(WarehouseBlocks.ROLE).ordinal()>=3) {
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }
        for (var d : current.faces()) if (d.worm() && face.equals(d.wall())) {
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || current == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !current.dimension().equals(mc.level.dimension().location()) || mc.player == null) return;
        Vec3 camera = e.getCamera().getPosition();
        for (var d : current.faces()) {
            Surface s = d.wall();
            if (!mc.level.hasChunkAt(s.pos())) continue;
            boolean natural = d.style() == 0;
            var host=mc.level.getBlockState(s.pos());
            boolean chest=!natural&&host.is(net.minecraft.world.level.block.Blocks.CHEST);
            if (!natural && !chest && !host.isCollisionShapeFullBlock(mc.level, s.pos())) continue;
            Vec3 n = Vec3.atLowerCornerOf(s.face().getNormal());
            Vec3 center = Vec3.atCenterOf(s.pos()).add(n.scale(chest?.4395:.502));
            if(chest)center=center.add(0,-.0625,0);
            if (natural) center = center.add(0, 0.5, 0);
            boolean back = camera.subtract(center).dot(n) <= 0;
            if (camera.distanceToSqr(center) > 48 * 48 || back && !natural) continue;
            Vec3 up = n.y == 0 ? new Vec3(0, 1, 0) : new Vec3(0, 0, -n.y);
            Vec3 right = up.cross(n).scale(chest?.4375:.5);
            up = up.scale(natural ? 1 : chest?.4375:.5);
            AABB bounds = new AABB(center.subtract(right).subtract(up), center.add(right).add(up)).inflate(.005);
            if (!e.getFrustum().isVisible(natural ? bounds.inflate(.65) : bounds) || !visible(mc, camera, center, right, up)) continue;
            if (natural) {
                PixelFxRenderer.drawNatural(mc,e,s,center.subtract(camera),back);
                continue;
            }
            var texture = ResourceLocation.fromNamespaceAndPath(VoidAperture.ID, "textures/aperture/" + MAP[d.base()] + ".png");
            var buf = BUFFERS.getBuffer(RenderType.entityTranslucentCull(texture));
            var pose = e.getPoseStack().last();
            Vec3 c = center.subtract(camera);
            vertex(buf, pose, c.subtract(right).subtract(up), n, 0, 1);
            vertex(buf, pose, c.add(right).subtract(up), n, 1, 1);
            vertex(buf, pose, c.add(right).add(up), n, 1, 0);
            vertex(buf, pose, c.subtract(right).add(up), n, 0, 0);
            if(d.style()>=9){
                var icon=BUFFERS.getBuffer(RenderType.entityCutoutNoCull(d.style()>12?POWER_ICON:FEED_ICON));
                var mark=c.add(n.scale(.005));
                var dx=right.scale(.36);
                var dy=up.scale(.36);
                vertex(icon,pose,mark.subtract(dx).subtract(dy),n,0,1);
                vertex(icon,pose,mark.add(dx).subtract(dy),n,1,1);
                vertex(icon,pose,mark.add(dx).add(dy),n,1,0);
                vertex(icon,pose,mark.subtract(dx).add(dy),n,0,0);
            }
        }
        BUFFERS.endBatch();
        if(!current.gates().isEmpty())PixelFxRenderer.draw(mc.level,e,current.gates());
    }

    private static boolean visible(Minecraft mc, Vec3 camera, Vec3 center, Vec3 right, Vec3 up) {
        for (double x : SAMPLES) for (double y : SAMPLES) {
            Vec3 target = center.add(right.scale(x)).add(up.scale(y));
            var ray = new ClipContext(camera, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player);
            if (mc.level.clip(ray).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    private static void vertex(VertexConsumer v, PoseStack.Pose pose, Vec3 pos, Vec3 normal, float u, float t) {
        v.vertex(pose.pose(), (float) pos.x, (float) pos.y, (float) pos.z)
                .color(255, 255, 255, 255).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }
}
