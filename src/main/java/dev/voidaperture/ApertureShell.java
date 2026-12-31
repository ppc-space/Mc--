package dev.voidaperture;

import java.util.ArrayList;
import java.util.List;

/** Shared by the mounted mesh and the offline item model baker. Units are 1/32 block. */
final class ApertureShell {
    static final int SIZE = 32;
    // One quadrant, outside silhouette and recessed lens opening.
    private static final int[] OUTER = {16,12,10,8,6,5,4,4,3,3,2,2,1,1,1,1};
    private static final int[] INNER = {16,16,16,16,16,16,13,11,9,8,8,7,7,6,6,6};
    record Box(int x, int y, int w, int h, int depth) {}
    static final List<Box> BOXES = build();

    static int depth(int x,int y) {
        if (x<0 || x>=SIZE || y<0 || y>=SIZE) return 0;
        x=Math.min(x,31-x);
        y=Math.min(y,31-y);
        if(x<OUTER[y])return 0;
        if(x>=INNER[y])return 1;
        if(x>=12 && y<5 || y>=12 && x<5)return 5;
        return 3;
    }

    // Tile each height once so the face UVs match the flat, distant sprite exactly.
    private static List<Box> build() {
        var tiles = new ArrayList<Box>();
        var taken = new boolean[SIZE][SIZE];
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++) {
            int z=depth(x,y);
            if(z==0 || taken[y][x])continue;
            int w=1,h=1;
            while(depth(x+w,y)==z && !taken[y][x+w])w++;
            rows: while(y+h<SIZE) {
                for(int i=x;i<x+w;i++)if(taken[y+h][i] || depth(i,y+h)!=z)break rows;
                h++;
            }
            for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)taken[j][i]=true;
            tiles.add(new Box(x,y,w,h,z));
        }
        return List.copyOf(tiles);
    }

    // Directed edges run clockwise in screen coordinates with the solid on the right.
    record Edge(int x, int y, int endX, int endY, int low, int high) {
        int shade() { return y>endY?130:y<endY?75:x<endX?170:94; }
    }
    static final List<Edge> EDGES = edges();
    private static List<Edge> edges(){
        var edges = new ArrayList<Edge>();
        for(int axis=0;axis<2;axis++)for(int line=0;line<=SIZE;line++){
            for(int i=0;i<SIZE;){
                int x=axis==0?i:line, y=axis==0?line:i;
                int a=depth(x,y), b=depth(x-axis,y-1+axis);
                i++;
                if(a==b)continue;
                while(i<SIZE){
                    int u=axis==0?i:line, v=axis==0?line:i;
                    if(depth(u,v)!=a || depth(u-axis,v-1+axis)!=b)break;
                    i++;
                }
                boolean forward=axis==0?a>b:b>a;
                int u=axis==0?i:line, v=axis==0?line:i;
                int lo=Math.min(a,b),hi=Math.max(a,b);
                edges.add(forward?new Edge(x,y,u,v,lo,hi):new Edge(u,v,x,y,lo,hi));
            }
        }
        return List.copyOf(edges);
    }
}
