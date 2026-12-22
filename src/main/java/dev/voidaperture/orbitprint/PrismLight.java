package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;
import dev.voidaperture.orbitprint.PrismEffects.Tile;
import dev.voidaperture.orbitprint.PrismEffects.V;

/** A single unlit atlas, with a normal alpha pass only for the opaque horizon. */
@OnlyIn(Dist.CLIENT)
final class PrismLight extends RenderType {
    private static final RenderType LIGHT=layer("glow",ADDITIVE_TRANSPARENCY);
    private static final RenderType DARK=layer("horizon",TRANSLUCENT_TRANSPARENCY);

    private PrismLight(){
        super("va_prism",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1024,false,false,()->{},()->{});
    }

    private static RenderType layer(String name,TransparencyStateShard blend){
        return create("va_prism_"+name,DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,262144,false,false,
            CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER)
                .setTextureState(new TextureStateShard(OrbitPrint.id("textures/effect/prism_aura.png"),true,false))
                .setTransparencyState(blend).setDepthTestState(LEQUAL_DEPTH_TEST)
                .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));
    }

    static void draw(PoseStack pose,MultiBufferSource buffers,int rank,double seconds,double distance){
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera().rotation();
        var right=new Vector3f(1,0,0).rotate(camera);
        var down=new Vector3f(0,-1,0).rotate(camera);
        var writer=new Writer(pose.last(),buffers,Math.min(1,(72-distance)/8));
        new PrismEffects(writer,new V(right.x,right.y,right.z),new V(down.x,down.y,down.z),
            seconds,distance,rank).render(rank);
    }

    private static final class Writer implements PrismEffects.Sink {
        private final PoseStack.Pose pose;
        private final MultiBufferSource buffers;
        private final double fade;
        private RenderType current;
        private VertexConsumer vertices;

        Writer(PoseStack.Pose pose,MultiBufferSource buffers,double fade){
            this.pose=pose;
            this.buffers=buffers;
            this.fade=fade;
        }

        @Override public void quad(Tile tile,V a,V b,V c,V d,int rgb,double power){
            boolean horizon=tile==Tile.HORIZON;
            RenderType layer=horizon?DARK:LIGHT;
            if(current!=layer){
                vertices=buffers.getBuffer(layer);
                current=layer;
            }
            // Additive blending reads RGB, not opacity. Keep the mask edges off neighbouring tiles.
            double f=horizon?1:power*fade;
            int red=channel(rgb>>16,f),green=channel(rgb>>8,f),blue=channel(rgb,f);
            int alpha=horizon?(int)(255*fade):channel(255,f);
            float left=(tile.ordinal()*128+.5f)/384, right=left+127f/384;
            vertex(a,left,.5f/128,red,green,blue,alpha);
            vertex(b,right,.5f/128,red,green,blue,alpha);
            vertex(c,right,127.5f/128,red,green,blue,alpha);
            vertex(d,left,127.5f/128,red,green,blue,alpha);
        }

        private static int channel(int c,double gain){return Math.min(255,(int)((c&255)*gain+.5));}

        private void vertex(V v,float u,float t,int r,int g,int b,int a){
            vertices.vertex(pose.pose(),(float)v.x(),(float)v.y(),(float)v.z()).color(r,g,b,a)
                .uv(u,t).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(),0,0,1).endVertex();
        }
    }
}
