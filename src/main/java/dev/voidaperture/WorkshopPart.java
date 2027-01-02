package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;

/** The collision solids match the boxes of the six open-frame models. */
final class WorkshopPart extends Block {
    private final VoxelShape shape;
    private static VoxelShape union(VoxelShape... pieces){
        VoxelShape result=Shapes.empty();
        for(var piece:pieces)result=Shapes.or(result,piece);
        return result;
    }
    WorkshopPart(FactoryPlan.Part kind){
        super(Properties.of().strength(3,8).sound(SoundType.METAL).noOcclusion()
            .lightLevel(s->switch(kind){case SEED,LENS->6;case COIL,DATA->3;default->0;}));
        shape=switch(kind){
            case BEAM -> union(
                box(0,0,0,16,2,16),
                box(0,14,0,16,16,16),
                box(1,2,1,4,14,4),
                box(1,2,12,4,14,15),
                box(12,2,1,15,14,4),
                box(12,2,12,15,14,15),
                box(5,2,5,11,14,11),
                box(0,7,0,16,9,16));
            case COIL -> union(
                box(0,0,0,16,2,16),
                box(0,14,0,16,16,16),
                box(3,2,3,13,14,13),
                box(1,3,1,15,5,15),
                box(1,6,1,15,8,15),
                box(1,9,1,15,11,15),
                box(1,12,1,15,14,15),
                box(2,8,2,14,9,14));
            case LENS -> union(
                box(0,0,0,16,2,16),
                box(0,14,0,16,16,16),
                box(1,2,1,4,14,4),
                box(1,2,12,4,14,15),
                box(12,2,1,15,14,4),
                box(12,2,12,15,14,15),
                box(4,3,4,12,13,12),
                box(5,4,3,11,12,13),
                box(3,4,5,13,12,11),
                box(6,6,2,10,10,14),
                box(2,6,6,14,10,10),
                box(3,2,3,13,3,13),
                box(3,13,3,13,14,13));
            case HEAT -> union(
                box(0,0,0,16,2,16),
                box(0,14,0,16,16,16),
                box(2,2,2,14,14,14),
                box(0,3,0,16,4,16),
                box(0,6,0,16,7,16),
                box(0,9,0,16,10,16),
                box(0,12,0,16,13,16),
                box(0,2,0,2,14,2),
                box(0,2,14,2,14,16),
                box(14,2,0,16,14,2),
                box(14,2,14,16,14,16));
            case DATA -> union(
                box(1,0,1,15,16,15),
                box(0,0,0,16,2,16),
                box(0,5,0,16,7,16),
                box(0,10,0,16,12,16),
                box(0,14,0,16,16,16),
                box(3,3,0,8,4,16),
                box(3,8,0,8,9,16),
                box(3,12,0,8,13,16),
                box(0,2,4,16,5,12),
                box(0,7,4,16,10,12),
                box(0,12,4,16,14,12));
            case SEED -> union(
                box(0,0,0,16,2,16),
                box(0,14,0,16,16,16),
                box(1,2,1,3,14,3),
                box(1,2,13,3,14,15),
                box(13,2,1,15,14,3),
                box(13,2,13,15,14,15),
                box(3,2,3,13,4,13),
                box(4,4,4,11,8,11),
                box(5,8,5,10,11,10),
                box(6,11,6,9,13,9),
                box(10,4,9,13,7,12),
                box(3,13,3,13,14,13));
            default -> throw new IllegalArgumentException(kind.name());
        };
    }
    @Override public VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        return shape;
    }
}
