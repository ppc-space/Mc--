package dev.voidaperture.orbitprint;

import com.mojang.math.Axis;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import static java.lang.Math.*;

/** Client-only camera. No preview gesture writes to the station's deployment orientation. */
final class WarpDiagram {
    final WarpKind kind;
    private final WarpLayout.Footprint bounds;
    private float yaw,pitch,zoom;
    private boolean dragging,moved;
    private double startX,startY;
    int layer;

    WarpDiagram(WarpKind kind){
        this.kind=kind;
        bounds=WarpLayout.bounds(WarpPattern.layout(kind));
        reset();
    }
    void reset(){
        yaw=-32;pitch=26;zoom=1;layer=-1;dragging=false;
    }
    boolean dragging(){return dragging;}
    void press(double x,double y){
        dragging=true;moved=false;startX=x;startY=y;
    }
    boolean drag(double x,double y,double dx,double dy){
        if(!dragging)return false;
        if(!moved&&hypot(x-startX,y-startY)<2)return true;
        moved=true;
        yaw=(yaw+(float)dx*1.8f)%360;
        pitch=max(-89,min(89,pitch+(float)dy*1.6f));
        return true;
    }
    boolean release(double x,double y){
        if(!dragging)return false;
        dragging=false;
        if(!moved&&hypot(x-startX,y-startY)<2)layer=layer+1>=bounds.height()?-1:layer+1;
        return true;
    }
    void zoom(double delta){
        zoom=max(.5f,min(3f,(float)(zoom*pow(1.15,delta))));
    }
    float scale(int turns){
        double rx=bounds.radiusX(),rz=bounds.radiusZ();
        double h=layer<0?bounds.height():1;
        double a=toRadians(yaw-90*turns),e=toRadians(pitch);
        double projectedWidth=2*(rx*abs(cos(a))+rz*abs(sin(a)));
        double projectedHeight=h*abs(cos(e))+2*(rx*abs(sin(a))+rz*abs(cos(a)))*abs(sin(e));
        return (float)(zoom*min(106/projectedWidth,64/projectedHeight));
    }
    void render(GuiGraphics g,int left,int top,int turns){
        var pose=g.pose();
        double h=bounds.height();
        float scale=scale(turns);
        g.flush();
        g.enableScissor(left+71,top+37,left+189,top+113);
        pose.pushPose();
        try{
            pose.translate(130,75,128);
            pose.scale(scale,-scale,scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw-90*turns));
            pose.translate(0,layer<0?-(h-1)*.5:-layer,-bounds.offsetZ());
            RenderSystem.enableDepthTest();
            WarpRenderer.solid(kind,pose,g.bufferSource(),Double.NEGATIVE_INFINITY,layer,-1);
            g.bufferSource().endBatch();
        }finally{
            pose.popPose();
            g.disableScissor();
        }
    }
}
