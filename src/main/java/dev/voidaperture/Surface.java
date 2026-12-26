package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

record Surface(BlockPos pos, Direction face) {
    Surface { pos = pos.immutable(); }
    Surface upper() { return new Surface(pos.above(), face); }
    /** Front only. The segment stops at the player's first block hit, even when the wall is gone. */
    double naturalHit(Vec3 eye, Vec3 end) {
        Vec3 n = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 center = Vec3.atBottomCenterOf(pos).add(n.scale(.5));
        double from = eye.subtract(center).dot(n), to = end.subtract(center).dot(n);
        if (from <= 0 || to > 1e-6 || from <= to) return Double.POSITIVE_INFINITY;
        double t = from / (from - to);
        Vec3 hit = eye.lerp(end, t).subtract(center);
        return hit.y >= 0 && hit.y < 2 && Math.abs(hit.x * n.z - hit.z * n.x) < .5
                ? t : Double.POSITIVE_INFINITY;
    }
    long chunk() { return ChunkPos.asLong(pos); }
    boolean loaded(ServerLevel level) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }
    boolean complete(ServerLevel level) {
        return mountable(level,false);
    }
    boolean mountable(ServerLevel level,boolean portable) {
        if (!loaded(level) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var state = level.getBlockState(pos);
        if(!MachineBoundary.permits(level,pos)&&!(portable&&level.dimension()==dev.voidaperture.hollow.HollowGate.KEY
             &&(state.getBlock() instanceof R2Device.Housing||state.is(R2.IRON.get())||state.is(net.minecraft.world.level.block.Blocks.BARREL)||state.is(net.minecraft.world.level.block.Blocks.CHEST))))return false;
        if (dev.voidaperture.projection.ProjectionRules.isImage(state)) return false;
        return state.getFluidState().isEmpty() && (state.isCollisionShapeFullBlock(level, pos)
                || portable && state.is(net.minecraft.world.level.block.Blocks.CHEST));
    }
    static Surface aim(ServerPlayer player) {
        var hit = player.pick(Math.min(5, player.getBlockReach()), 1, false);
        if (hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
            var s = new Surface(b.getBlockPos(), b.getDirection());
            if (s.loaded(player.serverLevel()) && player.serverLevel().mayInteract(player, s.pos)) return s;
        }
        return null;
    }
}
