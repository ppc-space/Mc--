package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server thread only. ChunkEvent.Load can precede FULL: record facts there, never query terrain there.
 * A fixed window (not arrival order) determines which surfaces compete for this region's one pair.
 */
final class NaturalPairs {
    static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.IntValue ATTEMPT_PERCENT;
    static {
        var builder = new ForgeConfigSpec.Builder();
        ATTEMPT_PERCENT = builder.comment("Experimental candidate region chance. Frozen on first generation for this save.")
                .defineInRange("naturalAttemptPercent", 80, 0, 100);
        SPEC = builder.build();
    }
    RegionLedger ledger = new RegionLedger();
    private final Map<Long, Integer> loaded = new HashMap<>();
    private final LinkedHashMap<Long, Survey> queue = new LinkedHashMap<>();

    void chunk(ServerLevel level, ApertureManager data, long key, boolean load, boolean fresh) {
        if (data.locked()) return;
        long region = RegionPlan.region(key);
        var entry = ledger.at(region);
        if (entry != null && entry.state() != RegionLedger.State.WAIT) return;
        if (!fresh && entry == null) return;
        var plan = RegionPlan.of(level.getSeed(), region);
        int i = plan.chunks().indexOf(key);
        if (i < 0) return;
        if (ledger.density < 0) {
            ledger.density = ATTEMPT_PERCENT.get();
            data.setDirty();
        }
        if (plan.roll() >= ledger.density) return;
        int bit = 1 << i;
        if (!load) {
            loaded.computeIfPresent(region, (k, mask) -> (mask & ~bit) == 0 ? null : mask & ~bit);
            queue.remove(region);
            return;
        }
        if (fresh && ledger.observe(region, bit)) data.setDirty();
        if ((ledger.at(region).fresh() & bit) == 0) return; // No retrofitting previously inhabited worlds.
        if (loaded.merge(region, bit, (a, b) -> a | b) == RegionPlan.ALL)
            queue.computeIfAbsent(region, k -> new Survey(plan));
    }

    void tick(ServerLevel level, ApertureManager data) {
        if (data.locked() || queue.isEmpty()) return;
        var it = queue.values().iterator();
        Survey task = it.next();
        it.remove();
        // No tickets or synchronous getChunk. Wait for every planned chunk to really be present.
        if (!task.ready(level) || !task.step(level, data)) {
            queue.put(task.plan.key(), task);
            return;
        }
        loaded.remove(task.plan.key());
        data.setDirty();
    }
    private record Candidate(Surface wall, int score) {}
    private final class Survey {
        final RegionPlan plan;
        final List<Candidate> first = new ArrayList<>(), second = new ArrayList<>();
        int scanned;
        Survey(RegionPlan plan) { this.plan = plan; }

        LevelChunk chunkAt(ServerLevel level, int i) {
            long key = plan.chunks().get(i);
            return level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
        }
        boolean ready(ServerLevel level) {
            for (int i = 0; i < plan.chunks().size(); i++) if (chunkAt(level, i) == null) return false;
            return true;
        }

        boolean step(ServerLevel level, ApertureManager data) {
            // At most one chunk per overworld tick; retain at most two surfaces per chunk.
            scan(level, data, chunkAt(level, scanned), scanned < RegionPlan.HALF ? first : second);
            if (++scanned < plan.chunks().size()) return false;
            Surface a = null, b = null;
            int best = -1;
            for (Candidate left : first) for (Candidate right : second) {
                int score = left.score + right.score;
                if (score > best && RegionPlan.inRange(left.wall, right.wall)) {
                    a = left.wall;
                    b = right.wall;
                    best = score;
                }
            }
            if (a == null || !eligible(level, data, a) || !eligible(level, data, b)) {
                ledger.finish(plan.key(), null);
                VoidAperture.LOG.debug("natural skipped region={}", new ChunkPos(plan.key()));
                return true;
            }
            var start = Anchor.create(level, a, null, Rules.Roll.RANDOM);
            var end = Anchor.create(level, b, null, Rules.Roll.RANDOM);
            data.add(start);
            data.add(end);
            data.connect(start, end);
            ledger.finish(plan.key(), start.link);
            VoidAperture.LOG.info("natural pair={} region={} distance={} trial={}%", start.link,
                    new ChunkPos(plan.key()), Math.sqrt(a.pos().distSqr(b.pos())), ledger.density);
            return true;
        }
    }
    private static int weight(BlockState block) {
        if (block.is(BlockTags.BASE_STONE_OVERWORLD) || block.is(Blocks.SANDSTONE)
                || block.is(Blocks.RED_SANDSTONE) || block.is(Blocks.TERRACOTTA)) return 2;
        return block.is(Blocks.DIRT) || block.is(Blocks.GRASS_BLOCK) || block.is(Blocks.COARSE_DIRT)
                || block.is(Blocks.PODZOL) ? 1 : 0;
    }
    private static boolean eligible(ServerLevel level, ApertureManager data, Surface s) {
        return s.loaded(level) && weight(level.getBlockState(s.pos())) > 0 &&
                weight(level.getBlockState(s.pos().above())) > 0 && Gate.usable(level, data, s);
    }

    private static void scan(ServerLevel level, ApertureManager data, LevelChunk chunk, List<Candidate> out) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        Candidate best = null, next = null;
        // Two-block margin keeps all reads, landing cells and host checks inside this very chunk.
        for (int x = x0 + 2; x <= x0 + 13; x++) for (int z = z0 + 2; z <= z0 + 13; z++) {
            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + d.getStepX(), z + d.getStepZ()) + 1;
                if (top < y + 1 || y <= level.getMinBuildHeight() || y + 1 >= level.getMaxBuildHeight()) continue;
                var pos = new BlockPos(x, y, z);
                int lower = weight(chunk.getBlockState(pos)), upper = weight(chunk.getBlockState(pos.above()));
                if (lower == 0 || upper == 0) continue;
                int score = (lower + upper) * 16 + Math.min(15, top - y);
                if (next != null && score <= next.score) continue;
                var wall = new Surface(pos, d);
                if (!Gate.usable(level, data, wall)) continue;
                Candidate found = new Candidate(wall, score);
                if (best == null || best.score < score) { next = best; best = found; }
                else next = found;
            }
        }
        if (best != null) out.add(best);
        if (next != null) out.add(next);
    }
}
