package dev.voidaperture.orbitprint;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;

@Mod.EventBusSubscriber(modid=OrbitPrint.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class OrbitPrint {
    public static final String ID="void_aperture";
    public static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(ID,path);}
    static Block core,part,console;
    public static Item printerItem(){return core.asItem();}
    public static boolean isConsole(BlockState state){return console!=null&&state.is(console);}
    static net.minecraft.world.inventory.MenuType<PrintMenu> panel;
    static BlockEntityType<Printer> printerType;
    static BlockEntityType<Member> memberType;

    @SubscribeEvent public static void register(RegisterEvent event){
        event.register(ForgeRegistries.Keys.MENU_TYPES,id("orbit_printer_panel"),
            ()->panel=new net.minecraft.world.inventory.MenuType<>(PrintMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
        event.register(ForgeRegistries.Keys.BLOCKS,id("orbit_printer_core"),()->core=new Core());
        event.register(ForgeRegistries.Keys.BLOCKS,id("orbit_printed_shell"),()->part=new Shell());
        event.register(ForgeRegistries.Keys.BLOCKS,id("orbit_command"),()->console=new Console());
        event.register(ForgeRegistries.Keys.ITEMS,id("orbit_printer_core"),
            ()->new BlockItem(core,new Item.Properties().stacksTo(1)){
                @Override public Component getName(ItemStack stack){return dev.voidaperture.OrbitMachine.portableOrbitCore(stack)?
                    Component.literal("穹轨打印核心（已封存授权）"):core.getName();}
                @Override public InteractionResult place(net.minecraft.world.item.context.BlockPlaceContext ctx){
                    return dev.voidaperture.OrbitMachine.portableOrbitCore(ctx.getItemInHand())?InteractionResult.FAIL:super.place(ctx);
                }
            });
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES,id("orbit_printer_core"),
            ()->printerType=BlockEntityType.Builder.of(Printer::new,core).build(null));
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES,id("orbit_printed_shell"),
            ()->memberType=BlockEntityType.Builder.of(Member::new,part,console).build(null));
    }
    @SubscribeEvent public static void tab(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)event.accept(core);
    }
    static class Core extends Block implements EntityBlock {
        @Override public MutableComponent getName(){return Component.translatableWithFallback(getDescriptionId(),"穹轨打印核心");}
        Core(){super(Properties.of().lightLevel(s->11).strength(4,12).pushReaction(PushReaction.BLOCK));}
        @Override public java.util.List<ItemStack> getDrops(BlockState s,net.minecraft.world.level.storage.loot.LootParams.Builder builder){
            var be=builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
            return be instanceof Printer p&&p.isWarp()?java.util.List.of():super.getDrops(s,builder);
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Printer(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
            if(l.isClientSide||type!=printerType)return null;
            return (w,pos,state,be)->((Printer)be).step((ServerLevel)w);
        }
        @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity e,ItemStack stack){
            super.setPlacedBy(w,p,s,e,stack);
            if(!w.isClientSide&&e instanceof Player player&&w.getBlockEntity(p) instanceof Printer pr){
                pr.turns=switch(player.getDirection()){case EAST->1;case SOUTH->2;case WEST->3;default->0;};
                pr.claim(player);
                w.sendBlockUpdated(p,s,s,Block.UPDATE_CLIENTS);
            }
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player player,InteractionHand h,BlockHitResult hit){
            if(h!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(!w.isClientSide&&w.getBlockEntity(p) instanceof Printer pr){
                if(pr.isWarp()&&player instanceof net.minecraft.server.level.ServerPlayer sp)WarpSurvival.recover(pr,sp);
                else PrintMenu.open(player,pr);
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override public void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving){
            if(!next.is(this)&&!w.isClientSide&&w.getBlockEntity(p) instanceof Printer pr)pr.release();
            super.onRemove(s,w,p,next,moving);
        }
    }
    static final net.minecraft.world.level.block.state.properties.IntegerProperty SKIN=
        net.minecraft.world.level.block.state.properties.IntegerProperty.create("skin",0,15);
    static BlockState surface(int i,int turns,boolean formed){
        if(i==Blueprint.CONSOLE)return console.defaultBlockState().setValue(SKIN,formed?15:0);
        return part.defaultBlockState().setValue(SKIN,Blueprint.skin(i,turns,formed));
    }
    static final class Console extends Shell {
        @Override public MutableComponent getName(){return Component.translatableWithFallback(getDescriptionId(),"穹轨主控器");}
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(s.getValue(SKIN)==0)return super.use(s,w,pos,player,hand,hit);
            if(w instanceof ServerLevel level&&player instanceof net.minecraft.server.level.ServerPlayer sp)
                dev.voidaperture.OrbitMachine.openCommand(level,sp,pos);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
    static class Shell extends Block implements EntityBlock {
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(SKIN);}
        @Override public MutableComponent getName(){return Component.translatableWithFallback(getDescriptionId(),"穹轨打印构件");}
        Shell(){super(Properties.of().strength(2,8).lightLevel(s->switch(s.getValue(SKIN)){case 11->5;case 13->8;case 14,15->14;default->0;}).noLootTable().pushReaction(PushReaction.BLOCK));}
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Member(p,s);}
        @Override public ItemStack getCloneItemStack(net.minecraft.world.level.BlockGetter g,BlockPos p,BlockState s){
            return g.getBlockEntity(p) instanceof Member m?m.pick():ItemStack.EMPTY;
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player player,InteractionHand h,BlockHitResult hit){
            if(h!=InteractionHand.MAIN_HAND||!player.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(!w.isClientSide&&w.getBlockEntity(p) instanceof Member m)m.open(player);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override public void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving){
            if(!next.is(this)&&!w.isClientSide&&w.getBlockEntity(p) instanceof Member m)m.removed();
            super.onRemove(s,w,p,next,moving);
        }
        @Override public void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random){
            if(w.getBlockEntity(p) instanceof Member m)m.checkParent();
        }
    }
}
