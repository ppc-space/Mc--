package dev.voidaperture;

import com.mojang.blaze3d.vertex.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import org.joml.Quaternionf;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.*;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/** PixelFX shadow/black-hole and arcane/portal. See META-INF/PIXELFX-LICENSE.txt and qa/pixelfx/export.mjs. */
@OnlyIn(Dist.CLIENT)
final class PixelFxRenderer extends RenderType {
    // PixelFX projects the black hole 70 px above the ground anchor (92,124).
    // Align the shadow (92,54), not the sheet midpoint, with the actual travel trigger.
    private static final float SCALE=3.0f/140;
    private static final MultiBufferSource.BufferSource BATCH=MultiBufferSource.immediate(new BufferBuilder(16384));
    private static final RenderType BODY=layer("black_hole_raw",TRANSLUCENT_TRANSPARENCY);
    private static final RenderType GLOW=layer("black_hole_light",ADDITIVE_TRANSPARENCY);
    private static final RenderType PORTAL=layer("natural_portal_raw",TRANSLUCENT_TRANSPARENCY);
    private static final RenderType AURA=layer("natural_portal_light",ADDITIVE_TRANSPARENCY);
    private static final RenderType SPARK=layer("orbit_spark",ADDITIVE_TRANSPARENCY);
    private static final HorizonAnimation.Uv FULL=new HorizonAnimation.Uv(0,0,1,1);

    private PixelFxRenderer(){
        super("va_horizon",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1024,false,false,()->{},()->{});
    }

    private static RenderType layer(String name,TransparencyStateShard blend){
        var texture=ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"textures/effect/"+name+".png");
        // Eyes shader samples unlit texels without an alpha cutoff. Keep terrain depth testing,
        // but never write the rectangular bounds of the billboard to the depth buffer.
        return create("va_horizon_"+name,DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1024,false,false,
            CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER)
                .setTextureState(new TextureStateShard(texture,false,false)).setTransparencyState(blend)
                .setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                .setCullState(NO_CULL).createCompositeState(false));
    }

    static void draw(ClientLevel level,RenderLevelStageEvent event,List<BlockPos> cores){
        if(cores.isEmpty())return;
        var camera=event.getCamera();
        var eye=camera.getPosition();
        int frame=HorizonAnimation.frame(level.getGameTime(),event.getPartialTick());
        var uv=HorizonAnimation.FRAMES[frame];
        var poses=event.getPoseStack();
        // Server sends far-to-near, only for loaded stations with an open entrance.
        for(var pos:cores){
            if(!level.hasChunkAt(pos))continue;
            var state=level.getBlockState(pos);
            if(!state.is(SingularityBlocks.CORE.get())||state.getValue(SingularityBlocks.PHASE)!=SingularityBlocks.Phase.GATE)continue;
            var mouth=pos.relative(state.getValue(WarehouseBlocks.FACING).getOpposite(),2).above(2);
            if(!level.hasChunkAt(mouth)||!event.getFrustum().isVisible(new AABB(mouth).inflate(2)))continue;
            var delta=Vec3.atCenterOf(mouth).subtract(eye);
            float visibility=HorizonAnimation.visibility(delta.length());
            if(visibility<=0)continue;
            poses.pushPose();
            try{
                poses.translate(delta.x,delta.y,delta.z);
                poses.mulPose(camera.rotation());
                paint(poses.last(),uv,BODY,92*SCALE,54*SCALE,-78*SCALE,255,Math.round(visibility*255));
                // Additive blending scales RGB, not alpha.
                paint(poses.last(),uv,GLOW,92*SCALE,54*SCALE,-78*SCALE,Math.round(visibility*255),255);
            }finally{poses.popPose();}
        }
    }

    static void drawNatural(Minecraft mc,RenderLevelStageEvent event,Surface s,Vec3 delta,boolean back){
        var poses=event.getPoseStack();
        double time=NaturalVortex.time(mc.level.getGameTime(),event.getPartialTick(),s.pos().asLong());
        var uv=NaturalVortex.UV[NaturalVortex.frame(time)];
        var turn=com.mojang.math.Axis.YP.rotationDegrees(-s.face().toYRot());
        poses.pushPose();
        try{
            poses.translate(delta.x,delta.y,delta.z);
            poses.mulPose(turn);
            float width=76*NaturalVortex.X, top=72*NaturalVortex.Y, bottom=-44*NaturalVortex.Y;
            paint(poses.last(),uv,PORTAL,width,top,bottom,back?145:255,255);
            paint(poses.last(),uv,AURA,width,top,bottom,back?75:255,255);
            var quality=mc.options.particles().get();
            if(back||delta.lengthSqr()>24*24||quality==ParticleStatus.MINIMAL)return;
            double intensity=Math.min(1,(24-delta.length())/4);
            // Each mote orbits in wall coordinates, but its sprite always faces the camera.
            var facing=new Quaternionf(turn).conjugate().mul(event.getCamera().rotation());
            int count=quality==ParticleStatus.DECREASED?6:NaturalVortex.COUNT;
            int tail=quality==ParticleStatus.DECREASED?2:NaturalVortex.TAIL;
            var buffer=BATCH.getBuffer(SPARK);
            for(int i=0;i<count;i++)for(int k=0;k<tail;k++){
                var p=NaturalVortex.spark(time,i,k);
                poses.pushPose();
                poses.translate(p.x(),p.y(),p.depth());
                poses.mulPose(facing);
                quad(poses.last(),buffer,FULL,p.radius(),p.radius(),-p.radius(),
                    (int)(p.red()*intensity),(int)(p.green()*intensity),(int)(p.blue()*intensity),255);
                poses.popPose();
            }
            BATCH.endBatch(SPARK);
        }finally{poses.popPose();}
    }

    static void cavity(PoseStack pose,long tick,float partial){
        var uv=HorizonAnimation.FRAMES[HorizonAnimation.frame(tick,partial)];
        pose.pushPose();
        pose.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        paint(pose.last(),uv,BODY,1.32f,.78f,-1.12f,255,255);
        paint(pose.last(),uv,GLOW,1.32f,.78f,-1.12f,185,255);
        pose.popPose();
    }
    private static void paint(PoseStack.Pose pose,HorizonAnimation.Uv uv,RenderType type,
                              float width,float top,float bottom,int rgb,int alpha){
        quad(pose,BATCH.getBuffer(type),uv,width,top,bottom,rgb,rgb,rgb,alpha);
        BATCH.endBatch(type);
    }
    private static void quad(PoseStack.Pose pose,VertexConsumer v,HorizonAnimation.Uv uv,
                             float width,float top,float bottom,int r,int g,int b,int alpha){
        vertex(pose,v,-width,bottom,uv.left(),uv.bottom(),r,g,b,alpha);
        vertex(pose,v, width,bottom,uv.right(),uv.bottom(),r,g,b,alpha);
        vertex(pose,v, width,top,uv.right(),uv.top(),r,g,b,alpha);
        vertex(pose,v,-width,top,uv.left(),uv.top(),r,g,b,alpha);
    }
    private static void vertex(PoseStack.Pose pose,VertexConsumer v,float x,float y,float u,float t,int r,int g,int b,int alpha){
        v.vertex(pose.pose(),x,y,0).color(r,g,b,alpha).uv(u,t)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
            .normal(pose.normal(),0,0,1).endVertex();
    }
}
