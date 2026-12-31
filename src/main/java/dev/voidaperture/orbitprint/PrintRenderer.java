package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.core.SectionPos;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import static java.lang.Math.*;
import static dev.voidaperture.orbitprint.Blueprint.*;

/** The client never mutates inventory, world blocks or server formation. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class PrintRenderer implements BlockEntityRenderer<Printer> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(OrbitPrint.printerType,ctx->new PrintRenderer());
    }
    private static final double SKIN_DEPTH=1d/1024;
    private final RandomSource skinRandom=RandomSource.create(0L);
    private static final int[] GHOST={0x76cdde,0xc08bff,0xffc65a};
    private static final int[][] FACES={{0,4,6,2},{5,1,3,7},{1,0,2,3},{4,5,7,6},{2,6,7,3},{1,5,4,0}};
    @Override public boolean shouldRenderOffScreen(Printer p){return true;}
    @Override public int getViewDistance(){return 128;}
    @Override public boolean shouldRender(Printer p,Vec3 camera){
        var a=p.center();
        return camera.distanceToSqr(a.getX()+.5,a.getY()+16.5,a.getZ()+.5)<128*128;
    }
    private static void light(VertexConsumer b,Matrix4f m,double x,double y,double z,int c,int alpha){
        b.vertex(m,(float)x,(float)y,(float)z).color(c>>16&255,c>>8&255,c&255,alpha).endVertex();
    }
    private static void cube(VertexConsumer b,Matrix4f m,double x,double y,double z,double r,int c,int alpha){
        for(int f=0;f<6;f++)for(int id:FACES[f]){
            float u=(float)(x+((id&1)==0?-r:r)),v=(float)(y+((id&2)==0?-r:r)),w=(float)(z+((id&4)==0?-r:r));
            light(b,m,u,v,w,c,alpha);
        }
    }
    // Structural surfaces are batched by TripodModels, exactly in the collision cells.
    private static void construction(Printer p,PoseStack pose,MultiBufferSource buffers,double t){
        Matrix4f m=pose.last().pose();
        if(p.phase==Printer.Phase.IDLE)return;
        VertexConsumer b=buffers.getBuffer(RenderType.lightning());
        for(int i=p.built.nextClearBit(0);i<p.required();i=p.built.nextClearBit(i+1)){
            Cell c=p.prism!=null?null:PLAN.get(i);
            int a=(int)(32+16*cos(4*t-i*.03));
            var pos=p.prism!=null?p.prism.get(i):new Voxel(c.x(),c.y(),c.z(),0);
            cube(b,m,pos.x(),pos.y(),pos.z(),.454,GHOST[Printer.ingredient(i,p.prism).ordinal()],a);
        }
    }
    /** Draw the same baked block as a printed cell without replacing the actual repair block. */
    private void repairSkins(Printer p,PoseStack pose,MultiBufferSource buffers){
        if(p.phase!=Printer.Phase.FORMED||p.built.cardinality()!=p.required()||p.manual.isEmpty())return;
        var world=p.getLevel();
        var renderer=Minecraft.getInstance().getBlockRenderer();
        var layer=RenderType.solid();
        // The block tessellator already applies face shading and ambient occlusion.
        // An entity shader would light these vertices a second time.
        var vertices=buffers.getBuffer(layer);
        var origin=p.getBlockPos();
        for(int slot=p.manual.nextSetBit(0);slot>=0&&slot<SIZE;slot=p.manual.nextSetBit(slot+1)){
            if(!needsRepairSkin(true,p.built,p.manual,slot))continue;
            var at=p.target(slot);
            if(!world.hasChunkAt(at)||world.getBlockState(at).getBlock().asItem()!=Printer.item(PLAN.get(slot).material()))continue;
            var formed=OrbitPrint.surface(slot,p.turns,p.prism,true);
            pose.pushPose();
            try{
                // This pass uses world axes; the block-state skin already accounts for rotation.
                pose.translate(at.getX()-origin.getX()-SKIN_DEPTH,at.getY()-origin.getY()-SKIN_DEPTH,
                    at.getZ()-origin.getZ()-SKIN_DEPTH);
                float size=(float)(1+2*SKIN_DEPTH);
                pose.scale(size,size,size);
                renderer.getModelRenderer().tesselateBlock(world,renderer.getBlockModel(formed),formed,at,pose,vertices,
                    true,skinRandom,formed.getSeed(at),OverlayTexture.NO_OVERLAY,ModelData.EMPTY,layer);
            }finally{pose.popPose();}
        }
    }
    private static void console(Printer p,PoseStack pose,MultiBufferSource buffers,double t){
        var mc=net.minecraft.client.Minecraft.getInstance();
        var cam=mc.gameRenderer.getMainCamera();
        if(mc.options.hideGui||cam.getPosition().distanceToSqr(Vec3.atCenterOf(p.getBlockPos()))>144)return;
        // The label sits outside the front face, below the first overhead crossbar.
        pose.pushPose();
        boolean formed=p.phase==Printer.Phase.FORMED;
        pose.translate(0,(formed?2.77:1.02)+.045*sin(t*3),.64);
        pose.mulPose(new Quaternionf().rotationY((float)(p.turns*PI/2)));
        pose.mulPose(cam.rotation());
        pose.scale(-.018f,-.018f,.018f);
        String hint=(formed?"▼  穹轨主控器  ·  ":"▼  打印核心  ·  ")+mc.options.keyUse.getTranslatedKeyMessage().getString();
        mc.font.drawInBatch(hint,-mc.font.width(hint)*.5f,0,0xffb6ffff,false,
            pose.last().pose(),buffers,net.minecraft.client.gui.Font.DisplayMode.NORMAL,0xdb122332,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
    @Override public void render(Printer p,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        if(p.getLevel()==null)return;
        // Structural repair skins do not depend on the player's particle setting.
        if(p.prism==null)repairSkins(p,pose,buffers);
        double time=(p.getLevel().getGameTime()+(double)partial)/20d;
        pose.pushPose();
        try{
            pose.translate(.5,.5,.5);
            pose.mulPose(new Quaternionf().rotationY((float)(-p.turns*PI/2)));
            console(p,pose,buffers,time);
            pose.translate(0,0,-14);
            if(p.phase!=Printer.Phase.FORMED||p.built.cardinality()!=p.required()){
                construction(p,pose,buffers,time);return;
            }
        }finally{pose.popPose();}
    }

    // A tall array can be visible while its controller at the south foot is culled.
    @Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT)
    public static final class Formed {
        private static final MultiBufferSource.BufferSource buffers=MultiBufferSource.immediate(new BufferBuilder(65536));
        private static boolean active(Minecraft mc,Printer p){
            return !p.isRemoved()&&p.getLevel()==mc.level&&p.phase==Printer.Phase.FORMED
                &&p.built.cardinality()==p.required()&&mc.level.hasChunkAt(p.getBlockPos())
                &&mc.level.getBlockEntity(p.getBlockPos())==p;
        }
        @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
            if(e.phase!=TickEvent.Phase.END)return;
            var mc=Minecraft.getInstance();
            if(mc.level==null)return;
            Member.reconcile();
            // Identical state packets do not invalidate an already baked chunk mesh.
            for(var p:Printer.CLIENT_PRINTERS){
                if(p.visualRefresh<=0||--p.visualRefresh!=0||!active(mc,p))continue;
                var sections=new java.util.HashSet<SectionPos>();
                sections.add(SectionPos.of(p.getBlockPos()));
                for(int i=0;i<p.total();i++)sections.add(SectionPos.of(p.target(i)));
                if(p.prism==PrismPlan.TRIO)Member.dirty.addAll(sections);
                for(var section:sections)if(mc.level.hasChunkAt(section.origin()))
                    mc.levelRenderer.setSectionDirty(section.x(),section.y(),section.z());
            }
        }
        @SubscribeEvent public static void render(RenderLevelStageEvent e){
            if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
            var mc=Minecraft.getInstance();
            if(mc.level==null||Printer.CLIENT_PRINTERS.isEmpty())return;
            var camera=e.getCamera().getPosition();
            var pose=e.getPoseStack();
            for(var p:Printer.CLIENT_PRINTERS){
                if(!active(mc,p))continue;
                var center=p.center();
                // Position-color crystal meshes have no terrain fog. Cull them with the machine.
                int range=p.prism==null?128:Math.min(128,mc.options.getEffectiveRenderDistance()*16-8);
                if(camera.distanceToSqr(center.getX()+.5,center.getY()+16.5,center.getZ()+.5)>=range*range)continue;
                pose.pushPose();
                try{
                    pose.translate(center.getX()+.5-camera.x,center.getY()+.5-camera.y,center.getZ()+.5-camera.z);
                    pose.mulPose(new Quaternionf().rotationY((float)(-p.turns*PI/2)));
                    if(p.prism!=null)PrismArray.render(p,(mc.level.getGameTime()+(double)e.getPartialTick())/20,
                        pose.last().pose(),e.getProjectionMatrix(),mc.options.particles().get());
                    else drawLights(p,e.getPartialTick(),pose,buffers);
                }finally{pose.popPose();}
            }
            buffers.endBatch();
        }
    }
    private static void drawLights(Printer p,float partial,PoseStack pose,MultiBufferSource buffers){
        long now=p.getLevel().getGameTime();
        double time=(now+(double)partial)/20d;
        var particles=Minecraft.getInstance().options.particles().get();
        boolean minimal=particles==ParticleStatus.MINIMAL;
        boolean reduced=particles==ParticleStatus.DECREASED;
        int stride=minimal?4:reduced?2:1;
        double age=p.formedAt>now?3:(now-p.formedAt+(double)partial)/20d;
        // Keep the continuous tracks and beam even with decorative particles off.
        var trail=buffers.getBuffer(RenderType.lightning());
        for(int band=0;band<2;band++)for(int i=0;i<144;i+=stride){
            double a=i*PI/72+(band==0?time:-time)*.35;
            double r=8.2+band*2.3,tilt=band==0?1.22:-.98;
            double u=a+(PI/72)*stride;
            var m=pose.last().pose();
            for(int j=0;j<4;j++){
                double theta=j==0||j==3?a:u,rad=r+(j<2?-.026:.026);
                light(trail,m,rad*cos(theta),16+rad*sin(theta)*sin(tilt),
                    rad*sin(theta)*cos(tilt),band==0?0xd9ffff:0x78dae0,166);
            }
            if(!minimal)cube(trail,pose.last().pose(),r*cos(a),16+r*sin(a)*sin(tilt),r*sin(a)*cos(tilt),
                i%12==0?.13:.052,band==0?0xbeffff:0x6fced4,182);
        }
        effects(buffers.getBuffer(RenderType.lightning()),pose.last().pose(),time,age,reduced,minimal);
    }
    private static void effects(VertexConsumer b,Matrix4f m,double t,double age,boolean reduced,boolean minimal){
        // Counter-rotating particle paths run outside all four towers.
        float distance=m.getTranslation(new org.joml.Vector3f()).length();
        int samples=distance>80?48:distance>45?96:176;
        if(minimal)samples=0;
        else if(reduced)samples/=2;
        for(int band=0;band<2;band++){
            int dir=band==0?-1:1;
            for(int j=0;j<samples;j++){
                double phi=2*PI*j/samples+dir*.335*t+band*.88;
                double r=15.35+band*.35+.12*sin(3*phi+.55*t);
                double y=12+dir*(.53+.23*cos(phi*3+.3*t));
                double wave=pow(.5+.5*cos(phi*5-dir*t*3.04+band*.88),7);
                cube(b,m,r*sin(phi),y,r*cos(phi),.035+.054*wave,
                     wave>.83?0xe7ffff:band==0?0xb2eded:0x96d0db,(int)(95+149*wave));
            }
        }
        for(int j=0;j<samples/2;j++){
            double a=j*2.4+.35*t,y=(j*11.127+t*(1.6+j%5*.28))%33,r=16.18+.72*sin(5*j+t);
            cube(b,m,r*sin(a),y,r*cos(a),.046,j%2==0?0xbeebf2:0x78bfcf,136);
        }
        double h=min(100,(age-.5)*42);
        if(h<=0)return;
        for(int layer=0;layer<4;layer++){
            int c=layer==0?0xf2ffff:layer==1?0x9cebed:0x4eafc8;
            int alpha=switch(layer){case 0->237;case 1->116;case 2->52;default->24;};
            for(int j=0;j<16;j++){
                double a=PI*j/8,u=a+PI/8;
                for(double y=0;y<h;y+=8){
                    double top=min(h,y+8),r=radius(y,layer,t),s=radius(top,layer,t);
                    light(b,m,r*sin(a),19.5+y,r*cos(a),c,alpha);
                    light(b,m,r*sin(u),19.5+y,r*cos(u),c,alpha);
                    light(b,m,s*sin(u),19.5+top,s*cos(u),c,alpha);
                    light(b,m,s*sin(a),19.5+top,s*cos(a),c,alpha);
                }
            }
        }
        for(int i=0;i<samples/2;i++){
            double y=(i*4.51+t*(5+i%7))%58;
            if(y>h)continue;
            double r=radius(y,2,t)+.93+.73*sin(i),a=2.4*i+y*.15;
            cube(b,m,r*sin(a),19.5+y,r*cos(a),.055,0xc3f9ff,184);
        }
    }
    private static double radius(double y,int layer,double t){
        return (.20+.21*layer)*(1+.05*sin(5*t-y)+min(.85,max(0,y-14)*.126));
    }
}
