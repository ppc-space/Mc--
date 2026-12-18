package dev.voidaperture;

import java.util.*;
import java.util.function.Predicate;

/** Offsets from controller. Local +Z walks into the machine; +X is the builder's right. */
final class SingularityShape {
    private static final String[] LAYERS={
        "FFCFF/F...F/I...O/F...F/FFFFF",
        "F...F/...../...../...../F...F",
        "F.L.F/..+../L+++L/..+../F.L.F",
        "F...F/...../...../...../F...F",
        "FFFFF/F...F/F...F/F...F/FFFFF"};
    static final int[] DX={0,1,0,-1},DZ={-1,0,1,0};
    record Cell(int x,int y,int z,char type,int facing,boolean center) {}
    static List<Cell> rotated(int front){
        int right=(front+3)&3;
        List<Cell> out=new ArrayList<>();
        for(int y=0;y<5;y++)for(int z=0;z<5;z++)for(int x=-2;x<=2;x++){
            char t=LAYERS[y].charAt(6*z+x+2);
            if(t=='.')continue;
            int face=switch(t){
                case 'I' -> (front+1)&3;
                case 'O' -> right;
                case 'L' -> (front+(x<0?3:x>0?1:z==0?2:0))&3;
                default -> front;
            };
            out.add(new Cell(x*DX[right]-z*DX[front],y,x*DZ[right]-z*DZ[front],t,face,t=='+'&&x==0&&z==2));
        }
        return List.copyOf(out);
    }
    static Cell firstFailure(List<Cell> cells,Predicate<Cell> ok){
        for(var c:cells)if(!ok.test(c))return c;return null;
    }
    /** Packed homogeneous 9-slot output. Left side accepts one locked sample only. */
    static final class Line {
        int elapsed,progress,count;
        boolean stable(int goal){return elapsed>=goal;}
        boolean calculate(int goal){if(stable(goal))return false;elapsed++;return true;}
        boolean produce(int ticks){
            if(count>=576)return false;
            if(++progress>=ticks){count++;progress=0;}
            return true;
        }
        void stop(){progress=0;}
        int extract(int slot,int max,boolean simulate){
            if(slot<0||slot>=9||max<=0)return 0;
            int taken=Math.max(0,Math.min(Math.min(max,64),count-64*slot));
            if(!simulate)count-=taken;
            return taken;
        }
    }
}
