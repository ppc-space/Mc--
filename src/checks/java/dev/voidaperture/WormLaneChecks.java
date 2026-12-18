package dev.voidaperture;

import java.util.Random;
import net.minecraft.nbt.CompoundTag;

/** No worlds or player fixtures. Clock and receipt data pass through the production codec. */
public final class WormLaneChecks {
    private static int checks;
    private static void require(boolean yes) {
        checks++;
        if (!yes) throw new AssertionError("Wormhole clock assertion " + checks);
    }
    private static void rejects(CompoundTag tag, int cap) {
        try {
            new WormRoute.Lane(false).load(tag,cap);
            throw new AssertionError("Accepted malformed lane");
        } catch (IllegalStateException expected) {
            checks++;
        }
    }
    private static void lane(int cap, long seed) {
        var rng = new Random(seed);
        var clock = new WormRoute.Lane(true);
        int elapsed = 0;
        long jobs = 0, transferred = 0;
        for (int n = 0; n < 7500; n++) {
            boolean runnable = rng.nextInt(4) != 0;
            if (rng.nextInt(9) == 0) clock.paused = !clock.paused;
            if (clock.paused && rng.nextInt(6) == 0) clock.forward = !clock.forward;
            boolean active = runnable && !clock.paused;
            if (active) elapsed++;
            boolean due = runnable && clock.due();
            require(due == (active && elapsed % 20 == 0));
            if (due) {
                int accepted = rng.nextInt(cap + 1);
                if (accepted > 0) {
                    clock.job++;
                    clock.last = accepted;
                    jobs++;
                    transferred += accepted;
                }
            }
            require(clock.ticks == elapsed % 20 && clock.job == jobs);
            require(transferred <= (long)(elapsed / 20) * cap);
            if (n % 21 == 0) {
                var before = clock.save();
                clock = new WormRoute.Lane(false);
                clock.load(before,cap);
                require(before.equals(clock.save()));
            }
        }
        var malformed = clock.save();
        malformed.putInt("Ticks",20);
        rejects(malformed,cap);
        malformed = clock.save();
        malformed.putLong("Job",-1);
        rejects(malformed,cap);
        malformed = clock.save();
        malformed.putInt("LastAccepted",cap + 1);
        rejects(malformed,cap);
        malformed = clock.save();
        malformed.remove("Paused");
        rejects(malformed,cap);
        malformed = clock.save();
        malformed.putBoolean("Extra",true);
        rejects(malformed,cap);
        // No rollover when the consumer accepts nothing in the first window.
        clock = new WormRoute.Lane(true);
        for (int n = 1; n <= 60; n++) require(clock.due() == (n % 20 == 0));
    }
    public static void main(String[] args) {
        lane(Rules.BATCH,0x766f6964L);
        lane(1000,0x61706572L);
        System.out.println("V2 lane clocks, limits, receipts and strict NBT: " + checks + " checks passed");
    }
}
