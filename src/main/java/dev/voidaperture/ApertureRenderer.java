package dev.voidaperture;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** One cutout batch for all four portable families and all four connection states. */
final class ApertureRenderer {
    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"textures/aperture/shell.png");
    private static final RenderType TYPE = RenderType.entityCutout(ATLAS);
    private static final ApertureShell.Box FLAT = new ApertureShell.Box(0,0,32,32,1);

    static void icon(GuiGraphics g, int x, int y, int size, int style) {
        int u=((style-1)%4)*32, v=((style-1)/4)*32;
        g.blit(ATLAS,x,y,size,size,(float)u,(float)v,32,32,128,128);
    }

    static void endpointIcon(GuiGraphics g, int x, int y, boolean worm, boolean linked, boolean waiting) {
        icon(g,x,y,16,Visuals.style(worm,SupplyMode.BUFFER,waiting?3:linked?1:0));
    }

    static void draw(MultiBufferSource buffers, PoseStack.Pose pose, Visuals.Decal decal,
                     Vec3 center, Vec3 right, Vec3 up, Vec3 normal) {
        var out=buffers.getBuffer(TYPE);
        var origin=center.subtract(right).add(up);
        var dx=right.scale(1./16);
        var dy=up.scale(-1./16);
        var dz=normal.scale(dx.length());
        var matrix=new Matrix4f(pose.pose()).mul(new Matrix4f(
                (float)dx.x,(float)dx.y,(float)dx.z,0,
                (float)dy.x,(float)dy.y,(float)dy.z,0,
                (float)dz.x,(float)dz.y,(float)dz.z,0,
                (float)origin.x,(float)origin.y,(float)origin.z,1));
        int u=(decal.base()-1)*32, v=((decal.style()-1)/4)*32;
        if(center.lengthSqr()>16*16){
            front(out,pose,matrix,normal,u,v,FLAT);
            return;
        }
        for(var box:ApertureShell.BOXES)front(out,pose,matrix,normal,u,v,box);
        // Sample the titanium shoulder of the top clamp. No front artwork on the narrow walls.
        float tu=u+14.5f,tv=v+2.5f;
        Vec3 left=right.normalize().scale(-1), top=up.normalize();
        Vec3 east=left.scale(-1), bottom=top.scale(-1);
        for(var e:ApertureShell.EDGES){
            var n=e.x()<e.endX()?top:e.x()>e.endX()?bottom:e.y()<e.endY()?east:left;
            int c=e.shade();
            vertex(out,pose,matrix,n,e.x(),e.y(),e.high(),tu,tv,c);
            vertex(out,pose,matrix,n,e.endX(),e.endY(),e.high(),tu,tv,c);
            vertex(out,pose,matrix,n,e.endX(),e.endY(),e.low(),tu,tv,c);
            vertex(out,pose,matrix,n,e.x(),e.y(),e.low(),tu,tv,c);
        }
    }
    private static void front(VertexConsumer out,PoseStack.Pose pose,Matrix4f matrix,Vec3 n,
                              int u,int v,ApertureShell.Box b){
        int x=b.x(),y=b.y(),r=x+b.w(),t=y+b.h(),z=b.depth();
        vertex(out,pose,matrix,n,x,y,z,u+x,v+y,255);
        vertex(out,pose,matrix,n,x,t,z,u+x,v+t,255);
        vertex(out,pose,matrix,n,r,t,z,u+r,v+t,255);
        vertex(out,pose,matrix,n,r,y,z,u+r,v+y,255);
    }
    private static void vertex(VertexConsumer out,PoseStack.Pose pose,Matrix4f mat,Vec3 n,
                               int x,int y,int z,float u,float v,int c){
        out.vertex(mat,x,y,z).color(c,c,c,255).uv(u/128f,v/128f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(),(float)n.x,(float)n.y,(float)n.z).endVertex();
    }
}
