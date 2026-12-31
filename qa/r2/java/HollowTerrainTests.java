package dev.voidaperture.hollow;

import dev.voidaperture.R2;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class HollowTerrainTests {
    private static boolean standing(ServerLevel level, BlockPos feet) {
        var floor = feet.below();
        return level.getBlockState(floor).isCollisionShapeFullBlock(level, floor)
                && level.getBlockState(floor).getFluidState().isEmpty()
                && level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above());
    }

    @GameTest(template="va_empty", timeoutTicks=300)
    public static void hollowWalkingRoutes(GameTestHelper h) {
        var level = h.getLevel().getServer().getLevel(HollowGate.KEY);
        var start = ShardGenerator.LAND;
        h.assertTrue(standing(level, start), "unsafe arrival " + start);
        h.assertTrue(level.getBlockState(ShardGenerator.EXIT).is(HollowContent.EXIT.get()), "missing return monument");
        h.assertTrue(level.getBlockState(ShardGenerator.FIRST).is(HollowContent.RELIC.get()), "missing first relic");
        h.assertTrue(level.getBlockState(ShardGenerator.WEST).is(R2.CACHE.get()), "missing western cache");
        var pending = new HashSet<>(List.of(ShardGenerator.EXIT, ShardGenerator.FIRST, ShardGenerator.WEST));
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        queue.add(start);
        seen.add(start);
        // Cardinal movement only. A one-block climb needs extra clearance on the lower side.
        while (!queue.isEmpty() && !pending.isEmpty()) {
            var p = queue.remove();
            for (var direction : Direction.Plane.HORIZONTAL) {
                var q = p.relative(direction);
                pending.remove(q);
                if (Math.abs(q.getX()-start.getX()) > 40 || q.getZ() < -40 || q.getZ() > 19) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    var next = q.above(dy);
                    if (seen.contains(next) || !standing(level, next)) continue;
                    if (dy != 0 && !level.isEmptyBlock((dy > 0 ? p : next).above(2))) continue;
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        h.assertTrue(pending.isEmpty(), "no walkable approach at target height " + pending);
        h.succeed();
    }

    @GameTest(template="va_empty", timeoutTicks=300)
    public static void hollowTerrainQueries(GameTestHelper h) {
        var level = h.getLevel().getServer().getLevel(HollowGate.KEY);
        var source = level.getChunkSource();
        var generator = source.getGenerator();
        var rng = source.randomState();
        // Include both sides of chunk boundaries, negative coordinates and an outer site.
        for (var p : List.of(ShardGenerator.LAND, ShardGenerator.EXIT, ShardGenerator.WEST,
                ShardGenerator.FIRST, ShardGenerator.FIRST.west(), ShardGenerator.WEST.west(),
                new BlockPos(15, 0, -1), new BlockPos(16, 0, -1), new BlockPos(8, 0, -16),
                ShardGenerator.siteAt(104, 8, rng))) {
            int x = p.getX(), z = p.getZ();
            var actual = level.getChunkAt(p);
            var column = generator.getBaseColumn(x, z, level, rng);
            for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
                var at = new BlockPos(x, y, z);
                var state = actual.getBlockState(at);
                if (!state.equals(column.getBlock(y)))
                    h.fail("column mismatch at " + at + " generated " + state + " queried " + column.getBlock(y));
            }
            for (var type : List.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR)) {
                int predicted = generator.getBaseHeight(x, z, type, level, rng);
                int measured = actual.getHeight(type, x & 15, z & 15) + 1;
                h.assertTrue(predicted == measured, type + " at " + p + " generated " + measured + " queried " + predicted);
            }
        }
        h.succeed();
    }
}
