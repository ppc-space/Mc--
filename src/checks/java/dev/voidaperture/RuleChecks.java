package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** No server, no EULA change, no mocks of successful game actions. Runs the actual rules and geometry. */
public final class RuleChecks {
    private static int cases;
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        cases++;
    }
    public static void main(String[] args) {
        int[] minimum = {3, 6, 8, 3};
        for (int i = 0; i < minimum.length; i++) {
            check(Rules.qualifies(i, minimum[i], 3), "exact");
            check(!Rules.qualifies(i, minimum[i] - 1, 4), "armor");
            check(!Rules.qualifies(i, minimum[i] + 1, 2.5f), "toughness");
        }
        int[] quotas = {6, 12, 18, 24};
        for (int i = 0; i < 4; i++) check(Rules.quota(i) == quotas[i], "quota");
        check(Rules.quota(4) == 0 && Rules.quota(-1) == 0, "invalid enchantment level");
        int hits = 0;
        for (int i = 0; i < 100; i++) for (int offset = 0; offset < 6; offset++) {
            int count = Rules.shards(Rules.Roll.RANDOM, i, offset);
            check(i < 80 ? count == offset + 5 : count == 0, "drop");
            if (count > 0) hits++;
        }
        check(hits == 480, "random distribution");
        check(Rules.shards(Rules.Roll.LOW, 99, 5) == 5, "low");
        check(Rules.shards(Rules.Roll.HIGH, 99, 0) == 10, "high");
        check(Rules.shards(Rules.Roll.HIT, 99, 0) == 8, "hit");
        check(Rules.shards(Rules.Roll.MISS, 0, 5) == 0, "miss");

        for (int available = 0; available <= 64; available++)
            for (int held = 0; held <= 64; held++)
                for (int sent = 0; sent <= 8; sent++) {
                    int accepted = Rules.accept(available, held, 64, sent);
                    check(accepted >= 0 && accepted <= available && sent + accepted <= 8 && held + accepted <= 64
                            && (held + accepted == 64 || accepted == available || sent + accepted == 8), "capacity");
                }
        int moved = Rules.accept(16, 0, 64, 0);
        check(moved == 8 && (16 - moved) + (moved - 3) == 13, "normal");
        check(Rules.accept(8, 61, 64, 0) == 3 && Rules.accept(5, 64, 64, 0) == 0, "partial & full");
        check(Rules.accept(1, 1, 1, 0) == 0, "unstackable");

        for (Direction face : Direction.Plane.HORIZONTAL) {
            Surface surface = new Surface(new BlockPos(-17, 68, 12), face);
            Vec3 forward = Vec3.atLowerCornerOf(face.getNormal());
            Vec3 right = forward.cross(new Vec3(0, 1, 0));
            Vec3 wall = Vec3.atBottomCenterOf(surface.pos()).add(forward.scale(.5));
            Vec3 before = wall.add(forward.scale(.7));
            Vec3 after = wall.add(forward.scale(.3));
            check(Gate.crossed(surface, before, after), "walk towards");
            check(!Gate.crossed(surface, after, before), "walk away");
            check(!Gate.crossed(surface, after, after), "stand still");
            check(!Gate.crossed(surface, before.add(right), after.add(right)), "outside opening");
            check(!Gate.crossed(surface, before.add(0, 2, 0), after.add(0, 2, 0)), "above opening");
        }
        System.out.println("V0 offline rules and geometry: " + cases + " checks passed");
    }
}
