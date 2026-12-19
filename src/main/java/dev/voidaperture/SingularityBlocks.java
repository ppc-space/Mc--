package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.Locale;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;
import static dev.voidaperture.WarehouseBlocks.FACING;

final class SingularityBlocks {
    enum Phase implements StringRepresentable {
        IDLE, CALCULATING, GATE, WHITE;
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
    }
    static final EnumProperty<Phase> PHASE=EnumProperty.create("phase",Phase.class);
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,VoidAperture.ID);
    static final RegistryObject<Block> CORE=BLOCKS.register("singularity_core",Core::new);
    static final RegistryObject<Block> LENS=BLOCKS.register("focusing_lens",Lens::new);
    static final RegistryObject<Item> PART=VoidAperture.ITEMS.register("assimilation_component",()->new Item(new Item.Properties()));
    static final RegistryObject<Item> KIT=VoidAperture.ITEMS.register("singularity_core",()->new BlockItem(CORE.get(),new Item.Properties().stacksTo(1)));
    static final RegistryObject<Item> MIRROR=VoidAperture.ITEMS.register("focusing_lens",()->new BlockItem(LENS.get(),new Item.Properties()));
    static final ForgeConfigSpec.IntValue DURATION, PERIOD;
    static final ForgeConfigSpec.BooleanValue ENTRY, PRODUCTION;
    static final ForgeConfigSpec SPEC;
    static {
        var b=new ForgeConfigSpec.Builder();
        DURATION=b.comment("Initial computation, effective ticks. Fixed per core when first started.").defineInRange("calculationTicks",200,1,72000);
        PERIOD=b.comment("White mode ticks per item.").defineInRange("whiteTicks",20,1,72000);
        ENTRY=b.define("enableGate",true);
        PRODUCTION=b.define("enableWhite",true);
        SPEC=b.build();
    }
    static void register(IEventBus bus,FMLJavaModLoadingContext ctx){
        BLOCKS.register(bus);
        ctx.registerConfig(net.minecraftforge.fml.config.ModConfig.Type.SERVER,SPEC,"void-aperture-singularity.toml");
        HollowGate.bindController(Singularity::permits);
    }
    private static class Lens extends Block {
        Lens(){super(Properties.of().sound(SoundType.GLASS).strength(2.5F,8).noOcclusion().pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            return defaultBlockState().setValue(FACING,c.getHorizontalDirection());
        }
        @Override public InteractionResult use(BlockState s,Level l,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND||!actor.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(actor instanceof ServerPlayer p && !p.isSpectator() && p.mayBuild() && p.serverLevel().mayInteract(p,pos)){
                var w=p.serverLevel();
                if(Singularity.claimed(w,pos))Gate.note(p,"镜片已绑定 · "+s.getValue(FACING).getName());
                else DeviceOptions.open(p,pos,"聚焦镜",net.minecraft.network.chat.Component.literal("选择未绑定镜片的朝向。当前朝向  "+s.getValue(FACING).getName()),
                    id->{if(w.getBlockState(pos)==s&&!Singularity.claimed(w,pos)&&MachineBoundary.permits(w,pos))
                        w.setBlock(pos,s.setValue(FACING,Singularity.DIR[id]),Block.UPDATE_CLIENTS);},"北","东","南","西");
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override public void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){
            if(!next.is(this)&&l instanceof ServerLevel w)Singularity.removed(w,p);
            super.onRemove(s,l,p,next,moving);
        }
    }
    private static final class Core extends Block {
        Core(){
            super(Properties.of().sound(SoundType.METAL).strength(4,3_600_000).pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(PHASE,Phase.IDLE));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,PHASE);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            if(!HollowGate.permitsMachine(c.getLevel(),c.getClickedPos()))return null;
            return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());
        }
        @Override public void setPlacedBy(Level l,BlockPos pos,BlockState state,LivingEntity placer,ItemStack item){
            if(l instanceof ServerLevel w && placer instanceof ServerPlayer p && !p.isSpectator())
                Singularity.get(w).placed(w,pos,state.getValue(FACING),p);
        }
        @Override public InteractionResult use(BlockState s,Level l,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(actor instanceof ServerPlayer p){
                if(hit.getDirection()==s.getValue(FACING)&&dev.voidaperture.orbitprint.WarpConstruction.interact(p,pos))return InteractionResult.CONSUME;
                var logic=Singularity.get(p.serverLevel());
                if(!p.isShiftKeyDown() && p.getMainHandItem().isEmpty() && hit.getDirection()==s.getValue(FACING))
                    logic.openPanel(p,pos);
                else logic.use(p,pos);
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override public void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){
            if(!next.is(this)&&l instanceof ServerLevel w){
                BuildPrinter.coreRemoved(w,p,BuildPrinter.Kind.SINGULARITY);
                Singularity.removed(w,p);
            }
            super.onRemove(s,l,p,next,moving);
        }
        @Override public boolean canEntityDestroy(BlockState state,BlockGetter level,BlockPos pos,net.minecraft.world.entity.Entity entity){return false;}
    }
}
