package dev.voidaperture.orbit;

import java.util.Set;
import dev.voidaperture.MachineBoundary;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Forge 1.20.1 admission policy. Runtime datapack tags grant ordinary samples, not stack state. */
public final class OrbitResourcePolicy {
    private static final String MOD = "void_aperture";
    private static final TagKey<Item> VANILLA = tag("orbit/vanilla_resources");
    private static final TagKey<Item> COMPAT = tag("orbit/compatible_resources");
    private static final TagKey<Item> STOP = tag("orbit/production_disabled");

    // Preserve the exact 0.2.0 development allowlist even if an integration datapack
    // deliberately replaces the vanilla tag. STOP is the explicit way to disable one.
    private static final Set<String> LEGACY = Set.of("iron_ingot","copper_ingot","gold_ingot",
        "coal","redstone","lapis_lazuli","quartz","amethyst_shard","stone","cobblestone",
        "dirt","sand","gravel","diamond","emerald","raw_iron","raw_gold","raw_copper",
        "clay_ball","oak_log","glass");

    private static final Set<String> FORBIDDEN_VANILLA = Set.of("air","bedrock","barrier","light",
        "structure_void","structure_block","jigsaw","command_block","chain_command_block",
        "repeating_command_block","command_block_minecart","debug_stick","knowledge_book",
        "end_portal_frame","spawner","reinforced_deepslate","budding_amethyst","petrified_oak_slab",
        "dragon_egg","dragon_head","player_head","skeleton_skull","wither_skeleton_skull",
        "zombie_head","creeper_head","piglin_head","bundle","spore_blossom");

    private static final Set<String> LOCAL_SHARDS = Set.of("stable_shard","assimilated_shard");

    private OrbitResourcePolicy() {}
    private static TagKey<Item> tag(String name) {
        return TagKey.create(Registries.ITEM,new ResourceLocation(MOD,name));
    }

    public static boolean itemAllowed(ItemStack original) {
        if (!plainIdentity(original) || original.is(STOP)) return false;
        var id=ForgeRegistries.ITEMS.getKey(original.getItem());
        return switch (id.getNamespace()) {
            case MOD -> true; // plainIdentity confines our namespace to the two approved shards.
            case "minecraft" -> LEGACY.contains(id.getPath()) || original.is(VANILLA);
            default -> original.is(COMPAT);
        };
    }

    public static boolean advancedItemAllowed(ItemStack stack){
        if(!plainIdentity(stack)||stack.is(STOP))return false;
        var id=ForgeRegistries.ITEMS.getKey(stack.getItem());
        return "minecraft".equals(id.getNamespace()) &&
            (itemAllowed(stack)||Set.of("obsidian","netherite_scrap").contains(id.getPath()));
    }

    /** Reconstruct only an already-booked plain entry of the exact registry identity and cap.
     * A datapack removal halts new production but must not confiscate existing ordinary stock. */
    public static ItemStack restoreItem(OrbitProduction.Sample sample,int amount) {
        if(sample==null || sample.medium()!=OrbitProduction.Medium.ITEM || amount<=0
                || amount>sample.stackCap()) return ItemStack.EMPTY;
        var id=ResourceLocation.tryParse(sample.key());
        if(id==null || !id.toString().equals(sample.key())) return ItemStack.EMPTY;
        var type=ForgeRegistries.ITEMS.getValue(id);
        if(type==null || !id.equals(ForgeRegistries.ITEMS.getKey(type))) return ItemStack.EMPTY;
        var result=new ItemStack(type,amount);
        return result.getMaxStackSize()==sample.stackCap() && plainIdentity(result)
            ?result:ItemStack.EMPTY;
    }

    private static boolean plainIdentity(ItemStack stack) {
        if (!MachineBoundary.mayHaul(stack) || stack.hasTag() || !stack.isStackable()
            || stack.isDamageableItem() || stack.getMaxStackSize()<2 || stack.getMaxStackSize()>64) return false;
        Item item=stack.getItem();
        var id=ForgeRegistries.ITEMS.getKey(item);
        if (id==null) return false;
        String ns=id.getNamespace(), path=id.getPath();
        if (ns.equals(MOD) && !LOCAL_SHARDS.contains(path)) return false;
        if (ns.equals("minecraft") && FORBIDDEN_VANILLA.contains(path)) return false;
        // This first adapter verifies ordinary Forge base items/blocks only. External custom
        // classes can carry state without an exposed tag, so merely tagging them never grants admission.
        if (!ns.equals("minecraft") && item.getClass()!=Item.class && item.getClass()!=BlockItem.class)
            return false;
        if (item instanceof SpawnEggItem || item instanceof BucketItem || item instanceof HangingEntityItem
            || item instanceof ArmorStandItem || item instanceof BoatItem || item instanceof MinecartItem
            || item instanceof EndCrystalItem || item instanceof FireworkRocketItem) return false;
        if (item instanceof BlockItem block && block.getBlock() instanceof EntityBlock) return false;
        if (stack.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent()
            || stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).isPresent()
            || stack.getCapability(ForgeCapabilities.ENERGY).isPresent()) return false;
        var caps=stack.save(new CompoundTag()).getCompound("ForgeCaps");
        return caps.isEmpty();
    }

    /** The vanilla bucket adapter is the only verified liquid sample intake and return path. */
    public static boolean fluidAllowed(FluidStack stack) {
        return stack!=null && !stack.isEmpty() && !stack.hasTag()
            && (stack.getFluid()==Fluids.WATER || stack.getFluid()==Fluids.LAVA);
    }
}
