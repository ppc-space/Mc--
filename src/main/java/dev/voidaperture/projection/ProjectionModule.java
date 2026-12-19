package dev.voidaperture.projection;

import dev.voidaperture.VoidAperture;
import net.minecraft.core.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;

public final class ProjectionModule {
    static final String NS = VoidAperture.ID;
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,NS);
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,NS);
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(ForgeRegistries.MENU_TYPES,NS);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES=DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,NS);
    public static final RegistryObject<Block> MACHINE=BLOCKS.register("basic_projector",BasicProjector::new);
    static final RegistryObject<Block> IMAGE=BLOCKS.register("projection_image",ImageBlock::new);
    static final RegistryObject<Item> KIT=ITEMS.register("basic_projector",()->new BlockItem(MACHINE.get(),new Item.Properties()));
    static final RegistryObject<MenuType<ProjectionMenu>> MENU=MENUS.register("base_projection",()->new MenuType<>(ProjectionMenu::new,FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<MenuType<ConditionerMenu>> CONDITIONER_MENU=MENUS.register("matter_conditioning",
            ()->new MenuType<>(ConditionerMenu::new,FeatureFlags.DEFAULT_FLAGS));
    private static final RegistryObject<RecipeSerializer<KitRecipe>> RECIPE=RECIPES.register("empty_anchor_projector",()->new SimpleCraftingRecipeSerializer<>(KitRecipe::new));
    private ProjectionModule(){}
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);MENUS.register(bus);RECIPES.register(bus);
    }
    /** Exact row-major ingredients for both the genuine serializer and read-only recipe guidance. */
    public static java.util.List<Item> basicIngredientItems() {
        return basicIngredientItems(dev.voidaperture.Industry.clientActive());
    }
    public static java.util.List<Item> basicIngredientItems(boolean industry) {
        Item shard=ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath(NS,"assimilated_shard"));
        Item anchor=ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath(NS,"portable_aperture"));
        if(industry){
            Item wafer=dev.voidaperture.Industry.item("refraction_wafer");
            return java.util.List.of(wafer,dev.voidaperture.Industry.item("optic_module"),wafer,shard,anchor,shard,
                    Items.QUARTZ,dev.voidaperture.Industry.item("control_board"),Items.QUARTZ);
        }
        return java.util.List.of(Items.AMETHYST_SHARD,Items.GLASS,Items.AMETHYST_SHARD,shard,anchor,shard,
                Items.QUARTZ,Items.COMPARATOR,Items.QUARTZ);
    }
    private static final class KitRecipe extends CustomRecipe {
        private KitRecipe(ResourceLocation name, CraftingBookCategory category){super(name,category);}
        @Override public boolean canCraftInDimensions(int w,int h){return w==3 && h==3;}
        @Override public boolean matches(CraftingContainer c,Level level){
            if(!canCraftInDimensions(c.getWidth(),c.getHeight()))return false;
            var items=basicIngredientItems(dev.voidaperture.Industry.active(level));
            for(int slot=0;slot<9;slot++){
                ItemStack stack=c.getItem(slot);
                if(stack.isEmpty()||stack.hasTag()||!stack.is(items.get(slot))||ProjectionRules.isVirtual(stack))return false;
            }
            return true;
        }
        @Override public ItemStack assemble(CraftingContainer c, RegistryAccess registry){return new ItemStack(KIT.get());}
        @Override public RecipeSerializer<?> getSerializer(){return RECIPE.get();}
    }
}
