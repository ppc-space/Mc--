package dev.voidaperture.orbitprint;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import static java.lang.Math.*;

/** Decorative geometry in floor-local block units. One opaque and one additive batch per formed array. */
final class TripodDrift {
    private static final BufferBuilder batch=new BufferBuilder(131072);
    private static final int ICE=0x91faff, LILAC=0xc19aff, GOLD=0xffd486;
    private static final double TAU=2*PI;

    static void draw(Matrix4f origin,double t,float spin,int mode,ParticleStatus particles,float lift){
        // BufferUploader applies the model-view transform after the event pose.
        var floor=new Matrix4f(origin).translate(0,-.5f,0);
        var m=new Matrix4f();
        float distance=origin.getTranslation(new org.joml.Vector3f()).length();
        boolean fine=particles==ParticleStatus.ALL && distance<56;
        boolean motes=particles!=ParticleStatus.MINIMAL && distance<85;
        boolean lit=mode!=0 && particles!=ParticleStatus.MINIMAL;
        if(lit)lights.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        VertexBuffer.unbind();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        batch.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for(int i=0;i<24;i++){
            // Alternating clusters leave sight lines through the open middle.
            double seed=i*2.399963, a=i*TAU/24+.062*sin(seed)+(i%2==0?.034:-.023)*t;
            float r=(float)(14.35+1.15*cos(seed)+.24*sin(.53*t+seed));
            float y=(float)((i%2==0?6.8:12.6)+2.16*sin(3*seed)+.55*sin(.84*t+seed));
            float size=(float)(.68+.22*cos(4*seed)+(i%3==0?.43:0));
            int color=mode==0?0x756895:i%3==0?ICE:LILAC;
            m.set(floor).rotateY((float)(a%TAU)).translate(0,y,r)
                .rotateZ((float)(.53*sin(seed+t*.46))).rotateY((float)((seed+t*.31)%TAU)).scale(size);
            if(lit)spot(m,.95f*size,color,.19f);
            shard(m,color);
            if(i%3==0){
                m.translate(.59f,(float)(.36+.16*sin(t+seed)),.26f).rotateZ(-.78f).scale(.42f);
                shard(m,color);
            }
        }
        for(int i=0;i<72;i++){
            if(i%3==0)continue; // Paired index marks flank each existing gold clamp.
            m.set(floor).rotateY(spin+(float)(i*TAU/72)).translate(0,16.53f,11.738f);
            indexLens(m,mode==2 && i%6==1);
        }
        if(motes){
            for(int i=0;i<(fine?144:54);i++){
                var point=TripodLightPlan.particle(i,t,spin);
                double tick=point.phase();
                int color=mode==0?0x988db7:switch(i%5){case 0->GOLD;case 1,2->ICE;default->LILAC;};
                m.set(floor).translate((float)point.x(),(float)point.y(),(float)point.z());
                float s=(float)((.065+.042*sin(tick*2.4))*(mode==0?.64:1));
                mark(m,s*.65f,s*1.72f,color);
                if(lit){
                    spot(m,s*7.2f,color,.31f);
                    spot(m,s*3.1f,color,.58f);
                }
                m.rotateY((float)(PI/2));
                mark(m,s*.65f,s*1.72f,color);
                if(i%7==0){
                    mark(m,s*1.55f,s*.32f,color);
                    mark(m.rotateY((float)(PI/2)),s*1.55f,s*.32f,color);
                }
            }
        }
        BufferUploader.drawWithShader(batch.end());
        if(lit){
            beamLight(floor,m,t,lift,mode);
            flushLights();
        }
    }

    // Separate additive pass. Centers are already in camera space, so the lights
    // face the viewer even when the upper assembly and the shards turn.
    private static final BufferBuilder lights=new BufferBuilder(524288);
    private static final int SIDES=12;
    private static final float[] dx=new float[SIDES+1],dy=new float[SIDES+1];
    static {
        for(int i=0;i<=SIDES;i++){
            dx[i]=(float)cos(i*TAU/SIDES);
            dy[i]=(float)sin(i*TAU/SIDES);
        }
    }
    private static void spot(Matrix4f m,float radius,int color,float strength){
        if(strength<=0)return;
        float x=m.m30(),y=m.m31(),z=m.m32();
        int r=color>>16,g=color>>8&255,b=color&255,a=min(255,round(255*strength));
        for(int i=0;i<SIDES;i++){
            lights.vertex(x,y,z).color(r,g,b,a).endVertex();
            lights.vertex(x+radius*dx[i],y+radius*dy[i],z).color(r,g,b,0).endVertex();
            lights.vertex(x+radius*dx[i+1],y+radius*dy[i+1],z).color(r,g,b,0).endVertex();
        }
    }
    private static void beamLight(Matrix4f floor,Matrix4f m,double t,float lift,int mode){
        float start=5.88f+lift,length=15.48f-start;
        float pulse=(float)(.93+.07*cos(t*TAU))*(mode==2?1:.78f);
        // Foreshortening stacks the discs in a top view. Reduce their combined intensity.
        float side=(float)hypot(floor.m10(),floor.m11());
        for(int i=0;i<=24;i++){
            float u=i/24f;
            m.set(floor).translate(0,start+length*u,0);
            float power=pulse*(.18f+.82f*side)*(float)(1+.14*sin(12*u-4*t));
            spot(m,2.05f,0x7334ff,.052f*power);
            spot(m,.84f,0xbb68ff,.19f*power);
        }
        spot(m.set(floor).translate(0,start,0),2.65f,0xb658ff,.55f*pulse);
        spot(m.set(floor).translate(0,15.39f,0),2.8f,0x5aaaff,.58f*pulse);
        spot(m.set(floor).translate(0,4.42f+lift,0),3.15f,0x704bff,.36f*pulse);
        // Spill onto the dial and the underside of the hub, just clear of their surfaces.
        pool(m.set(floor).translate(0,1.424f,0),8.4f,0x663bff,.55f*pulse);
        pool(m.set(floor).translate(0,15.442f,0),1.17f,0x69dfff,.91f*pulse);
        if(mode==2)for(int i=0;i<2;i++){
            double u=(t*.5+i*.5)%1,a=4*PI*u+i*PI-t*TAU/4;
            float r=(float)(1.16*sin(PI*.5*min(1,min(u,1-u)*8)));
            float fade=(float)min(1,min(u,1-u)*12);
            m.set(floor).translate((float)cos(a)*r,start+length*(float)u,(float)sin(a)*r);
            spot(m,1.36f,0x16caff,.48f*fade);
            spot(m,.46f,0x86ffff,.85f*fade);
        }
    }
    private static void pool(Matrix4f m,float radius,int color,float strength){
        int r=color>>16,g=color>>8&255,b=color&255;
        for(int i=0;i<SIDES;i++){
            lights.vertex(m,0,0,0).color(r,g,b,round(strength*255)).endVertex();
            lights.vertex(m,radius*dx[i],0,radius*dy[i]).color(r,g,b,0).endVertex();
            lights.vertex(m,radius*dx[i+1],0,radius*dy[i+1]).color(r,g,b,0).endVertex();
        }
    }
    private static void flushLights(){
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        try{
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            BufferUploader.drawWithShader(lights.end());
        }finally{
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
    }

    // The four cuts meet at a projecting tip. The back sits inside the brass mount.
    private static void indexLens(Matrix4f m,boolean active){
        float w=.068f,h=.097f,d=.077f;
        int color=active?ICE:GOLD;
        int shadow=active?0x2489b6:0x996125;
        int mid=active?0x32cfea:0xdc9941;
        int highlight=active?0xebffff:0xffedaf;
        vertex(m,-w,0,0,color);vertex(m,0,h,0,color);vertex(m,0,0,d,color);vertex(m,0,0,d,color);
        vertex(m,0,h,0,highlight);vertex(m,w,0,0,highlight);vertex(m,0,0,d,highlight);vertex(m,0,0,d,highlight);
        vertex(m,w,0,0,mid);vertex(m,0,-h,0,mid);vertex(m,0,0,d,mid);vertex(m,0,0,d,mid);
        vertex(m,0,-h,0,shadow);vertex(m,-w,0,0,shadow);vertex(m,0,0,d,shadow);vertex(m,0,0,d,shadow);
    }

    private static void mark(Matrix4f m,float w,float h,int c){
        vertex(m,-w,0,0,c);vertex(m,0,h,0,c);vertex(m,w,0,0,c);vertex(m,0,-h,0,c);
    }

    private static void shard(Matrix4f m,int light){
        for(int face=0;face<4;face++){
            int shell=switch(face){case 0->0x535975;case 1->0x28243f;case 2->0x393553;default->0x191629;};
            band(m,-.63f,0,-.09f,.21f,shell);
            band(m,-.09f,.21f,-.04f,.22f,face%2==0?0xd4a04c:0x946028);
            band(m,-.04f,.20f,.09f,.18f,face==1?0x7355b9:light);
            band(m,.09f,.18f,.49f,0,face%2==0?0x9274ca:0x493d80);
            m.rotateY((float)(PI/2));
        }
    }
    private static void band(Matrix4f m,float y,float r,float top,float w,int c){
        vertex(m,-r,y,r,c);vertex(m,r,y,r,c);vertex(m,w,top,w,c);vertex(m,-w,top,w,c);
    }
    private static void vertex(Matrix4f m,float x,float y,float z,int c){
        batch.vertex(m,x,y,z).color(c>>16,c>>8&255,c&255,255).endVertex();
    }
}
