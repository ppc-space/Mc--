package dev.voidaperture;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

final class FoldCrafting extends ShapelessRecipe {
    private final int feature;
    private FoldCrafting(ShapelessRecipe vanilla,int feature){
        super(vanilla.getId(),vanilla.getGroup(),vanilla.category(),vanilla.getResultItem(RegistryAccess.EMPTY),vanilla.getIngredients());
        if(feature!=FoldWorldProfile.ENERGY&&feature!=FoldWorldProfile.PROCESS)
            throw new IllegalArgumentException("Unrecognized Fold crafting gate");
        this.feature=feature;
    }
    @Override public boolean matches(CraftingContainer matrix,Level level){
        boolean allowed=level instanceof ServerLevel server ? FoldWorldProfile.active(server,feature)
                : level.isClientSide && FoldProfileWire.client(feature);
        return allowed&&!Industry.active(level)&&super.matches(matrix,level);
    }
    @Override public RecipeSerializer<?> getSerializer(){return FoldEnergy.RECIPE_SERIALIZER.get();}
    static final class Serializer extends ShapelessRecipe.Serializer{
        @Override public ShapelessRecipe fromJson(ResourceLocation id,JsonObject json){
            int feature=switch(GsonHelper.getAsString(json,"fold_feature")){
                case "energy"->FoldWorldProfile.ENERGY;
                case "process"->FoldWorldProfile.PROCESS;
                default->throw new IllegalArgumentException("Unrecognized Fold crafting feature");
            };
            return new FoldCrafting(super.fromJson(id,json),feature);
        }
        @Override public ShapelessRecipe fromNetwork(ResourceLocation id,FriendlyByteBuf buf){
            var base=super.fromNetwork(id,buf);
            return new FoldCrafting(base,buf.readUnsignedByte());
        }
        @Override public void toNetwork(FriendlyByteBuf buf,ShapelessRecipe value){
            if(!(value instanceof FoldCrafting instance))throw new IllegalArgumentException("Not a world Fold recipe");
            super.toNetwork(buf,value);
            buf.writeByte(instance.feature);
        }
    }
}
