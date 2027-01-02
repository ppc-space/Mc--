package dev.voidaperture;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;

record R2Parts(PoseStack pose,MultiBufferSource buffers,int light,boolean lit,double phase){
    static final Block CASE=Blocks.POLISHED_DEEPSLATE, EDGE=Blocks.SMOOTH_STONE, GLASS=Blocks.BLUE_STAINED_GLASS,
        ICE=Blocks.SEA_LANTERN, GOLD=Blocks.GOLD_BLOCK, VIOLET=Blocks.AMETHYST_BLOCK;
    private void part(Block state,double x,double y,double z,double width,double height,double depth){
        pose.pushPose();pose.translate(x-width*.5,y,z-depth*.5);
        pose.scale((float)width,(float)height,(float)depth);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state.defaultBlockState(),pose,buffers,
            lit&&(state==ICE||state==GOLD||state==VIOLET)?LightTexture.FULL_BRIGHT:light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
    private void ring(double y,double radius,int n,double angle,double tilt,Block material){
        pose.pushPose();pose.translate(0,y,0);pose.mulPose(Axis.ZP.rotation((float)tilt));
        pose.mulPose(Axis.YP.rotation((float)angle));
        int count=n;
        for(int i=0;i<count;i++){
            part(i%(count/4)==0?material:EDGE,0,0,radius,1.85*radius*Math.tan(Math.PI/count),.045,.058);
            pose.mulPose(Axis.YP.rotation((float)(2*Math.PI/count)));
        }
        pose.popPose();
    }
    void draw(R2Device d){
        var w=d.getLevel();var pos=d.getBlockPos();
        if(w==null||!w.isEmptyBlock(pos.above()))return;
        String id=d.id();
        if(id.startsWith("energy")||id.equals("modified_case"))return;
        boolean compact=false;
        for(var dir:Direction.Plane.HORIZONTAL)if(!w.getBlockState(pos.relative(dir)).is(R2.IRON.get())
            ||!w.isEmptyBlock(pos.above().relative(dir)))compact=true;
        boolean far=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))>24*24;
        double t=lit?phase:0;
        pose.pushPose();pose.translate(.5,1.001,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-d.frameFace().toYRot()));
        switch(id){
            case "harvester"->{
                for(int j=-2;j<=2;j++)part(GLASS,j*.18,.03,0,.14,.12+.03*j,.8);
                part(lit?ICE:EDGE,0,.17,0,.22,.04,.22);
            }
            case "depot","vault"->{
                for(int i=-1;i<=1;i++){
                    int h=id.equals("depot")?1:i==0?4:3;
                    for(int j=0;j<h;j++){
                        part(CASE,i*.29,j*.16,0,.26,.15,.67);
                        part(j%2==0?EDGE:GOLD,i*.29,j*.16+.07,.34,.19,.026,.015);
                    }
                }
            }
            case "merge"->{
                for(int i=-1;i<=1;i++){part(CASE,i*.31,0,0,.17,.37,.17);part(i==0?GOLD:ICE,i*.31,.37,0,.15,.07,.15);}
            }
            case "well","abyss"->{
                part(Blocks.BLACK_CONCRETE,0,0,0,.87,.035,.87);
                ring(.05,.42,far?8:16,t,0,id.equals("well")?ICE:VIOLET);
                if(!compact)for(int i:new int[]{-1,1}){
                    part(CASE,i,0,0,.31,.66,.31);part(EDGE,i,.66,0,.38,.08,.38);part(ICE,i,.74,0,.24,.03,.24);
                }
            }
            case "polar"->{
                for(int i=0;i<5;i++){
                    part(i==((int)(phase*5/Math.PI)%5)&&lit?ICE:CASE,0,i*.09,0,.78,.055,.78);
                    part(EDGE,0,i*.09+.055,0,.8,.015,.8);
                }
            }
            case "grow"->{
                for(int i=compact?0:-1;i<=(compact?0:1);i++){
                    part(EDGE,i,0,0,.68,.09,.68);part(GLASS,i,.09,0,.54,.72,.54);part(CASE,i,.81,0,.68,.09,.68);
                    if(i!=0)part(lit?ICE:VIOLET,i,.1,0,.17,.34+Math.sin(t*3+i)*.16,.17);
                }
            }
            case "forge"->{
                if(w.getBlockState(pos.above(2)).is(FactoryPlan.Part.HEAT.block(id))){
                    double h=.65-(lit?.46*Math.pow(.5+.5*Math.cos(t*8),4):0);
                    part(CASE,0,0,0,.84,.12,.80);
                    part(lit?Blocks.MAGMA_BLOCK:EDGE,0,.12,0,.65,.045,.56);
                    part(EDGE,0,h,0,.82,.14,.66);
                    part(CASE,0,h+.14,0,.46,.86-h,.42);
                    break;
                }
                double spacing=compact?.4:.92;
                for(double x:new double[]{-spacing,spacing})part(CASE,x,0,0,.17,.86,.52);
                part(EDGE,0,.84,0,2*spacing+.23,.12,.69);
                double h=.68-(lit?.48*Math.pow(.5+.5*Math.cos(t*8),4):0);
                part(CASE,0,h,0,.59,.15,.52);part(EDGE,0,h+.15,0,.23,.86-h-.15,.23);
                part(lit?Blocks.MAGMA_BLOCK:CASE,0,.015,0,.65,.13,.65);
            }
            case "kettle"->{
                for(int j=0;j<6;j++){
                    double a=.55+.38*Math.sin(Math.PI*j/5);
                    part(j%2==0?CASE:EDGE,0,j*.1,0,a,.09,a);
                }
                ring(.62,.22,8,t,0,VIOLET);
            }
            case "anneal"->{
                ring(.46,.42,far?8:16,t,1.16,ICE);ring(.46,.42,far?8:16,-t,-1.16,VIOLET);
            }
            case "logic"->{
                for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
                    double y=.14+.09*Math.cos(t*4+i+j);part(CASE,i*.3,0,j*.3,.26,y,.26);
                    part(lit?VIOLET:EDGE,i*.3,y,j*.3,.21,.045,.21);
                }
            }
            case "spectrum"->{
                for(int i=compact?0:-2;i<=(compact?0:2);i++){
                    pose.pushPose();pose.translate(i*.53,0,0);ring(.47,.42,far?8:12,t+i,Math.PI/2,ICE);pose.popPose();
                }
            }
            case "parallel"->{
                var forward=d.frameFace();
                if(lit&&w.getBlockState(pos.relative(forward,3).above().relative(forward.getClockWise())).is(FactoryPlan.Part.LENS.block(id))){
                    double flight=(phase*2/Math.PI)%1;
                    part(ICE,0,.28,2.8*flight,.24,.13,.4);
                    part(VIOLET,0,.30,2.8*flight-.18,.14,.09,.20);
                }
                if(!compact)for(int j=0;j<4;j++){
                    part(CASE,0,0,1,.45,.22,.45);part(j%2==0?VIOLET:ICE,0,.22,1,.25,.11,.25);
                    pose.mulPose(Axis.YP.rotationDegrees(90));
                }
                ring(.14,.4,far?8:12,t,0,GOLD);
            }
        }
        pose.popPose();
    }
}
