package dev.voidaperture;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;

import java.util.Random;

/** Camera-local geometry. The caller owns the position/color quad batch. */
final class HollowFirmament {
    private HollowFirmament(){}
    private static final int N=144;
    private static final double TAU=2*Math.PI;
    private static final float[] X=new float[N+1], Z=new float[N+1];
    private static final int ICE=0xb1f7ff, WHITE=0xf3ffff, VIOLET=0xb79cff;
    private record Star(float x,float y,float z,float ux,float uz,float vx,float vy,float vz,int color,int alpha){}
    private static final Star[] STARS=new Star[410];
    static {
        for(int i=0;i<=N;i++){
            double angle=i*TAU/N;
            X[i]=(float)Math.cos(angle); Z[i]=(float)Math.sin(angle);
        }
        // The same prefix is drawn in both graphics modes. No frame-dependent RNG.
        Random rng=new Random(0x627239eaL);
        for(int i=0;i<STARS.length;i++){
            double a=rng.nextDouble()*TAU;
            float x=(float)Math.cos(a), z=(float)Math.sin(a);
            float h=.105f+.89f*rng.nextFloat();
            if(i%5==0)h=-h;
            float r=(float)Math.sqrt(1-h*h);
            float s=.011f+.039f*(float)Math.pow(rng.nextDouble(),4);
            STARS[i]=new Star(23*r*x,23*h,23*r*z,-z*s,x*s,-h*x*s,r*s,-h*z*s,
                    i%4==0?VIOLET:i%3==0?ICE:WHITE,(int)(Math.min(1,Math.abs(h)*3)*(85+rng.nextInt(151))));
        }
    }
    private static void v(BufferBuilder b,Matrix4f m,float x,float y,float z,int rgb,int a){
        b.vertex(m,x,y,z).color((rgb>>>16)&255,(rgb>>>8)&255,rgb&255,a).endVertex();
    }
    private static void band(BufferBuilder b,Matrix4f m,int i,int j,float r,float y,int col,int a,
                             float r2,float y2,int col2,int a2){
        v(b,m,X[i]*r,y,Z[i]*r,col,a);v(b,m,X[j]*r,y,Z[j]*r,col,a);
        v(b,m,X[j]*r2,y2,Z[j]*r2,col2,a2);v(b,m,X[i]*r2,y2,Z[i]*r2,col2,a2);
    }

    static void draw(BufferBuilder b,PoseStack ps,double ticks,int haze,boolean lite){
        Matrix4f m=ps.last().pose();
        int step=lite?8:4;
        for(int i=0;i<N;i+=step){
            int j=i+step;
            band(b,m,i,j,25,0,haze,255,24,5,0x738ab1,255);
            band(b,m,i,j,24,5,0x738ab1,255,21,13,0x33395d,255);
            band(b,m,i,j,21,13,0x33395d,255,12,21,0x171834,255);
            band(b,m,i,j,12,21,0x171834,255,0,25,0x090d21,255);
            band(b,m,i,j,25,0,haze,255,24,-6,0x66658f,255);
            band(b,m,i,j,24,-6,0x66658f,255,18,-17,0x28223f,255);
            band(b,m,i,j,18,-17,0x28223f,255,0,-25,0x0b0b1a,255);
        }
        double pulse=(ticks%160)*TAU/160;
        int stars=lite?138:STARS.length;
        for(int i=0;i<stars;i++){
            Star s=STARS[i];
            int a=i%7==0?(int)(s.alpha*(.80+.19*Math.sin(pulse+i))):s.alpha;
            v(b,m,s.x+s.ux,s.y,s.z+s.uz,s.color,a);
            v(b,m,s.x+s.vx,s.y+s.vy,s.z+s.vz,s.color,a);
            v(b,m,s.x-s.ux,s.y,s.z-s.uz,s.color,a);
            v(b,m,s.x-s.vx,s.y-s.vy,s.z-s.vz,s.color,a);
        }
        ps.pushPose();
        try{
            ps.mulPose(Axis.XP.rotationDegrees(14));
            ps.mulPose(Axis.ZP.rotationDegrees(21));
            ps.mulPose(Axis.YP.rotation((float)((ticks%48000)*TAU/48000)));
            Matrix4f plane=ps.last().pose();
            int hop=lite?2:1;
            for(int i=0;i<N;i+=hop){
                int j=i+hop;
                // The northern gap frames the optic; the other ends shear vertically.
                if(i>=102&&i<114||i>=26&&i<33||i>=67&&i<72||i>=132&&i<135||i%18==8)continue;
                float y=7.5f+(i/9%3-1)*.24f;
                int light=(int)(174+65*Math.cos(i*.261799-pulse));
                band(b,plane,i,j,16,y,0x658ab3,217,19.1f,y,0x7165ad,119);
                band(b,plane,i,j,16,y,WHITE,230,16,y-.21f,ICE,light);
                band(b,plane,i,j,19.1f,y,VIOLET,195,19.1f,y-.18f,0x8677d3,142);
                if(i%18<12)band(b,plane,i,j,20.1f,y+.5f,ICE,light,20.32f,y+.5f,ICE,42);
                if(lite)continue;
                band(b,plane,i,j,15.2f,y-.06f,ICE,0,16,y,ICE,80);
                if(i%9==0||i%9==7)
                    band(b,plane,i,j,15.7f,y-.18f,0x36466a,220,19.3f,y-.18f,0x60799a,208);
                if(i%6<4)band(b,plane,i,j,14.4f,y-.46f,VIOLET,140,14.52f,y-.46f,WHITE,170);
            }
            // A short sweep across the northern sector every 97 seconds.
            double phase=(ticks%1940)/1940;
            if(!lite&&phase<.068){
                double u=phase/.068;
                float h=(float)(7+2.4*(u-.5));
                int a=(int)(165*Math.pow(Math.sin(u*Math.PI),2));
                for(int i=84;i<132;i++){
                    int k=a*(24-Math.abs(i-108))/24;
                    band(b,plane,i,i+1,16,h-.55f,ICE,0,16,h,ICE,k/2);
                    band(b,plane,i,i+1,16,h,WHITE,k,16,h+.051f,ICE,k);
                    band(b,plane,i,i+1,16,h+.051f,ICE,k/2,16,h+.58f,VIOLET,0);
                }
            }
            ps.translate(0,7.5,-16);
            ps.mulPose(Axis.XP.rotationDegrees(25));
            optic(b,ps.last().pose(),pulse,lite);
        }finally{ps.popPose();}
    }

    private static void optic(BufferBuilder b,Matrix4f m,double phase,boolean lite){
        int step=lite?12:6;
        for(int i=0;i<N;i+=step){
            int j=i+step;
            v(b,m,0,0,0,WHITE,142);
            v(b,m,3.2f*X[i],3.2f*Z[i],0,ICE,0);
            v(b,m,3.2f*X[j],3.2f*Z[j],0,VIOLET,0);
            v(b,m,0,0,0,WHITE,142);
            if(i%36>=24)continue;
            v(b,m,2.16f*X[i],2.16f*Z[i],0,ICE,192);
            v(b,m,2.16f*X[j],2.16f*Z[j],0,WHITE,231);
            v(b,m,2.23f*X[j],2.23f*Z[j],0,VIOLET,169);
            v(b,m,2.23f*X[i],2.23f*Z[i],0,VIOLET,65);
        }
        float span=.74f+.04f*(float)Math.cos(phase);
        for(int s=-1;s<=1;s+=2)for(int t=-1;t<=1;t+=2){
            int shade=s==t?0x59c8e5:0x736bcb;
            v(b,m,0,1.83f*s,0,WHITE,253);
            v(b,m,span*t,0,0,shade,249);
            v(b,m,0,0,span,s==t?ICE:WHITE,252);
            v(b,m,0,1.83f*s,0,WHITE,253);
        }
    }
    private static final float[][] FRACTURES={
        {-9,14,-6,12,-5.3f,9,-2.8f,8.3f,-3.4f,7,0,5.2f,2,5.5f,5,2.3f},
        {-5.3f,9,-7.8f,8.2f,-7.5f,7,-11,5.2f},
        {-3.4f,7,-2,4.6f,-2.5f,3,-1.2f,1.5f},
        {0,5.2f,1.1f,8.3f,4,9,4.5f,11.1f,7,13},
        {4,9,6,8.4f,8,9.3f,10,7.6f}
    };
    // Grow cracks at the unstable stage. Fading them uses the same eased value as fog.
    static void cracks(BufferBuilder b,PoseStack ps,double ticks,float exposure,boolean lite){
        if(exposure<=.28f)return;
        for(int n=0;n<3;n++){
            float strength=Math.min(1,(exposure-.28f-.23f*n)*4.6f);
            if(strength<=0)break;
            ps.pushPose();
            try{
                ps.mulPose(Axis.YP.rotationDegrees(12+122*n));
                ps.mulPose(Axis.ZP.rotationDegrees(n==1?-46:13));
                Matrix4f m=ps.last().pose();
                for(int f=0;f<(lite?3:5);f++){
                    float[] path=FRACTURES[f];
                    int a=(int)(strength*(164+20*Math.sin(ticks*.038+n+f)));
                    float w=(f==0?.036f:.018f)*strength;
                    for(int i=2;i<path.length;i+=2){
                        float x=path[i-2],y=path[i-1],u=path[i],v=path[i+1];
                        float k=w/(float)Math.hypot(u-x,v-y),dx=(v-y)*k,dy=(x-u)*k;
                        for(int pass=lite?1:0;pass<2;pass++){
                            float scale=pass==0?6:1;
                            int alpha=pass==0?a/5:a,color=pass==0?VIOLET:WHITE;
                            v(b,m,x-dx*scale,y-dy*scale,-15,color,alpha);
                            v(b,m,x+dx*scale,y+dy*scale,-15,color,alpha);
                            v(b,m,u+dx*scale,v+dy*scale,-15,ICE,alpha);
                            v(b,m,u-dx*scale,v-dy*scale,-15,ICE,alpha);
                        }
                    }
                }
            }finally{ps.popPose();}
        }
    }
}

