package dev.voidaperture;

import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;

/** Shared registrations and immutable, count-aware bills. No client classes on the server. */
public final class Industry {
    private Industry(){}
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,VoidAperture.ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,VoidAperture.ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES=DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,VoidAperture.ID);
    private static final List<RegistryObject<? extends Block>> MACHINES=new ArrayList<>();
    static final RegistryObject<BlockEntityType<Workshop>> TYPE=TYPES.register("workshop",()->
        BlockEntityType.Builder.of(Workshop::new,MACHINES.stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));
    static final RegistryObject<MenuType<WorkshopMenu>> MENU=VoidAperture.MENUS.register("workshop",()->
        new MenuType<>(WorkshopMenu::new,FeatureFlags.DEFAULT_FLAGS));
    static void register(IEventBus bus){
        for(String id:IndustryCatalog.ORES){
            var b=BLOCKS.register(id,()->new Block(Block.Properties.of().strength(3,4).requiresCorrectToolForDrops().lightLevel(state->id.contains("refraction")?1:0)));
            VoidAperture.ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties()));
        }
        for(String id:IndustryCatalog.MACHINES){
            var b=BLOCKS.register(id,()->new Workshop.Device(id));
            MACHINES.add(b);
            VoidAperture.ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties()));
        }
        for(String id:IndustryCatalog.PARTS)VoidAperture.ITEMS.register(id,()->new Item(new Item.Properties()));
        BLOCKS.register(bus);TYPES.register(bus);RECIPES.register(bus);
    }
    public static boolean clientActive(){return FoldProfileWire.client(FoldProfileWire.INDUSTRIAL);}
    public static boolean active(Level w){return w instanceof ServerLevel l?FoldWorldProfile.industry(l):w!=null&&w.isClientSide&&clientActive();}
    public static Item item(String path){
        ResourceLocation id=path.contains(":")?ResourceLocation.parse(path):ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,path);
        Item value=ForgeRegistries.ITEMS.getValue(id);
        if(value==null||value==Items.AIR)throw new IllegalStateException("Missing workshop item "+id);
        return value;
    }
    public record Part(String id,int count){
        public ItemStack stack(){return new ItemStack(item(id),count);}
        boolean accepts(ItemStack s){return !s.isEmpty()&&s.is(item(id))&&plain(s);}
    }
    public record Job(String station,Part output,int ticks,int energy,List<Part> inputs){
        public Job{
            inputs=List.copyOf(inputs);
            if(inputs.isEmpty()||inputs.size()>6||ticks<1||energy<0||output.count()<1||
                inputs.stream().anyMatch(p->p.count()<1||p.count()>64))throw new IllegalArgumentException("Invalid job "+output);
        }
        public boolean fuel(){return output.id().equals(FoldFuelGraph.FUEL);}
    }
    public static List<Job> jobs(){return IndustryCatalog.JOBS;}
    static boolean plain(ItemStack s){
        return !s.hasTag()&&MachineBoundary.mayHaul(s)&&s.serializeNBT().getCompound("ForgeCaps").isEmpty();
    }
    public static boolean wrongBook(CraftingRecipe r,boolean industrial){
        if(r instanceof FoldCrafting)return industrial;
        return (r instanceof Pattern||r instanceof Loose)&&r.getId().getPath().startsWith("industry/")!=industrial;
    }
    static void refreshBook(net.minecraft.server.level.ServerPlayer player){
        if(!active(player.serverLevel()))return;
        var manager=player.serverLevel().getRecipeManager();
        player.resetRecipes(new ArrayList<>(manager.getAllRecipesFor(RecipeType.CRAFTING).stream().filter(r->wrongBook(r,true)).toList()));
        player.awardRecipes(manager.getRecipes().stream().filter(r->r.getId().getNamespace().equals(VoidAperture.ID)
            &&r.getId().getPath().startsWith("industry/")).toList());
    }
    private static boolean matchesMode(ResourceLocation id,CraftingContainer inv,Level level){
        boolean industrial=id.getPath().startsWith("industry/");
        if(industrial!=active(level))return false;
        if(industrial)for(int i=0;i<inv.getContainerSize();i++){
            var s=inv.getItem(i);if(!s.isEmpty()&&!plain(s))return false;
        }
        return true;
    }
    private static final RegistryObject<RecipeSerializer<?>> SHAPED=RECIPES.register("workshop_shaped",()->new ShapedRecipe.Serializer(){
        @Override public ShapedRecipe fromJson(ResourceLocation id,JsonObject j){return new Pattern(super.fromJson(id,j));}
        @Override public ShapedRecipe fromNetwork(ResourceLocation id,FriendlyByteBuf b){return new Pattern(super.fromNetwork(id,b));}
    });
    private static final RegistryObject<RecipeSerializer<?>> LOOSE=RECIPES.register("workshop_shapeless",()->new ShapelessRecipe.Serializer(){
        @Override public ShapelessRecipe fromJson(ResourceLocation id,JsonObject j){return new Loose(super.fromJson(id,j));}
        @Override public ShapelessRecipe fromNetwork(ResourceLocation id,FriendlyByteBuf b){return new Loose(super.fromNetwork(id,b));}
    });
    private static final class Pattern extends ShapedRecipe {
        Pattern(ShapedRecipe r){super(r.getId(),r.getGroup(),r.category(),r.getWidth(),r.getHeight(),r.getIngredients(),r.getResultItem(RegistryAccess.EMPTY),r.showNotification());}
        @Override public boolean matches(CraftingContainer c,Level l){return matchesMode(getId(),c,l)&&super.matches(c,l);}
        @Override public RecipeSerializer<?> getSerializer(){return SHAPED.get();}
    }
    private static final class Loose extends ShapelessRecipe {
        Loose(ShapelessRecipe r){super(r.getId(),r.getGroup(),r.category(),r.getResultItem(RegistryAccess.EMPTY),r.getIngredients());}
        @Override public boolean matches(CraftingContainer c,Level l){return matchesMode(getId(),c,l)&&super.matches(c,l);}
        @Override public RecipeSerializer<?> getSerializer(){return LOOSE.get();}
    }
}
