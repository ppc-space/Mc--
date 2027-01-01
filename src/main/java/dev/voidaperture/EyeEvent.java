package dev.voidaperture;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.voidaperture.hollow.HollowGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static java.lang.Math.*;

/** The eye uses the server clock. No local countdown or authority over the event. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT)
public final class EyeEvent {
    private EyeEvent(){}
    private static final int CYAN=0x61eeff,GOLD=0xffce71,IRIS=0xaa87ff;
    private static final int[] DX={20,-20,0}, DZ={0,0,-20};
    private static final MultiBufferSource.BufferSource BUFFER=MultiBufferSource.immediate(new BufferBuilder(65536));
    private static final DustParticleOptions BLUE=new DustParticleOptions(new Vector3f(.41f,.91f,1f),.73f);
    private static final DustParticleOptions PURPLE=new DustParticleOptions(new Vector3f(.67f,.52f,1f),.69f);
    private static int last=-1,bits;
    private static BlockPos origin;

    private static boolean visible(Minecraft mc,EyeSync.State s){
        if(s==null||mc.player==null||mc.level==null||mc.level.dimension()!=HollowGate.KEY)return false;
        var cam=mc.gameRenderer.getMainCamera();
        if(!cam.isInitialized()||cam.getFluidInCamera()!=FogType.NONE||mc.player.hasEffect(MobEffects.DARKNESS)
                ||mc.player.hasEffect(MobEffects.BLINDNESS))return false;
        if(s.phase()==4)return cam.getPosition().y<42;
        return s.center()!=null&&s.center().distToCenterSqr(cam.getPosition())<10000
                &&mc.level.hasChunkAt(s.center());
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.isPaused())return;
        var s=EyeSync.current();
        if(!visible(mc,s)){last=-1;bits=0;origin=null;return;}
        ClientLevel w=mc.level;
        var eye=mc.gameRenderer.getMainCamera().getPosition();
        int phase=s.phase();
        boolean sea=phase==4;
        Vec3 center=sea?eye:s.center().getCenter();
        long tick=w.getGameTime();
        boolean change=phase!=last||(!sea&&!s.center().equals(origin));
        if(change||(!sea&&(s.mask()&~bits)!=0)){
            var sound=phase==2?SoundEvents.BEACON_ACTIVATE:phase==3?SoundEvents.BEACON_DEACTIVATE:
                      sea?SoundEvents.CONDUIT_AMBIENT:SoundEvents.AMETHYST_BLOCK_CHIME;
            Vec3 source=eye.lerp(center,.11);
            w.playLocalSound(source.x,source.y,source.z,sound,SoundSource.AMBIENT,
                    phase==2?.58f:.36f,sea?.65f:phase==1?.83f+.12f*Integer.bitCount(s.mask()):.78f,false);
        }else if((sea||phase==2)&&tick%140==0){
            w.playLocalSound(eye.x,eye.y,eye.z,SoundEvents.BEACON_AMBIENT,SoundSource.AMBIENT,.23f,sea?.58f:.81f,false);
        }
        last=phase;origin=s.center();bits=s.mask();
        var setting=mc.options.particles().get();
        if(setting==ParticleStatus.MINIMAL||tick%(setting==ParticleStatus.DECREASED?8:2)!=0)return;
        int budget=setting==ParticleStatus.DECREASED?1:phase==2?5:sea?3:2;
        for(int i=0;i<budget;i++){
            double t=tick*.077+i*2.4;
            double r=sea?4+6*(.5+.5*cos(t*1.71)):phase==2?2.4:phase==3?1.2:3.7;
            double x=center.x+cos(t)*r,z=center.z+sin(t)*r;
            double y=center.y+(sea?sin(t*1.83)*3:1.1+(phase==2?7:1.8)*(.5+.5*sin(t*.66)));
            var pos=BlockPos.containing(x,y,z);
            if(!w.hasChunkAt(pos)||w.isOutsideBuildHeight(pos)||!w.isEmptyBlock(pos))continue;
            w.addParticle(phase==2&&i==0?ParticleTypes.END_ROD:i%2==0?BLUE:PURPLE,x,y,z,
                    sea?.052:-sin(t)*.019,phase==3?-.014:.03,sea?-.025:cos(t)*.019);
        }
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)return;
        var mc=Minecraft.getInstance();
        var s=EyeSync.current();
        if(!visible(mc,s))return;
        var eye=event.getCamera().getPosition();
        boolean sea=s.phase()==4;
        var quality=mc.options.particles().get();
        if(sea&&quality==ParticleStatus.MINIMAL)return;
        Vec3 center=sea?eye:s.center().getCenter();
        if(!sea&&!event.getFrustum().isVisible(new AABB(center,center).inflate(22)))return;
        int stride=quality==ParticleStatus.ALL?1:quality==ParticleStatus.DECREASED?2:4;
        var ps=event.getPoseStack();
        ps.pushPose();
        try{
            ps.translate(center.x-eye.x,center.y-eye.y,center.z-eye.z);
            var m=ps.last().pose();
            var b=BUFFER.getBuffer(RenderType.lightning());
            double time=(mc.level.getGameTime()+event.getPartialTick())*.05;
            if(sea)tide(b,m,eye,time,stride);
            else iris(b,m,s,time,stride);
        }finally{
            ps.popPose();BUFFER.endBatch();
        }
    }

    private static void v(VertexConsumer b,Matrix4f m,double x,double y,double z,int rgb,int a){
        b.vertex(m,(float)x,(float)y,(float)z).color(rgb>>16,rgb>>8&255,rgb&255,a).endVertex();
    }

    // A segmented iris contracts during calibration, then unfolds into paired rotating crowns.
    private static void iris(VertexConsumer b,Matrix4f m,EyeSync.State s,double t,int stride){
        int phase=s.phase(),mask=s.mask();
        boolean resonance=phase==2;
        double h=resonance?5.3:phase==3?1.15:2.4;
        double radius=resonance?4.8:phase==3?1.25:3.8-.45*Integer.bitCount(mask&7);
        int tint=phase==0?IRIS:phase==3?GOLD:CYAN;
        for(int ring=0;ring<(stride==4?1:2);ring++){
            double base=t*(resonance?.65:.18)*(ring==0?1:-1);
            double r=radius+ring*.54;
            for(int i=0;i<96;i+=stride){
                if(i%16>=12)continue;
                double a=base+i*PI/48,d=a+stride*PI/48;
                double u=h+.33*sin(3*a+t)+ring*.4,w=h+.33*sin(3*d+t)+ring*.4;
                double k=i%16==0?.48:.105;
                int c=i%16==0?GOLD:ring==0?tint:IRIS;
                v(b,m,r*cos(a),u,r*sin(a),c,190);
                v(b,m,r*cos(d),w,r*sin(d),c,190);
                v(b,m,(r+k)*cos(d),w+.13,(r+k)*sin(d),c,54);
                v(b,m,(r+k)*cos(a),u+.13,(r+k)*sin(a),c,54);
            }
        }
        for(int i=0;i<3;i++){
            boolean locked=(mask&(1<<i))!=0||resonance||phase==3;
            double x=DX[i],z=DZ[i];
            if(!Minecraft.getInstance().level.hasChunkAt(s.center().offset(DX[i],0,DZ[i])))continue;
            pillar(b,m,x,z,.58,locked?2.3:1.25,.083,locked?CYAN:GOLD,150);
            if(!locked||phase==3)continue;
            double px=i==2?.064:0,pz=i==2?0:.064;
            for(int q=0;q<2;q++){
                double ox=q==0?px:0,oy=q==0?0:.064,oz=q==0?pz:0;
                v(b,m,x-ox,1.35-oy,z-oz,CYAN,162);
                v(b,m,x+ox,1.35+oy,z+oz,CYAN,162);
                v(b,m,ox,h+oy,oz,IRIS,190);
                v(b,m,-ox,h-oy,-oz,IRIS,190);
            }
        }
        if(resonance){
            pillar(b,m,0,0,.58,19,.12,0xecffff,184);
            pillar(b,m,0,0,.58,19,.46+.09*sin(2*t),IRIS,36);
        }
    }
    private static void pillar(VertexConsumer b,Matrix4f m,double x,double z,double y,double hi,double r,int color,int alpha){
        for(int i=0;i<2;i++){
            double dx=i==0?r:0,dz=i==1?r:0;
            v(b,m,x-dx,y,z-dz,color,alpha);
            v(b,m,x+dx,y,z+dz,color,alpha);
            v(b,m,x+dx,hi,z+dz,color,alpha/3);
            v(b,m,x-dx,hi,z-dz,color,alpha/3);
        }
    }
    // Broad moving wavefronts anchored to world coordinates, not to the player.
    private static void tide(VertexConsumer b,Matrix4f m,Vec3 eye,double t,int stride){
        double offset=(eye.z+t*1.85+eye.x*.31)/14;
        int first=(int)floor(offset);
        for(int row=first-2;row<=first+2;row++){
            for(int i=-32;i<32;i+=stride){
                double x=floor(eye.x)+i,u=x+stride;
                double z=14*row-1.85*t-x*.31+2*sin(x*.15+t*.29);
                double w=14*row-1.85*t-u*.31+2*sin(u*.15+t*.29);
                double y=23+7*sin(row*2.4+t*.17)+3*cos(.14*x+t*.28);
                double v=23+7*sin(row*2.4+t*.17)+3*cos(.14*u+t*.28);
                int a=(int)(62*max(0,1-hypot(x-eye.x,z-eye.z)/30)*min(1,(42-eye.y)/6));
                if(a<2)continue;
                v(b,m,x-eye.x,y-eye.y,z-eye.z,CYAN,a);
                v(b,m,u-eye.x,v-eye.y,w-eye.z,CYAN,a);
                v(b,m,u-eye.x,v-eye.y+1.55,w-eye.z,IRIS,0);
                v(b,m,x-eye.x,y-eye.y+1.55,z-eye.z,IRIS,0);
            }
        }
    }
}
