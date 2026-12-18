package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

record Surface(BlockPos pos, Direction face) {
    Surface { pos = pos.immutable(); }
    Surface upper() { return new Surface(pos.above(), face); }
    long chunk() { return ChunkPos.asLong(pos); }
    boolean loaded(ServerLevel level) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }
    boolean complete(ServerLevel level) {
        if (!MachineBoundary.permits(level,pos) || !loaded(level) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var state = level.getBlockState(pos);
        if (dev.voidaperture.projection.ProjectionRules.isImage(state)) return false;
        return state.isCollisionShapeFullBlock(level, pos) && state.getFluidState().isEmpty();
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
