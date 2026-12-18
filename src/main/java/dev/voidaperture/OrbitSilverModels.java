package dev.voidaperture;

import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class OrbitSilverModels {
    static final ResourceLocation FRAME=asset("block/orbit_silver_frame"),CYLINDER=asset("block/orbit_formed_cylinder");
    private static final ModelResourceLocation SHARED=new ModelResourceLocation(asset("reality_frame"),"");
    private static final ModelProperty<Boolean> SILVER=new ModelProperty<>();
    private static ResourceLocation asset(String path){return ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,path);}

    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event){event.register(FRAME);event.register(CYLINDER);}
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        var models=event.getModels();var ordinary=models.get(SHARED);var silver=models.get(FRAME);
        if(ordinary!=null&&silver!=null)models.put(SHARED,new Frame(ordinary,silver));
    }
    private static final class Frame extends BakedModelWrapper<BakedModel>{
        private final BakedModel silver;
        Frame(BakedModel base,BakedModel silver){super(base);this.silver=silver;}
        @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data){
            var inherited=super.getModelData(level,pos,state,data);
            return OrbitSilverClient.silver(pos.asLong())?inherited.derive().with(SILVER,true).build():inherited;
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random,ModelData data,RenderType type){
            return Boolean.TRUE.equals(data.get(SILVER))?silver.getQuads(state,face,random,data,type):super.getQuads(state,face,random,data,type);
        }
    }
}
