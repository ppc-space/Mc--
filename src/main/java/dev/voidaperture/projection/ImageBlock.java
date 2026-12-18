package dev.voidaperture.projection;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import static dev.voidaperture.projection.ProjectionPlan.*;

/** No item, loot table, block entity, actual furnace/door behavior or capability. */
final class ImageBlock extends Block {
    enum Look implements StringRepresentable {
        STONE,DOOR_BASE,DOOR_TOP,BARREL,FURNACE,BED_FOOT,BED_HEAD;
        public String getSerializedName(){return name().toLowerCase(java.util.Locale.ROOT);}
    }
    static final EnumProperty<Look> LOOK=EnumProperty.create("look",Look.class);
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty ACTIVE=BooleanProperty.create("active");
    static final BooleanProperty OPEN=BlockStateProperties.OPEN;
    ImageBlock(){
        super(Properties.of().strength(-1,3_600_000F).pushReaction(PushReaction.BLOCK).noLootTable().noOcclusion()
                .isRedstoneConductor((s,g,p)->false).isSuffocating((s,g,p)->false).isViewBlocking((s,g,p)->false));
        registerDefaultState(defaultBlockState().setValue(ACTIVE,false).setValue(OPEN,false).setValue(FACING,Direction.NORTH).setValue(LOOK,Look.STONE));
    }
    static BlockState image(Group g,Cell c,boolean active,boolean open){
        var dir=Direction.valueOf(g.facing.name());
        Look look=switch(g.kind){
            case DOOR -> g.base.equals(c)?Look.DOOR_BASE:Look.DOOR_TOP;
            case BED -> g.base.equals(c)?Look.BED_FOOT:Look.BED_HEAD;
            default -> Look.valueOf(g.kind.name());
        };
        return ProjectionModule.IMAGE.get().defaultBlockState().setValue(LOOK,look).setValue(ACTIVE,active)
                .setValue(OPEN,open).setValue(FACING,dir);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(LOOK,ACTIVE,OPEN,FACING);}
    @Override public VoxelShape getCollisionShape(BlockState s,BlockGetter g,BlockPos p,CollisionContext c){
        return !s.getValue(ACTIVE)?Shapes.empty():getShape(s,g,p,c);
    }
    @Override public VoxelShape getShape(BlockState s,BlockGetter g,BlockPos p,CollisionContext c){
        return switch(s.getValue(LOOK)){
            case DOOR_BASE,DOOR_TOP -> switch(s.getValue(OPEN)?s.getValue(FACING).getClockWise():s.getValue(FACING)){
                case NORTH -> Block.box(0,0,0,16,16,3);
                case WEST -> Block.box(0,0,0,3,16,16);
                case SOUTH -> Block.box(0,0,13,16,16,16);
                default -> Block.box(13,0,0,16,16,16);
            };
            case BED_HEAD,BED_FOOT -> Block.box(0,0,0,16,9,16);
            default -> Shapes.block();
        };
    }
    @Override public ItemStack getCloneItemStack(BlockGetter g,BlockPos pos,BlockState s){return ItemStack.EMPTY;}
    @Override public boolean canEntityDestroy(BlockState state,BlockGetter level,BlockPos pos,net.minecraft.world.entity.Entity entity){return false;}
    @Override public InteractionResult use(BlockState s,Level world,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
        if(hand==InteractionHand.MAIN_HAND && actor instanceof ServerPlayer sp)ProjectionBridge.useImage(sp,pos);
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
