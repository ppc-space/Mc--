package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import static java.lang.Math.*;
import static dev.voidaperture.orbitprint.WarpPreview.*;

@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class WarpRenderer implements BlockEntityRenderer<Node> {
    private static final ResourceLocation SHEET=OrbitPrint.id("textures/effect/orbit_descent.png");
    private static final ResourceLocation[] SKINS=java.util.Arrays.stream(
        "vault rib current lock phase aether pupil orbit_command orbit_printer_shell".split(" "))
        .map(name->OrbitPrint.id("textures/block/"+name+".png")).toArray(ResourceLocation[]::new);
    private static final int[][] FACES={{6,2,0,4},{3,7,5,1},{0,1,5,4},{6,7,3,2},{2,3,1,0},{7,6,4,5}};
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(type,ctx->new WarpRenderer());
    }
    @Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT)
    public static final class Returns {
        private static final java.util.Map<net.minecraft.core.BlockPos,Node> live=new java.util.LinkedHashMap<>();
        private static final MultiBufferSource.BufferSource buffers=MultiBufferSource.immediate(new BufferBuilder(4096));
        private static final WarpRenderer renderer=new WarpRenderer();
        static void add(WarpReturn shape){
            var w=Minecraft.getInstance().level;
            if(w==null||!shape.dimension().equals(w.dimension().location()))return;
            var n=new Node(shape.center(),DEVICES[0].defaultBlockState());
            n.setLevel(w);n.distance=0;n.turns=shape.turns();n.stage=Stage.OUT;n.started=w.getGameTime();
            if(live.size()>=8)live.remove(live.keySet().iterator().next());
            live.put(shape.center(),n);
        }
        @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){live.clear();}
        @SubscribeEvent public static void render(net.minecraftforge.client.event.RenderLevelStageEvent e){
            if(live.isEmpty()||e.getStage()!=net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
            var w=Minecraft.getInstance().level;
            live.values().removeIf(n->w==null||n.getLevel()!=w||w.getGameTime()-n.started>=44||w.getGameTime()<n.started);
            var pose=e.getPoseStack();var camera=e.getCamera().getPosition();
            for(var n:live.values()){
                var pos=n.getBlockPos();
                pose.pushPose();
                try{
                    pose.translate(pos.getX()-camera.x,pos.getY()-camera.y,pos.getZ()-camera.z);
                    renderer.render(n,e.getPartialTick(),pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                }finally{pose.popPose();}
            }
            buffers.endBatch();
        }
    }
    @Override public boolean shouldRenderOffScreen(Node n){return n.stage!=Stage.OFF;}
    @Override public int getViewDistance(){return 128;}
    private static void vertex(VertexConsumer b,Matrix4f m,float x,float y,float z,float u,float v,int c){
        b.vertex(m,x,y,z).color(c,c,c,255).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
    }
    private static void glow(VertexConsumer b,Matrix4f m,double x,double y,double z,int rgb,int alpha){
        b.vertex(m,(float)x,(float)y,(float)z).color(rgb>>16&255,rgb>>8&255,rgb&255,alpha).endVertex();
    }
    private static void body(Node n,Matrix4f m,MultiBufferSource buffers,double scan){
        var cells=WarpLayout.CELLS;
        if(n.stage!=Stage.PLAN){
            for(int j=0;j<SKINS.length;j++){
                var b=buffers.getBuffer(RenderType.entityCutoutNoCull(SKINS[j]));
                for(var c:cells){
                    if(c.skin()!=9+j||c.y()<scan)continue;
                    for(int f=0;f<6;f++){
                        if((c.faces()&(1<<f))==0&&!(f==2&&c.y()-1<scan))continue;
                        int shade=c.y()-scan<1.5?255:f==3?245:f==2?134:f<2?185:221;
                        for(int k=0;k<4;k++){
                            int p=FACES[f][k];
                            vertex(b,m,c.x()+(p&1)-.5f,c.y()+((p>>1)&1)-.5f,c.z()+((p>>2)&1)-.5f,
                                k==1||k==2?1:0,k>=2?1:0,shade);
                        }
                    }
                }
            }
        }
        if(n.stage==Stage.STILL)return;
        var b=buffers.getBuffer(RenderType.lightning());
        for(int i=0;i<cells.length;i++){
            var c=cells[i];
            boolean bad=n.stage==Stage.PLAN&&n.outside.get(i);
            if(c.y()>=scan)continue;
            for(int f=0;f<6;f++)if((c.faces()&(1<<f))!=0)for(int p:FACES[f])
                glow(b,m,c.x()+((p&1)-.5)*.92,c.y()+(((p>>1)&1)-.5)*.92,c.z()+(((p>>2)&1)-.5)*.92,
                  bad?0xff3516:0x38c6ed,bad?146:46);
        }
    }
    private static void ring(VertexConsumer b,Matrix4f m,double y,double radius,double width,int rgb){
        for(int i=0;i<112;i++)for(int j=0;j<4;j++){
            double a=(i+(j==1||j==2?1:0))*PI/56,r=radius+(j<2?width:0);
            glow(b,m,r*cos(a),y,r*sin(a),rgb,206);
        }
    }
    private static void beam(PoseStack pose,MultiBufferSource buffers,double t){
        int frame=(int)min(66,max(0,round(t*30)));
        float u=(frame%9*160+.5f)/1440,v=(frame/9*192+.5f)/1536;
        float right=u+159f/1440,bottom=v+191f/1536;
        pose.pushPose();
        pose.mulPose(new Quaternionf().rotationY((float)toRadians(-Minecraft.getInstance().gameRenderer.getMainCamera().getYRot())));
        var b=buffers.getBuffer(RenderType.entityTranslucentEmissive(SHEET));var m=pose.last().pose();
        vertex(b,m,-20,40.5f,0,u,v,255);vertex(b,m,-20,-7.5f,0,u,bottom,255);
        vertex(b,m,20,-7.5f,0,right,bottom,255);vertex(b,m,20,40.5f,0,right,v,255);
        pose.popPose();
    }
    @Override public void render(Node n,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        if(n.getLevel()==null||n.stage==Stage.OFF||!n.getBlockState().is(DEVICES[0]))return;
        double elapsed=max(0,min(2.2,(n.getLevel().getGameTime()-n.started+partial)/20.0));
        double t=switch(n.stage){case IN->elapsed;case STILL->2.2;case OUT->2.2-elapsed;default->0;};
        double q=max(0,min(1,(t-.33)/1.29)),scan=33-35*q*q*(3-2*q);
        var delta=n.center().subtract(n.getBlockPos());
        pose.pushPose();
        try{
            pose.translate(.5+delta.getX(),.5,.5+delta.getZ());
            pose.pushPose();
            pose.mulPose(new Quaternionf().rotationY((float)(-n.turns*PI/2)));
            body(n,pose.last().pose(),buffers,scan);
            pose.popPose();
            if(n.stage!=Stage.STILL){
                var b=buffers.getBuffer(RenderType.lightning());var m=pose.last().pose();
                ring(b,m,-.45,15,.11,0x36bedc);
                if(n.busy()){
                    if(scan>-.5&&scan<32.5){
                        ring(b,m,scan,16,.22,0xa1ffff);ring(b,m,scan+.39,16.65,.075,0x62d9fb);
                    }
                    beam(pose,buffers,t);
                }
            }
        }finally{pose.popPose();}
    }
}
