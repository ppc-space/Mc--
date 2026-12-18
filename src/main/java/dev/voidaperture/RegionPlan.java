package dev.voidaperture;

import java.util.List;
import java.util.ArrayList;
import java.util.SplittableRandom;
import net.minecraft.world.level.ChunkPos;

/** Seeded candidate windows, not portals. The keys are chunk coordinates, including negatives. */
record RegionPlan(long key, int roll, List<Long> chunks) {
    static final int SIZE = 12, SIDE = 3, HALF = SIDE * SIDE, ALL = (1 << (2 * HALF)) - 1;
    static long region(long chunk) {
        return ChunkPos.asLong(Math.floorDiv(ChunkPos.getX(chunk), SIZE), Math.floorDiv(ChunkPos.getZ(chunk), SIZE));
    }
    static RegionPlan of(long seed, long key) {
        int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
        var rng = new SplittableRandom(seed ^ (x * 0x9e3779b97f4a7c15L) ^ (z * 0xd1b54a32d192ed03L));
        boolean alongX = rng.nextBoolean();
        int x0 = x * SIZE + 1 + rng.nextInt(alongX ? 3 : 8);
        int z0 = z * SIZE + 1 + rng.nextInt(alongX ? 8 : 3);
        var chunks = new ArrayList<Long>(2 * HALF);
        for (int end = 0; end < 2; end++)
            for (int i = 0; i < HALF; i++) {
                int dx = i % SIDE + (alongX ? 5 * end : 0);
                int dz = i / SIDE + (alongX ? 0 : 5 * end);
                chunks.add(ChunkPos.asLong(x0 + dx, z0 + dz));
            }
        return new RegionPlan(key, rng.nextInt(100), List.copyOf(chunks));
    }
    static boolean inRange(Surface a, Surface b) {
        double squared = a.pos().distSqr(b.pos());
        return squared >= 64 * 64 && squared <= 96 * 96;
    }
}
