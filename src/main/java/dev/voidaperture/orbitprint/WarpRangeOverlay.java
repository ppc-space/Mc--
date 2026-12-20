package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.vertex.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static dev.voidaperture.orbitprint.WarpPreview.*;

@Mod.EventBusSubscriber(modid=OrbitPrint.ID,value=Dist.CLIENT)
public final class WarpRangeOverlay {
    private static final MultiBufferSource.BufferSource BUFFER=MultiBufferSource.immediate(new BufferBuilder(65536));
    private static final int BASE=0x48eadf,ADDED=0xae92ff;
    private record Cache(List<BlockPos> crystals,List<WarpField.Edge> edges){}
    private static final java.util.Map<Node,Cache> cache=new java.util.WeakHashMap<>();
    static boolean showing(BlockPos at){
        var w=Minecraft.getInstance().level;
        return w!=null&&w.getBlockEntity(at) instanceof Node n&&n.rangeVisible;
    }
    private static boolean visible(Node n){
        var mc=Minecraft.getInstance();
        return n.rangeVisible&&!n.isRemoved()&&mc.level==n.getLevel()&&mc.player!=null
            &&n.getBlockPos().distToCenterSqr(mc.player.position())<=128*128;
    }
    private static Node station(){
        return Node.clientStations.stream().filter(WarpRangeOverlay::visible).min(java.util.Comparator.comparingDouble(
            n->n.getBlockPos().distToCenterSqr(Minecraft.getInstance().player.position()))).orElse(null);
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event){
        var n=station();var mc=Minecraft.getInstance();
        if(n==null||mc.screen!=null||mc.options.hideGui)return;
        var world=n.getLevel();var origin=n.getBlockPos();
        var g=event.getGuiGraphics();var f=mc.font;
        String base="折跃站 32 格",extra="水晶 "+n.crystals.size()+" / 4  ·  扩展 24 格";
        String hint=null;int color=0xfff5f7f8;
        if(mc.player.getMainHandItem().is(DEVICES[2].asItem())||mc.player.getOffhandItem().is(DEVICES[2].asItem())){
            hint="水晶安装带  24 至 32 格  ·  高差 ≤ 8";
            if(mc.hitResult instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK){
                var target=hit.getBlockPos();
                if(!world.getBlockState(target).canBeReplaced())target=target.relative(hit.getDirection());
                var offset=target.subtract(origin);
                int x=offset.getX(),z=offset.getZ(),y=offset.getY();
                boolean valid=WarpField.socket(x,y,z);
                hint=String.format(java.util.Locale.ROOT,"水平 %.1f 格  ·  高差 %d  ·  %s",Math.hypot(x,z),y,
                    valid?"距离合适":"需 24 至 32 格，高差 ≤ 8");
                color=valid?0xff85ffc7:0xffff929a;
            }
        }
        int width=Math.max(f.width(base)+f.width(extra)+35,hint==null?0:f.width(hint)+12);
        g.fill(6,6,width+6,hint==null?25:39,0xd3182730);
        g.fill(11,12,15,19,0xff000000|BASE);
        g.drawString(f,base,19,11,0xffdefdfa,false);
        int x=28+f.width(base);
        g.fill(x,12,x+4,19,0xff000000|ADDED);
        g.drawString(f,extra,x+8,11,0xffdacdff,false);
        if(hint!=null)g.drawString(f,hint,12,25,color,false);
    }
    private static void line(VertexConsumer v,PoseStack.Pose m,float x,float y,float z,
                             float dx,float dy,float dz,int rgb,int alpha){
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        float nx=dx>0?1:0,ny=dy>0?1:0,nz=dz>0?1:0;
        v.vertex(m.pose(),x,y,z).color(r,g,b,alpha).normal(m.normal(),nx,ny,nz).endVertex();
        v.vertex(m.pose(),x+dx,y+dy,z+dz).color(r,g,b,alpha).normal(m.normal(),nx,ny,nz).endVertex();
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        for(var n:Node.clientStations)if(visible(n))draw(e,n);
    }
    private static void draw(RenderLevelStageEvent e,Node n){
        var origin=n.getBlockPos();var world=n.getLevel();
        var c=cache.get(n);
        if(c==null||!c.crystals.equals(n.crystals)){
            var list=List.copyOf(n.crystals);
            cache.put(n,c=new Cache(list,WarpField.outline(origin,list)));
        }
        var edges=c.edges;
        var camera=e.getCamera().getPosition();var stack=e.getPoseStack();
        float low=Math.max(-WarpField.HEIGHT,world.getMinBuildHeight()-origin.getY())+.025f;
        float high=Math.min(WarpField.HEIGHT+1,world.getMaxBuildHeight()-origin.getY())-.025f;
        float slice=(float)(Math.floor(camera.y)-origin.getY())+.1f;
        stack.pushPose();
        try{
            stack.translate(origin.getX()-camera.x,origin.getY()-camera.y,origin.getZ()-camera.z);
            var m=stack.last();var v=BUFFER.getBuffer(RenderType.lines());
            for(var edge:edges){
                int x=edge.x(),z=edge.z(),dx=edge.dx(),dz=edge.dz();
                int rgb=edge.extension()?ADDED:BASE;
                line(v,m,x,low,z,dx,0,dz,rgb,142);
                line(v,m,x,high,z,dx,0,dz,rgb,142);
                for(int y=-48;y<=48;y+=16)if(y>low&&y<high)
                    line(v,m,x,y+.045f,z,dx,0,dz,rgb,y==0?215:82);
                // Two nearby contours remain legible even when the station is below the terrain.
                if(slice>low&&slice<high)line(v,m,x,slice,z,dx,0,dz,rgb,215);
                if(slice+3>low&&slice+3<high)line(v,m,x,slice+3,z,dx,0,dz,rgb,120);
                int start=dx>0?x:z;
                for(int j=Math.floorMod(-start,8);j<dx+dz;j+=8)
                    line(v,m,x+(dx>0?j:0),low,z+(dz>0?j:0),0,high-low,0,rgb,100);
            }
            BUFFER.endBatch();
        }finally{stack.popPose();}
    }
}
