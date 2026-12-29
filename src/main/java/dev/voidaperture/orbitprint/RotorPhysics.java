package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.*;
import static java.lang.Math.*;

/** The same world clock drives both sides. The origin stays on the build grid. */
public final class RotorPhysics {
    public static Iterable<VoxelShape> blocks(Level world,net.minecraft.world.entity.Entity moving,AABB box){
        return ()->new net.minecraft.world.level.BlockCollisions<>(world,moving,box,false,(pos,shape)->shape);
    }
    static boolean active(Printer p){
        return !p.isRemoved()&&p.prism==PrismPlan.TRIO&&p.phase==Printer.Phase.FORMED
            &&p.built.cardinality()==p.required()&&PrismPlan.looseRotor(p.prism,p.manual)<0;
    }
    static float angle(Printer p,float partial){
        double ticks=max(0,p.getLevel().getGameTime()-p.formedAt+(double)partial);
        double travel=ticks<20?ticks*ticks/40:ticks-10;
        return (float)((travel%720)*(2*PI/720));
    }
    static boolean moving(Member m){
        if(m.tile()<0||m.getLevel()==null)return false;
        var v=PrismPlan.TRIO.get(m.tile()>>2);
        if(v.y()<10)return false;
        var origin=Printer.offset(m.getBlockPos(),m.tile()&3,-v.x(),-v.y(),14-v.z());
        Level w=m.getLevel();
        return w.hasChunkAt(origin)&&w.getBlockEntity(origin) instanceof Printer p&&active(p);
    }
    private record Part(int slot,double x,double z,double y,double top,double w,double d){}
    private static final class Plan {
        static final List<Part> parts=load();
        static List<Part> load(){
            List<Part> parts=new ArrayList<>();
            for(int i=0;i<PrismPlan.TRIO.count();i++){
                var v=PrismPlan.TRIO.get(i);
                if(v.y()<10)continue;
                var b=TripodCells.at(i).bounds();
                parts.add(new Part(i,v.x()-.5+(b[0]+b[3])*.5,v.z()-.5+(b[2]+b[5])*.5,
                    v.y()+b[1],v.y()+b[4],b[3]-b[0],b[5]-b[2]));
            }
            // A clipped surface mesh can leave an empty interior, especially at cell seams.
            // Fill the inscribed cores of all three octagonal shafts and the central bearing.
            for(int i=0;i<3;i++){
                double a=-2.29+i*2*PI/3,x=11.46*sin(a),z=11.46*cos(a);
                for(int j=0;j<6;j++){
                    double w=1.28*(.16+.70*j/6);
                    parts.add(new Part(-1,x,z,10.35+1.63*j/6,10.35+1.63*(j+1)/6,w,w));
                }
                parts.add(new Part(-1,x,z,11.98,14.85,1.1,1.1));
                parts.add(new Part(-1,x,z,14.85,15.85,.54,.54));
                parts.add(new Part(-1,x,z,15.85,16.78,1.38,1.38));
            }
            parts.add(new Part(-1,0,0,15.45,17.18,1.52,1.52));
            return List.copyOf(parts);
        }
    }
    /** Add only boxes touched by this movement. Subdivide rotated footprints to avoid solid corners. */
    public static List<VoxelShape> query(Level level,AABB box){
        var printers=level.isClientSide?Printer.CLIENT_PRINTERS:HandBuild.loaded;
        if(printers.isEmpty())return null;
        List<VoxelShape> hits=null;
        for(var p:printers){
            if(p.getLevel()!=level||p.isRemoved()||p.phase!=Printer.Phase.FORMED)continue;
            int y=p.getBlockPos().getY();
            if(box.maxY<=y+10||box.minY>=y+18||!active(p))continue;
            var center=p.center();
            double cx=center.getX()+.5,cz=center.getZ()+.5;
            if(box.minX>cx+15||box.maxX<cx-15||box.minZ>cz+15||box.maxZ<cz-15)continue;
            double a=angle(p,0)-p.turns*PI/2,c=cos(a),s=sin(a),C=abs(c),S=abs(s);
            for(var part:Plan.parts){
                if(part.y+y>=box.maxY||part.top+y<=box.minY||(part.slot>=0&&p.manual.get(part.slot)))continue;
                double x=cx+part.x*c+part.z*s,z=cz+part.z*c-part.x*s;
                if(x+1.2<=box.minX||x-1.2>=box.maxX||z+1.2<=box.minZ||z-1.2>=box.maxZ)continue;
                int nx=(int)ceil(part.w*5),nz=(int)ceil(part.d*5);
                double w=part.w/nx,d=part.d/nz,rx=(C*w+S*d)/2,rz=(S*w+C*d)/2;
                for(int i=0;i<nx;i++)for(int j=0;j<nz;j++){
                    double u=(i+.5)*w-part.w*.5,v=(j+.5)*d-part.d*.5;
                    double X=x+c*u+s*v,Z=z+c*v-s*u;
                    if(X+rx<=box.minX||X-rx>=box.maxX||Z+rz<=box.minZ||Z-rz>=box.maxZ)continue;
                    if(hits==null)hits=new ArrayList<>();
                    hits.add(Shapes.box(X-rx,y+part.y,Z-rz,X+rx,y+part.top,Z+rz));
                }
            }
        }
        return hits;
    }
}