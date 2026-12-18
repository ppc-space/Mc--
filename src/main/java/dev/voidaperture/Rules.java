package dev.voidaperture;

/** V0 balance values, not release defaults. */
final class Rules {
    static final int RANGE = 256, BATCH = 8, COOLDOWN = 40, WEAR = 32, HEALTH = 6;
    static final int HIT_PERCENT = 80;
    enum Roll { RANDOM, HIT, MISS, LOW, HIGH }
    static int shards(Roll mode, int percentile, int offset) {
        return switch (mode) {
            case HIT -> 8;
            case MISS -> 0;
            case LOW -> 5;
            case HIGH -> 10;
            case RANDOM -> percentile < HIT_PERCENT ? 5 + offset : 0;
        };
    }
    static int accept(int available, int held, int capacity, int sent) {
        return Math.max(0, Math.min(Math.min(available, capacity - held), BATCH - sent));
    }
    static int quota(int unbreaking) {
        return unbreaking >= 0 && unbreaking <= 3 ? 6 * (unbreaking + 1) : 0;
    }
    static boolean qualifies(int slot, int armor, float toughness) {
        return armor >= switch (slot) {
            case 0, 3 -> 3; // feet, head
            case 1 -> 6;
            case 2 -> 8;
            default -> throw new IllegalArgumentException("not an armor slot");
        } && toughness >= 3.0f;
    }
}
