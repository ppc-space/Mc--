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
    private static final java.util.Map<WarpKind,WarpLayout.Footprint> BOUNDS=new java.util.EnumMap<>(WarpKind.class);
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
        private static Node aiming;
        @SubscribeEvent public static void right(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered e){
            var mc=Minecraft.getInstance();var n=aiming;
            if(!e.isUseItem()||n==null||mc.screen!=null||mc.player==null||n.isRemoved()
                ||mc.level!=n.getLevel()||n.stage!=Stage.AIM||!mc.player.getUUID().equals(n.operator))return;
            e.setCanceled(true);e.setSwingHand(false);
            if(e.getHand()!=net.minecraft.world.InteractionHand.MAIN_HAND)return;
            if(mc.player.isShiftKeyDown())WarpReturn.lock(n.getBlockPos(),n.getBlockPos(),true);
            else if(n.target!=null)WarpReturn.lock(n.getBlockPos(),n.target,false);
        }
        @SubscribeEvent public static void hud(net.minecraftforge.client.event.RenderGuiEvent.Post event){
            var mc=Minecraft.getInstance();var n=aiming;
            if(n==null)return;
            if(mc.player==null||n.isRemoved()||mc.level!=n.getLevel()||n.stage!=Stage.AIM
                ||!mc.player.getUUID().equals(n.operator)){aiming=null;return;}
            if(mc.screen!=null||mc.options.hideGui||n.target==null)return;
            var g=event.getGuiGraphics();int mid=g.guiWidth()/2,y=g.guiHeight()-81;
            int outside=n.outside.cardinality();
            String label=n.kind.title+"  ·  地基中心 "+n.target.toShortString();
            g.fill(mid-123,y-4,mid+123,y+24,0xc3102030);
            g.drawCenteredString(mc.font,label,mid,y,0xffbdeeff);
            g.drawCenteredString(mc.font,(outside>0?"越界 "+outside+" 格  ·  ":"")+"右键锁定  /  潜行右键取消",
                mid,y+12,outside>0?0xffff919b:0xff94f3ef);
        }
        static void add(WarpReturn shape){
            var w=Minecraft.getInstance().level;
            if(w==null||!shape.dimension().equals(w.dimension().location()))return;
            var n=new Node(shape.center(),DEVICES[0].defaultBlockState());
            n.setLevel(w);n.target=shape.center();n.turns=shape.turns();n.kind=shape.kind();n.stage=Stage.OUT;n.started=w.getGameTime();
            if(live.size()>=8)live.remove(live.keySet().iterator().next());
            live.put(shape.center(),n);
        }
        @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){live.clear();aiming=null;}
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
    @Override public boolean shouldRenderOffScreen(Node n){return n.lift!=null||n.stage!=Stage.OFF;}
    @Override public int getViewDistance(){return 128;}
    private static void vertex(VertexConsumer b,Matrix4f m,float x,float y,float z,float u,float v,int c){
        b.vertex(m,x,y,z).color(c,c,c,255).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
    }
    private static void glow(VertexConsumer b,Matrix4f m,double x,double y,double z,int rgb,int alpha){
        b.vertex(m,(float)x,(float)y,(float)z).color(rgb>>16&255,rgb>>8&255,rgb&255,alpha).endVertex();
    }
    // Both the console and the world use the same block states, skins and exposed faces.
    static void solid(WarpKind kind,PoseStack pose,MultiBufferSource buffers,double scan,int layer,double time){
        var cells=WarpPattern.layout(kind);
        var m=pose.last().pose();
        if(kind!=WarpKind.ORBIT){
            var pattern=WarpPattern.of(kind);
            var renderer=Minecraft.getInstance().getBlockRenderer();
            for(var piece:pattern.pieces(net.minecraft.core.BlockPos.ZERO,0)){
                if(piece.state()==null||piece.at().getY()<scan||layer>=0&&piece.at().getY()!=layer)continue;
                pose.pushPose();
                try{
                    double dy=time<0?0:WarpLayout.drop(piece.at().getX(),piece.at().getY(),piece.at().getZ()+pattern.shift,kind.height,time);
                    if(dy<0)continue;
                    pose.translate(piece.at().getX()-.5,piece.at().getY()+dy-.5,piece.at().getZ()+pattern.shift-.5);
                    renderer.renderSingleBlock(piece.state(),pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                }finally{pose.popPose();}
            }
        }else{
            for(int j=0;j<SKINS.length;j++){
                var b=buffers.getBuffer(RenderType.entityCutoutNoCull(SKINS[j]));
                for(var c:cells){
                    if(c.skin()!=9+j||c.y()<scan||layer>=0&&c.y()!=layer)continue;
                    double dy=time<0?0:WarpLayout.drop(c.x(),c.y(),c.z(),kind.height,time);
                    if(dy<0)continue;
                    boolean separated=time>=0&&time<WarpLayout.landing(c.x(),c.y(),c.z(),kind.height)+.36;
                    for(int f=0;f<6;f++){
                        if(!separated&&(c.faces()&(1<<f))==0&&!(f==2&&c.y()-1<scan)&&!(layer>=0&&(f==2||f==3)))continue;
                        int shade=c.y()-scan<1.5?255:f==3?245:f==2?134:f<2?185:221;
                        for(int k=0;k<4;k++){
                            int p=FACES[f][k];
                            vertex(b,m,c.x()+(p&1)-.5f,c.y()+(float)dy+((p>>1)&1)-.5f,c.z()+((p>>2)&1)-.5f,
                                k==1||k==2?1:0,k>=2?1:0,shade);
                        }
                    }
                }
            }
        }
    }
    private static void body(Node n,PoseStack pose,MultiBufferSource buffers,double scan,double t){
        var cells=WarpPattern.layout(n.kind);
        var m=pose.last().pose();
        boolean ghost=n.stage==Stage.AIM||n.stage==Stage.PLAN||n.stage==Stage.PROJECT;
        boolean building=n.stage==Stage.IN;
        if(!ghost)solid(n.kind,pose,buffers,building?Double.NEGATIVE_INFINITY:scan,-1,building?t:-1);
        if(n.stage==Stage.STILL)return;
        var b=buffers.getBuffer(RenderType.lightning());
        for(int i=0;i<cells.length;i++){
            var c=cells[i];
            if(building){
                double dy=WarpLayout.drop(c.x(),c.y(),c.z(),n.kind.height,t);
                if(dy<0)continue;
                double age=t-WarpLayout.landing(c.x(),c.y(),c.z(),n.kind.height);
                if(age>=.13)continue;
                // Short, crossed amber trails in flight and a gold flash on contact.
                if(dy>0){
                    for(int axis=0;axis<2;axis++)for(int j=0;j<4;j++){
                        boolean tip=j==1||j==2;
                        double w=(j<2?-1:1)*(tip?.025:.21);
                        glow(b,m,c.x()+(axis==0?w:0),c.y()+dy+(tip?2.1:.42),c.z()+(axis==1?w:0),
                            tip?0xff6c14:0xffdf76,tip?0:164);
                    }
                }else for(int f=0;f<6;f++)for(int p:FACES[f])
                    glow(b,m,c.x()+((p&1)-.5)*1.012,c.y()+(((p>>1)&1)-.5)*1.012,
                        c.z()+(((p>>2)&1)-.5)*1.012,0xffbd47,(int)(112*(1-age/.13)));
                continue;
            }
            boolean bad=ghost&&n.outside.get(i);
            if(n.stage==Stage.PROJECT?c.y()<scan:c.y()>=scan)continue;
            if(ghost&&!bad){
                var at=Printer.offset(n.center(),n.turns,c.x(),c.y(),c.z());
                bad=!n.getLevel().hasChunkAt(at)||!n.getLevel().getBlockState(at).isAir();
            }
            for(int f=0;f<6;f++)if((c.faces()&(1<<f))!=0)for(int p:FACES[f])
                glow(b,m,c.x()+((p&1)-.5)*.92,c.y()+(((p>>1)&1)-.5)*.92,c.z()+(((p>>2)&1)-.5)*.92,
                  bad?0xff3516:c.y()==0?0x23d8bd:0x38bdfa,bad?155:c.y()==0?88:54);
        }
    }
    private static void ring(VertexConsumer b,Matrix4f m,double y,double radius,double width,int rgb){
        for(int i=0;i<112;i++)for(int j=0;j<4;j++){
            double a=(i+(j==1||j==2?1:0))*PI/56,r=radius+(j<2?width:0);
            glow(b,m,r*cos(a),y,r*sin(a),rgb,206);
        }
    }
    // A world-aligned light curtain spans the entire bounding footprint. The sprite accents its centre.
    private static void curtain(VertexConsumer b,Matrix4f m,double rx,double rz,double dz,double top,double scan,double t,boolean printing){
        double fade=max(0,min(1,min((t-.08)*6,(2.03-t)*5)));
        if(fade==0)return;
        int shade=printing?0xff921e:0x45eaff,edge=printing?0xffeb98:0x99ffff;
        double base=max(-.46,top*(1-min(1,(t-.08)*5)));
        for(int side=0;side<4;side++){
            double x=side==0||side==3?-rx:rx,z=dz+(side<2?-rz:rz);
            double dx=side==0?2*rx:side==2?-2*rx:0,dzStep=side==1?2*rz:side==3?-2*rz:0;
            int bands=(int)ceil(2*(abs(dx)+abs(dzStep)));
            for(int j=0;j<bands;j++){
                double a=(double)j/bands,c=(double)(j+1)/bands;
                int alpha=(int)(fade*(j==0||j==bands-1?74:19+12*sin(12*t+j)));
                double u=x+a*dx,v=z+a*dzStep,r=x+c*dx,s=z+c*dzStep;
                glow(b,m,u,base,v,shade,alpha);glow(b,m,r,base,s,shade,alpha);
                glow(b,m,r,top,s,printing?0xff5430:0x3265ff,alpha/4);glow(b,m,u,top,v,printing?0xff5430:0x3265ff,alpha/4);
                if(scan>=base&&scan<top){
                    glow(b,m,u,scan,v,edge,195);glow(b,m,r,scan,s,edge,195);
                    glow(b,m,r,scan+.12,s,printing?0xff801c:0x20bddd,120);glow(b,m,u,scan+.12,v,printing?0xff801c:0x20bddd,120);
                }
            }
        }
    }
    private static void constructionBeam(VertexConsumer b,Matrix4f m,double radius,double height,double t){
        double fade=min(1,min(t*5,(2.2-t)*4));
        if(fade<=0)return;
        // White-hot centre with six orbiting amber filaments flowing down towards the foundation.
        for(int i=-1;i<7;i++){
            double width=i<=0?.035:.013;
            for(int k=0;k<48;k++){
                for(int j=0;j<4;j++){
                    double u=(k+(j==1||j==2?1:0))/48.;
                    double a=i*PI/3+u*4.8+t*3.2;
                    double r=i<=0?0:radius*(.28+.12*sin(6*u+5*t));
                    double offset=(j<2?-1:1)*width*radius;
                    double side=i<=0?i*PI/2:a+PI/2;
                    double x=r*cos(a)+offset*cos(side),z=r*sin(a)+offset*sin(side);
                    double y=u*height-.45;
                    int alpha=(int)(fade*(i<=0?95:60+45*sin(17*u+t*10)));
                    glow(b,m,x,y,z,i<=0?0xffe9a0:0xff851b,alpha);
                }
            }
        }
        for(int i=0;i<4;i++){
            double q=(t*.85+i*.25)%1;
            ring(b,m,(1-q)*height-.45,radius*(.12+.55*q),.07,0xffac35);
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
        if(n.getLevel()==null||!n.station())return;
        if(n.lift!=null||n.rank>0)StationRenderer.draw(n,partial,pose,buffers);
        if(n.stage==Stage.OFF||n.lift!=null)return;
        if(n.stage==Stage.AIM){
            var viewer=n.operator==null?null:n.getLevel().getPlayerByUUID(n.operator);
            if(viewer==null)return;
            if(viewer==Minecraft.getInstance().player)Returns.aiming=n;
            var at=WarpPreview.aim(viewer,partial);
            if(at==null){n.target=null;return;}
            if(!at.equals(n.target)){n.target=at;n.coverage();}
        }
        var size=BOUNDS.computeIfAbsent(n.kind,k->WarpLayout.bounds(WarpPattern.layout(k)));
        double elapsed=max(0,min(2.2,(n.getLevel().getGameTime()-n.started+partial)/20.0));
        double t=switch(n.stage){case IN,PROJECT->elapsed;case STILL->2.2;case OUT->2.2-elapsed;default->0;};
        double q=max(0,min(1,(t-.33)/1.29)),scan=size.height()+1-(size.height()+3)*q*q*(3-2*q);
        double rx=size.radiusX();
        double rz=size.radiusZ(),dz=size.offsetZ();
        double radius=rx+.15;
        var delta=n.center().subtract(n.getBlockPos());
        pose.pushPose();
        try{
            pose.translate(.5+delta.getX(),.5+delta.getY(),.5+delta.getZ());
            pose.pushPose();
            pose.mulPose(new Quaternionf().rotationY((float)(-n.turns*PI/2)));
            body(n,pose,buffers,scan,t);
            if(n.stage==Stage.AIM||n.stage==Stage.PLAN){
                var lines=buffers.getBuffer(RenderType.lines());
                LevelRenderer.renderLineBox(pose,lines,-.505,-.49,-.505,.505,.505,.505,1f,.74f,.11f,1f);
                LevelRenderer.renderLineBox(pose,lines,-rx,-.48,dz-rz,rx,size.height()-.5,dz+rz,.18f,.85f,1f,.64f);
            }
            if(n.busy())curtain(buffers.getBuffer(RenderType.lightning()),pose.last().pose(),rx,rz,dz,
                size.height()+max(6,rx),scan,t,n.stage==Stage.IN);
            pose.popPose();
            pose.translate(Blueprint.rotatedX(n.turns,0,1)*dz,0,Blueprint.rotatedZ(n.turns,0,1)*dz);
            if(n.stage!=Stage.STILL){
                var b=buffers.getBuffer(RenderType.lightning());var m=pose.last().pose();
                boolean building=n.stage==Stage.IN;
                ring(b,m,-.45,radius,.11,building?0xff9220:0x36bedc);
                if(n.busy()){
                    if(scan>-.5&&scan<size.height()+.5){
                        ring(b,m,scan,radius*1.06,.17,building?0xffefac:0xa1ffff);
                        ring(b,m,scan+.39,radius*1.11,.075,building?0xff7923:0x62d9fb);
                    }
                    if(building){
                        constructionBeam(b,m,radius,size.height()+max(6,rx),t);
                        return;
                    }
                    float width=(float)(radius/15);
                    pose.scale(width,(float)((size.height()+max(6,rx))/40.5),width);
                    beam(pose,buffers,t);
                }
            }
        }finally{pose.popPose();}
    }
}
