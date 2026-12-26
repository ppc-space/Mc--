package dev.voidaperture.projection;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import static dev.voidaperture.projection.ProjectionPlan.*;

final class BasicProjector extends Block {
    enum Phase implements StringRepresentable {
        IDLE,EDITING,ACTIVE;
        public String getSerializedName(){return name().toLowerCase(java.util.Locale.ROOT);}
    }
    static final EnumProperty<Phase> PHASE=EnumProperty.create("phase",Phase.class);
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE=Block.box(1,0,1,15,9,15);
    BasicProjector(){
        super(Properties.of().sound(SoundType.METAL).strength(3.5F,3_600_000F).noOcclusion().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(PHASE,Phase.IDLE).setValue(FACING,Direction.NORTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING,PHASE);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){
        return dev.voidaperture.MachineBoundary.permits(c.getLevel(),c.getClickedPos()) ? defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite()) : null;
    }
    @Override public VoxelShape getShape(BlockState s,BlockGetter g,BlockPos p,CollisionContext c){return SHAPE;}
    @Override public void setPlacedBy(Level world,BlockPos pos,BlockState state,LivingEntity who,ItemStack stack){
        if(world instanceof ServerLevel l && who instanceof ServerPlayer p && !p.isSpectator())
            ProjectionData.get(l).create(l,pos,p);
    }
    @Override public InteractionResult use(BlockState state,Level world,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
        if(hand!=InteractionHand.MAIN_HAND || !actor.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(actor instanceof ServerPlayer p) {
            var plan=ProjectionBridge.open(p,pos);
            if(plan==null)ProjectionBridge.note(p,"确认建造权限、存档及距离");
            else if(!p.isShiftKeyDown())dev.voidaperture.R2.openGrid(p,pos);
            else if(plan.mode()==Mode.ACTIVE)ProjectionBridge.menu(p,pos,plan.id,plan.revision(),plan.mode()==Mode.ACTIVE?10:9);
            else p.openMenu(new SimpleMenuProvider((id,inv,ignored)->new ProjectionMenu(id,inv,p.serverLevel(),pos.immutable()),Component.literal("基础物质投影仪")));
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
    @Override public void onRemove(BlockState old,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!next.is(this) && level instanceof ServerLevel l){ProjectionData.get(l).detach(pos);dev.voidaperture.R2.forgetGrid(l,pos);}
        super.onRemove(old,level,pos,next,moving);
    }
}
