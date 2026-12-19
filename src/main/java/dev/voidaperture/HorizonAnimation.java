package dev.voidaperture;

/** Source animation is 120 frames at 30 fps, one loop per 80 game ticks. */
final class HorizonAnimation {
    static final int WIDTH=184, HEIGHT=132, COLUMNS=10, ROWS=12;
    static final int RANGE=48;
    record Uv(float left,float top,float right,float bottom){}
    static final Uv[] FRAMES=grid(COLUMNS,ROWS,WIDTH,HEIGHT);
    static Uv[] grid(int columns,int rows,int width,int height){
        var grid=new Uv[columns*rows];
        for(int i=0;i<grid.length;i++){
            int x=i%columns,y=i/columns;
            // Tiny inset protects against rounding into neighboring frames with nearest sampling.
            float dx=.01f/width,dy=.01f/height;
            grid[i]=new Uv((x+dx)/columns,(y+dy)/rows,(x+1-dx)/columns,(y+1-dy)/rows);
        }
        return grid;
    }
    static int frame(long tick,float partial){
        double time=Math.floorMod(tick,80)+(double)Math.max(0,Math.min(partial,1));
        return (int)(time*1.5)%FRAMES.length;
    }
    static float visibility(double distance){
        // Avoid covering the screen as the player's eye crosses the center.
        return (float)Math.max(0,Math.min(1,Math.min((distance-.18)/.68,(RANGE-distance)/8)));
    }
    private HorizonAnimation(){}
}
