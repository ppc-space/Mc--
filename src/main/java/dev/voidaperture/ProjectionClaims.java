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
    /** The recessed base of a warp station shares a face with its own mounted apertures. */
    public static boolean blockedForStationPart(ServerLevel level,BlockPos pos,BlockPos station){
        return OrbitMachine.claimed(level,pos)||blockedWithoutOrbit(level,pos,false,station,station!=null);
    }
    /** Local city construction still respects every physical claim, including mounted faces. */
    static boolean blockedForCity(ServerLevel level,BlockPos pos){
        return OrbitMachine.claimed(level,pos)||blockedWithoutOrbit(level,pos,false,null,true);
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
        return blockedWithoutOrbit(level,pos,ownSingularity,null,false);
    }
    private static boolean blockedWithoutOrbit(ServerLevel level,BlockPos pos,boolean ownSingularity,BlockPos station,boolean physical){
        var manager=ApertureManager.get(level);
        // A non-null station identifies its own shell in both the placement and repair scans.
        // Ordinary projections (including remote orders) still require machine transport.
        boolean localShell=physical && level.dimension()==dev.voidaperture.hollow.HollowGate.KEY;
        if((!localShell && !MachineBoundary.permits(level,pos)) || MachineBoundary.logisticsOccupied(level,pos)
                || !ownSingularity&&Singularity.claimed(level,pos) || CriticalRing.claimed(level,pos))return true;
        for(Direction face:Direction.values()){
            if(manager.at(new Surface(pos,face))!=null)return true;
            var neighbor=pos.relative(face);
            var a=manager.at(new Surface(neighbor,face.getOpposite()));
            if(a==null)continue;
            if(neighbor.equals(station)&&face.getAxis().isHorizontal()&&!a.natural()&&!a.worm()&&a.mode.freight())continue;
            return true;
        }
        return false;
    }
}
