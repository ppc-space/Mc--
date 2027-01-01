package dev.voidaperture;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.voidaperture.hollow.HollowHorizon;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** A distant deck and keel sampled on the same polar grid as the terrain generator. */
final class OrbitalHaze {
    private static final int N=192;
    private static final float[] X=new float[N+1],Z=new float[N+1];
    static {
        for(int i=0;i<=N;i++){
            double a=i*Math.PI*2/N;
            X[i]=(float)Math.cos(a);Z[i]=(float)Math.sin(a);
        }
    }
    private static void v(BufferBuilder b,Matrix4f m,double x,double y,double z,int col,int alpha){
        b.vertex(m,(float)(x*.04),(float)(y*.04),(float)(z*.04))
            .color(col>>16,col>>8&255,col&255,alpha).endVertex();
    }
    private static double fade(double d){
        d=Math.max(0,Math.min(1,d));return d*d*(3-2*d);
    }
    static void draw(BufferBuilder b,PoseStack ps,Vec3 eye,float far,boolean lite){
        var m=ps.last().pose();
        int step=lite?2:1;
        for(var a:HollowHorizon.arcs()){
            double dx=a.x()-eye.x,dz=a.z()-eye.z,r=a.radius();
            if(dx*dx+dz*dz>(r+470)*(r+470))continue;
            boolean first=a.x()==8&&a.z()==-158;
            double ct=a.tilt()*Math.cos(a.phase()),st=a.tilt()*Math.sin(a.phase());
            for(int i=0;i<N;i+=step){
                int j=i+step;
                double angle=(i+.5*step)*Math.PI*2/N;
                if(!a.visible(angle)||a.debris()&&i%5<2)continue;
                double sector=(angle-a.spin())*6/Math.PI;
                int slot=(int)Math.floor(sector);
                int joint=Math.floorMod(slot+1,12);
                if((a.breaks()&(1<<joint))!=0&&Math.abs(sector-slot-.5)*Math.PI*r/6<10)continue;
                double x=dx+X[i]*r,z=dz+Z[i]*r,xx=dx+X[j]*r,zz=dz+Z[j]*r;
                double y=a.base()+ct*X[i]-st*Z[i],yy=a.base()+ct*X[j]-st*Z[j];
                if(first){
                    y=Math.max(y,123-Math.max(0,72-Z[i]*r));
                    yy=Math.max(yy,123-Math.max(0,72-Z[j]*r));
                }
                y-=eye.y;yy-=eye.y;
                double d=Math.sqrt(x*x+y*y+z*z);
                int alpha=(int)(177*fade((d-far*.68)/(far*.36))*fade((450-d)/170));
                if(alpha<2)continue;
                boolean rib=i%4==0;
                int keel=rib?9:5;
                v(b,m,x,y,z,0x65668b,alpha);v(b,m,xx,yy,zz,0x65668b,alpha);
                v(b,m,xx,yy-keel,zz,0x33294c,alpha);v(b,m,x,y-keel,z,0x33294c,alpha);
                v(b,m,x-X[i]*6,y,z-Z[i]*6,0x99b6cf,alpha);
                v(b,m,xx-X[j]*6,yy,zz-Z[j]*6,0x99b6cf,alpha);
                v(b,m,xx+X[j]*6,yy,zz+Z[j]*6,0x49496d,alpha);
                v(b,m,x+X[i]*6,y,z+Z[i]*6,0x49496d,alpha);
                if(rib&&!lite){
                    v(b,m,x,y,z,0xc1ffff,alpha);v(b,m,xx,yy,zz,0xc1ffff,alpha);
                    v(b,m,xx,yy-1,zz,0x98ecff,alpha);v(b,m,x,y-1,z,0x98ecff,alpha);
                }
            }
        }
    }
}
