package dev.voidaperture;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.Map;

final class R2Renderer implements BlockEntityRenderer<BlockEntity> {
    private static final Map<String,String> SYMBOLS=Map.ofEntries(
        Map.entry("well","prism"),Map.entry("grow","raw_refraction"),Map.entry("forge","phase_tungsten_ingot"),
        Map.entry("kettle","freq"),Map.entry("anneal","anchor"),Map.entry("spectrum","real"),
        Map.entry("logic","matrix"),Map.entry("parallel","rift_iron_ore"),Map.entry("harvester","raw_refraction"),
        Map.entry("polar","guidebase"),Map.entry("abyss","anti"));
    @Override public void render(BlockEntity be,float partial,PoseStack pose,MultiBufferSource out,int light,int overlay){
        boolean lit=be.getBlockState().getValue(BlockStateProperties.LIT);
        boolean map=be instanceof R2.MapEntity;
        String id=map?"chart":lit?SYMBOLS.get(((R2Device)be).id()):null;
        if(be.getLevel()==null)return;
        double phase=((be.getLevel().getGameTime()%160)+partial)*Math.PI/80;
        if(be instanceof R2Device device){
            new R2Parts(pose,out,light,lit,phase).draw(device);
            if(!be.getLevel().isEmptyBlock(be.getBlockPos().above()))return;
            if(id==null||device.id().equals("forge"))return;
        }
        double high="freq".equals(id)||"guidebase".equals(id)?1.78:1.52;
        pose.pushPose();pose.translate(.5,lit?high+.055*Math.sin(phase*2):1.035,.5);
        if(id.equals("anti")){
            boolean tall=be.getLevel().getBlockState(be.getBlockPos().above(7)).is(FactoryPlan.Part.LENS.block("abyss"));
            pose.translate(0,tall?2.95:.45,0);
            if(tall)pose.scale(1.25f,1.25f,1.25f);
            PixelFxRenderer.cavity(pose,be.getLevel().getGameTime(),partial);
            pose.popPose();return;
        }
        pose.mulPose(Axis.YP.rotation((float)(lit?phase:0)));
        if(map)pose.mulPose(Axis.XP.rotationDegrees(90));
        float size=map?.91f:.54f;pose.scale(size,size,size);
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(R2.item(id)),ItemDisplayContext.FIXED,
                lit?LightTexture.FULL_BRIGHT:light,overlay,pose,out,be.getLevel(),0);
        pose.popPose();
    }
}
