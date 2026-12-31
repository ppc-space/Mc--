package dev.voidaperture;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Two distant, purely visual belts. No world or chunk lookups on the render thread. */
final class HollowVista {
    private HollowVista() {}

    static void draw(BufferBuilder b, PoseStack ps, Vec3 camera, double ticks, int haze, boolean lite) {
        Plane p = new Plane(b, ps.last().pose());
        belt(p, camera, ticks, haze, 1037, true, lite);
        belt(p, camera, ticks, haze, 419, false, lite);
    }

    private static long mix(long s) {
        s = (s ^ (s >>> 30)) * 0xbf58476d1ce4e5b9L;
        s = (s ^ (s >>> 27)) * 0x94d049bb133111ebL;
        return s ^ (s >>> 31);
    }

    private static double smooth(double x) {
        x = Math.min(1, Math.max(0, x));
        return x*x*(3-2*x);
    }

    private static int tint(int rgb, int fog, int k) {
        int a = 256-k;
        return ((((rgb & 0xff00ff)*a + (fog & 0xff00ff)*k) >>> 8) & 0xff00ff)
             | ((((rgb & 0x00ff00)*a + (fog & 0x00ff00)*k) >>> 8) & 0x00ff00);
    }

    private static void belt(Plane p, Vec3 eye, double ticks, int haze, int pitch, boolean far, boolean lite) {
        int cx = (int)Math.floor(eye.x / pitch), cz = (int)Math.floor(eye.z / pitch);
        int cliff = tint(0x272342, haze, far ? 151 : 81);
        int edge = tint(0x585681, haze, far ? 167 : 105);
        int bottom = tint(0x433965, haze, far ? 203 : 161);
        int glint = tint(0xe0fcff, haze, far ? 100 : 40);
        for (int i=cx-3; i<=cx+3; i++) for (int j=cz-3; j<=cz+3; j++) {
            long s = mix(i*341873128712L + j*132897987541L + pitch);
            if (lite && (s&1)!=0) continue;
            double x = (i+.13+((s>>>1)&255)*.0029)*pitch-eye.x;
            double z = (j+.13+((s>>>9)&255)*.0029)*pitch-eye.z;
            double d2 = (x*x+z*z)/(pitch*(double)pitch);
            if (d2<=1 || d2>=8.41) continue;
            double r = Math.sqrt(d2), distance = r*pitch;
            double y = 80-eye.y + pitch*((s>>>17 & 255)-128)*.0026;
            double fade = smooth((r-1)/.48)*smooth((2.9-r)/.66)
                        * smooth((.85-Math.abs(y)/distance)/.38);
            if (fade<.015) continue;
            double width = pitch * (.072 + ((s>>>25)&255)*.00062);
            double drift = Math.sin(ticks*.0012 + (s>>>33 & 127)) * width*.019;
            p.set(x, y+drift, z, distance, width, fade*(far ? .49 : .67), (s&8)==0);
            // Hard stepped shoulders above tapered, fractured keels.
            int count = lite ? 5 : 9;
            float left = -1, crest = 0, base = -.08f;
            long shape = mix(s);
            for (int n=1; n<=count; n++) {
                float right = 2f*n/count-1;
                float height = 1-Math.abs(right);
                float top = height * (.055f + (shape&3)*.038f);
                float keel = -.06f-height*(.23f+((shape>>>2)&15)*.021f);
                p.face(left,crest,right,top,right,keel,left,base, (shape&4)==0?cliff:edge,bottom);
                if (!lite && (shape&2)==0)
                    p.face(left,crest,right,top,right,top-.016f,left,crest-.016f,glint,edge);
                left=right; crest=top; base=keel; shape>>>=6;
            }
            int kind = (int)(s>>>42)&3;
            if (kind==0 || kind==2) {
                // Unpowered gantry, truncated transfer arm and a separate hanging cable.
                p.rect(-.37f,.03f,-.30f,.49f,cliff);
                p.rect(-.27f,.05f,-.23f,.56f,cliff);
                p.rect(-.48f,.37f,.33f,.42f,cliff);
                p.rect(.43f,.33f,.62f,.38f,edge);
                p.rect(.48f,.025f,.54f,.35f,edge);
                if (!lite) {
                    p.rect(.23f,.21f,.245f,.39f,cliff);
                    p.rect(-.28f,.52f,-.22f,.55f,glint);
                    p.face(-.32f,.2f,-.31f,.16f,.08f,.38f,.03f,.38f,cliff,edge);
                }
            }
            if (kind!=0) {
                int shards = lite ? 1 : kind==3 ? 5 : 3;
                for (int n=0;n<shards;n++) {
                    float a = -.47f+.21f*n;
                    float tip = -.37f-((s>>>(44+n*4))&15)*.032f;
                    p.face(a,-.19f,a+.065f,-.16f,a+.04f,tip,a+.04f,tip,edge,0x9c91df);
                    p.face(a+.065f,-.16f,a+.13f,-.19f,a+.04f,tip,a+.04f,tip,cliff,glint);
                }
            }
            if (!lite) {
                p.face(1.05f,-.03f,1.37f,.01f,1.27f,-.11f,1.15f,-.16f,edge,bottom);
                p.face(-1.24f,-.12f,-1.06f,-.09f,-1.11f,-.21f,-1.17f,-.26f,cliff,bottom);
            }
        }
    }

    /** One scratch projection per frame. Local vertices are at most 1.6 widths from centre. */
    private static final class Plane {
        final BufferBuilder b;
        final Matrix4f m;
        float x,y,z,dx,dz,dy;
        int alpha;
        Plane(BufferBuilder b, Matrix4f m) { this.b=b; this.m=m; }
        void set(double u,double v,double w,double distance,double width,double opacity,boolean mirror) {
            double scale=22/(Math.sqrt(distance*distance+v*v)+1.6*width);
            x=(float)(u*scale); y=(float)(v*scale); z=(float)(w*scale);
            dy=(float)(width*scale);
            double axis=(mirror?-dy:dy)/distance;
            dx=(float)(w*axis); dz=(float)(-u*axis);
            alpha=(int)(255*opacity);
        }
        void point(float a,float h,int rgb) {
            b.vertex(m,x+a*dx,y+h*dy,z+a*dz).color(rgb>>16&255,rgb>>8&255,rgb&255,alpha).endVertex();
        }
        void face(float a,float h,float b,float j,float c,float k,float d,float l,int top,int bottom) {
            point(a,h,top); point(b,j,top); point(c,k,bottom); point(d,l,bottom);
        }
        void rect(float left,float low,float right,float high,int color) {
            face(left,high,right,high,right,low,left,low,color,color);
        }
    }
}
