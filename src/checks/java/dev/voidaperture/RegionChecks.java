package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;

/** Pure candidate and persisted tombstone tests. No simulation of a successful terrain search. */
public final class RegionChecks {
    private static int count;
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        count++;
    }
    private static void rejects(Runnable r, String label) {
        try { r.run(); } catch (IllegalStateException expected) { count++; return; }
        throw new AssertionError(label);
    }
    public static void main(String[] args) {
        for (long seed : new long[]{0L, -1L, 20261217L, Long.MIN_VALUE, Long.MAX_VALUE}) {
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                long key = ChunkPos.asLong(x, z);
                RegionPlan plan = RegionPlan.of(seed, key);
                check(plan.equals(RegionPlan.of(seed, key)), "determinism");
                check(new HashSet<>(plan.chunks()).size() == 18, "unique windows");
                check(plan.roll() >= 0 && plan.roll() < 100, "candidate roll");
                for (long chunk : plan.chunks()) check(RegionPlan.region(chunk) == key, "window stays in region");
            }
        }
        check(RegionPlan.region(ChunkPos.asLong(-1, -13)) == ChunkPos.asLong(-1, -2), "negative floor");
        for (int distance : new int[]{63, 64, 96, 97}) {
            var a = new Surface(BlockPos.ZERO, Direction.EAST);
            var b = new Surface(new BlockPos(distance, 0, 0), Direction.NORTH);
            check(RegionPlan.inRange(a,b) == (distance == 64 || distance == 96), "distance");
            check(!RegionPlan.inRange(a, new Surface(b.pos().above(100), Direction.NORTH)), "3D");
        }
        var ledger = new RegionLedger();
        ledger.density = 80;
        var order = new ArrayList<Integer>();
        for (int i = 0; i < 18; i++) order.add(1 << i);
        Collections.shuffle(order, new Random(34));
        long key = -11;
        var id = UUID.randomUUID();
        for (int i = 0; i < order.size(); i++) {
            var current = RegionLedger.read(ledger.save());
            rejects(() -> current.finish(key, id), "partial windows");
            check(ledger.observe(key, order.get(i)), "new chunk");
            check(!ledger.observe(key, order.get(i)), "no double count");
            ledger.observe(13, order.get(i));
        }
        ledger.finish(key, id);
        ledger.finish(13, null);
        var live = RegionLedger.read(ledger.save());
        live.validate(Map.of(id, key));
        rejects(() -> live.validate(Map.of()), "missing link");
        rejects(() -> live.finish(key, id), "duplicate");
        check(!live.observe(13, 4), "failed region skipped");
        live.retire(id);
        var spent = RegionLedger.read(live.save());
        spent.validate(Map.of());
        rejects(() -> spent.validate(Map.of(id, key)), "consumed link resurrection");
        rejects(() -> spent.finish(key, UUID.randomUUID()), "consumed region resurrection");
        check(!spent.observe(key, 1) && spent.at(key).link().equals(id), "persistent tombstone");
        var unreadable = spent.save();
        unreadable.putInt("Version", 99);
        rejects(() -> RegionLedger.read(unreadable), "future format");
        System.out.println("V1 offline candidate and NBT ledger: " + count + " checks passed");
    }
}
