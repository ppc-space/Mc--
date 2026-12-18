package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Prevent replacing the air a face depends on. No level reads, callbacks or chunk loads. */
public final class ProjectionClaims {
    private ProjectionClaims(){}
    public static boolean blocked(ServerLevel level, BlockPos pos){
        return OrbitMachine.claimed(level,pos) || blockedWithoutOrbit(level,pos);
    }
    /** For Orbit's audit only: the caller separately rejects foreign Orbit claims, retaining its own hub. */
    public static boolean blockedWithoutOrbit(ServerLevel level,BlockPos pos){
        return blockedWithoutOrbit(level,pos,false);
    }
    /** A read-only blueprint on its own fitted Singularity ledger ignores only that exact claim. */
    static boolean blockedExceptOwnSingularity(ServerLevel level,BlockPos pos,boolean ownClaim){
        return OrbitMachine.claimed(level,pos)||blockedWithoutOrbit(level,pos,ownClaim);
    }
    private static boolean blockedWithoutOrbit(ServerLevel level,BlockPos pos,boolean ownSingularity){
        var manager=ApertureManager.get(level);
        if(manager.locked() || MachineBoundary.logisticsClaim(level,pos)
                || !ownSingularity&&Singularity.claimed(level,pos) || CriticalRing.claimed(level,pos))return true;
        for(Direction face:Direction.values())
            if(manager.at(new Surface(pos,face))!=null || manager.at(new Surface(pos.relative(face),face.getOpposite()))!=null)
                return true;
        return false;
    }
}
