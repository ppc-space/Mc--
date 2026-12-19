package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Exact horizontal footprint. Coordinates are block centres for tests, block corners for edges. */
final class WarpField {
    static final int BASE=32,EXTENSION=24,LIMIT=BASE+EXTENSION,HEIGHT=64;
    static boolean socket(int x,int y,int z){
        long r=(long)x*x+(long)z*z;
        return r>=24*24&&r<=32*32&&Math.abs(y)<=8;
    }
    static int zone(BlockPos origin,List<BlockPos> live,int x,int z){
        if(WarpLayout.inRange(x-origin.getX(),z-origin.getZ(),BASE))return 1;
        for(int i=0;i<live.size();i++){
            var c=live.get(i);
            if(WarpLayout.inRange(x-c.getX(),z-c.getZ(),EXTENSION))return 2;
        }
        return 0;
    }
    record Edge(int x,int z,int dx,int dz,boolean extension){}
    static List<Edge> outline(BlockPos origin,List<BlockPos> live){
        // Empty padding on all sides includes both faces of the outermost block.
        int size=LIMIT*2+3;
        byte[][] cells=new byte[size][size];
        for(int x=-LIMIT;x<=LIMIT;x++)for(int z=-LIMIT;z<=LIMIT;z++)
            cells[x+LIMIT+1][z+LIMIT+1]=(byte)zone(origin,live,x+origin.getX(),z+origin.getZ());
        var edges=new ArrayList<Edge>();
        for(int axis=0;axis<2;axis++)for(int j=1;j<size;j++){
            int start=1,last=0;
            for(int i=1;i<size;i++){
                int a=axis==0?cells[i][j-1]:cells[j-1][i];
                int b=axis==0?cells[i][j]:cells[j][i];
                int side=(a==0||b==0)?a-b:0;
                if(side==last)continue;
                if(last!=0){
                    int k=j-LIMIT-1,s=start-LIMIT-1,len=i-start;
                    edges.add(axis==0?new Edge(s,k,len,0,Math.abs(last)==2):
                        new Edge(k,s,0,len,Math.abs(last)==2));
                }
                last=side;start=i;
            }
        }
        return List.copyOf(edges);
    }
}
