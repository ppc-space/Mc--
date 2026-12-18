package dev.voidaperture.orbit;

import java.util.Objects;
import java.util.function.Predicate;
import dev.voidaperture.MachineBoundary;
import dev.voidaperture.ProjectionClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Read-only probe with no absent-chunk loading. Must be used on the Forge server thread. */
public record OrbitForgeWorld(ServerLevel level,Block core,Block frame,Block focuser,Block beacon,
        Predicate<BlockPos> otherOrbitOrCoreClaim) implements OrbitShape.World {
    public OrbitForgeWorld {
        Objects.requireNonNull(level);
        Objects.requireNonNull(core); Objects.requireNonNull(frame);
        Objects.requireNonNull(focuser); Objects.requireNonNull(beacon);
        Objects.requireNonNull(otherOrbitOrCoreClaim);
        if(!level.getServer().isSameThread())throw new IllegalStateException("off-thread orbit check");
    }
    private static BlockPos pos(OrbitShape.Point p){return new BlockPos(p.x(),p.y(),p.z());}
    @Override public boolean legal(OrbitShape.Point p) {
        BlockPos b=pos(p);
        return level.isInWorldBounds(b)&&level.getWorldBorder().isWithinBounds(b)&&MachineBoundary.permits(level,b);
    }
    @Override public boolean loaded(OrbitShape.Point p){return level.getChunkSource().getChunkNow(p.x()>>4,p.z()>>4)!=null;}
    @Override public boolean foreign(OrbitShape.Point p){
        BlockPos b=pos(p);
        return ProjectionClaims.blockedWithoutOrbit(level,b)||otherOrbitOrCoreClaim.test(b);
    }
    @Override public boolean matches(OrbitShape.Point p,OrbitShape.Role expected,OrbitShape.Arm arm){
        var chunk=level.getChunkSource().getChunkNow(p.x()>>4,p.z()>>4);
        if(chunk==null)return false;
        var state=chunk.getBlockState(pos(p));
        return switch(expected){
            case CORE -> state.is(core);
            case FRAME -> state.is(frame);
            case FOCUSER,BEACON -> state.is(expected==OrbitShape.Role.FOCUSER?focuser:beacon)
                &&state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                &&state.getValue(BlockStateProperties.HORIZONTAL_FACING)==direction(arm);
            case CLEAR -> state.isAir()&&state.getFluidState().isEmpty();
        };
    }
    public static Direction direction(OrbitShape.Arm arm){
        return switch(arm){case E->Direction.EAST;case W->Direction.WEST;case N->Direction.NORTH;case S->Direction.SOUTH;};
    }
}
