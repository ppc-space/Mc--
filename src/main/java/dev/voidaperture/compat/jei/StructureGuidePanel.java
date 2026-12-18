package dev.voidaperture.compat.jei;

/** Geometry only: stays within the JEI texture at small GUI scales and uses the same transform for draw and hover. */
final class StructureGuidePanel {
    static final int WIDTH=174, HEIGHT=117, MAP_X=2, MAP_Y=22, MAP_SIZE=83;
    private final int width, depth, minX, minZ, left, top;
    final int step;

    StructureGuidePanel(int width,int depth,int minX,int minZ,int materialKinds){
        if(width<1||depth<1||width>MAP_SIZE||depth>MAP_SIZE||materialKinds<1||materialKinds>6)
            throw new IllegalArgumentException("Structure map does not fit the guide panel");
        this.width=width;this.depth=depth;this.minX=minX;this.minZ=minZ;
        step=Math.min(18,MAP_SIZE/Math.max(width,depth));
        left=MAP_X+(MAP_SIZE-step*width)/2;
        top=MAP_Y+(MAP_SIZE-step*depth)/2;
    }
    int pixelX(int x){return left+(x-minX)*step;}
    int pixelY(int z){return top+(z-minZ)*step;}
    boolean inside(double x,double y){return x>=left&&y>=top&&x<left+width*step&&y<top+depth*step;}
    int cellX(double x){return minX+(int)((x-left)/step);}
    int cellZ(double y){return minZ+(int)((y-top)/step);}
    int materialX(int i){return 98+(i%2)*37;}
    int materialY(int i){return 37+(i/2)*21;}
}
