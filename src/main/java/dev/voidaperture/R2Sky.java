package dev.voidaperture;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.voidaperture.hollow.HollowGate;
import dev.voidaperture.hollow.HollowHorizon;
import net.minecraft.client.*;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT)
public final class R2Sky {
    @Mod.EventBusSubscriber(modid=VoidAperture.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registry {
        @SubscribeEvent public static void register(RegisterDimensionSpecialEffectsEvent e){
            e.register(HollowGate.KEY.location(),new DimensionSpecialEffects(Float.NaN,false,
                    DimensionSpecialEffects.SkyType.NONE,true,false){
                @Override public Vec3 getBrightnessDependentFogColor(Vec3 color,float sun){return color;}
                @Override public boolean isFoggyAt(int x,int z){return false;}
                @Override public float[] getSunriseColor(float t,float delta){return null;}
            });
        }
    }
    private static float exposure;
    private static boolean visible(Camera camera){
        var w=Minecraft.getInstance().level;
        return w!=null&&w.dimension()==HollowGate.KEY&&camera.isInitialized()
            &&camera.getFluidInCamera()==FogType.NONE
            &&!(camera.getEntity() instanceof LivingEntity l&&
               (l.hasEffect(MobEffects.BLINDNESS)||l.hasEffect(MobEffects.DARKNESS)));
    }
    private static int blend(int a,int b,double f){
        f=Math.min(1,Math.max(0,f));
        return (int)((a>>16)*(1-f)+(b>>16)*f)<<16 |
            (int)((a>>8&255)*(1-f)+(b>>8&255)*f)<<8 |
            (int)((a&255)*(1-f)+(b&255)*f);
    }
    private static int mist(Camera camera){
        double y=camera.getPosition().y;
        double tide=.5+.5*Math.sin(Minecraft.getInstance().level.getGameTime()*.0016+y*.013);
        int horizon=blend(0xa1cce3,0xd9e5f6,tide);
        horizon=blend(horizon,0x4b436d,(65-y)/48);
        horizon=blend(horizon,0x898fc5,(y-94)/65);
        return blend(horizon,0xab78bf,.52*exposure);
    }
    private static float range(){
        return Math.min(224f,Minecraft.getInstance().options.getEffectiveRenderDistance()*16f)*(1-.14f*exposure);
    }
    @SubscribeEvent public static void colors(ViewportEvent.ComputeFogColor e){
        if(!visible(e.getCamera()))return;
        int rgb=mist(e.getCamera());
        e.setRed((rgb>>16)/255f);e.setGreen((rgb>>8&255)/255f);e.setBlue((rgb&255)/255f);
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e){
        if(!visible(e.getCamera()))return;
        float far=Math.min(range(),e.getFarPlaneDistance());
        e.setNearPlaneDistance(Math.min(far*(.45f-.12f*exposure),e.getNearPlaneDistance()));
        e.setFarPlaneDistance(far);e.setCanceled(true);
    }
    // AFTER_SKY also covers existing saves that still reference the End effects.
    @SubscribeEvent public static void sky(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY||!visible(e.getCamera()))return;
        var mc=Minecraft.getInstance();
        var ps=e.getPoseStack();
        var old=RenderSystem.getShader();
        var b=Tesselator.getInstance().getBuilder();
        boolean lite=mc.options.graphicsMode().get()==GraphicsStatus.FAST;
        int haze=mist(e.getCamera());
        var eye=e.getCamera().getPosition();
        double ticks=(double)mc.level.getGameTime()+e.getPartialTick();
        ps.pushPose();
        try{
            RenderSystem.depthMask(false);RenderSystem.disableCull();
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            HollowFirmament.draw(b,ps,ticks,haze,lite);
            HollowFirmament.cracks(b,ps,ticks,exposure,lite);
            HollowVista.draw(b,ps,eye,ticks,haze,lite);
            OrbitalHaze.draw(b,ps,eye,range(),lite);
            BufferUploader.drawWithShader(b.end());
        }finally{
            ps.popPose();RenderSystem.depthMask(true);RenderSystem.enableCull();
            RenderSystem.disableBlend();RenderSystem.setShader(()->old);
        }
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){
        EyeSync.reset();ErosionSync.reset();HollowHorizon.reset();exposure=0;
    }
    @SubscribeEvent public static void dust(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.level.dimension()!=HollowGate.KEY){
            exposure=0;EyeSync.reset();ErosionSync.reset();HollowHorizon.reset();return;
        }
        if(mc.isPaused()||mc.player==null)return;
        exposure+=(HollowHorizon.stage()*.25f-exposure)*.06f;
        var mode=mc.options.particles().get();
        var cam=mc.gameRenderer.getMainCamera();
        if(mode!=ParticleStatus.MINIMAL&&visible(cam))
            HollowMotes.tick(mc,cam,mode==ParticleStatus.DECREASED);
        if(mode!=ParticleStatus.MINIMAL&&visible(cam))FieldBoundary.tick(mc,mode==ParticleStatus.DECREASED);
    }
}
