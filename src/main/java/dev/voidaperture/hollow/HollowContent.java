package dev.voidaperture.hollow;

import dev.voidaperture.VoidAperture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.ForgeRegistries;

/** Worldgen-only sites: no BlockItem, loot table, inventory or automation capability. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID, bus=Mod.EventBusSubscriber.Bus.MOD)
public final class HollowContent {
    private HollowContent() {}
    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(VoidAperture.ID, path);
    }
    static final RegistryObject<Block> EXIT = RegistryObject.create(id("hollow_exit"), ForgeRegistries.BLOCKS);
    static final RegistryObject<Block> RELIC = RegistryObject.create(id("hollow_relic"), ForgeRegistries.BLOCKS);
    static final RegistryObject<Item> MATTER = RegistryObject.create(id("terminal_spatial_matter"), ForgeRegistries.ITEMS);
    @SubscribeEvent public static void register(RegisterEvent e) {
        e.register(Registries.BLOCK, EXIT.getId(), () -> new Site(true));
        e.register(Registries.BLOCK, RELIC.getId(), () -> new Site(false));
        e.register(Registries.ITEM, MATTER.getId(), () -> new Item(new Item.Properties().stacksTo(1)));
        e.register(Registries.CHUNK_GENERATOR, id("shards"), () -> ShardGenerator.CODEC);
    }

    private static final class Site extends Block {
        private final boolean exit;
        Site(boolean exit) {
            super(Properties.of().strength(exit?-1:50, exit?3600000:1200).requiresCorrectToolForDrops().noLootTable().lightLevel(s -> 13)
                  .pushReaction(PushReaction.BLOCK).sound(SoundType.AMETHYST));
            this.exit = exit;
        }
        @Override public void playerDestroy(Level w,Player p,BlockPos pos,BlockState state,net.minecraft.world.level.block.entity.BlockEntity be,net.minecraft.world.item.ItemStack tool){
            super.playerDestroy(w,p,pos,state,be,tool);
            if(!w.isClientSide&&!exit)popResource(w,pos,new net.minecraft.world.item.ItemStack(dev.voidaperture.R2.BROKEN.get()));
        }
        @Override public InteractionResult use(BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!level.isClientSide && hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) {
                var result = exit ? HollowGate.leave(sp, pos) : HollowGate.discover(sp, pos);
                sp.displayClientMessage(Component.translatable(result.key()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
