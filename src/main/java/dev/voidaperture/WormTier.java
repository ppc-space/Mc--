package dev.voidaperture;

/** A tier is an endpoint property, never a second route or an additional inventory. */
enum WormTier {
    BASIC(9, 8), EXPANDED(18, 8), COLLECTOR(27, 32), WIDE(54, 128);
    static final boolean EXPERIMENTAL = Boolean.getBoolean("va.experimentalWormTiers");
    static final int MAX_SLOTS = 54;
    final int slots, batch;

    WormTier(int slots, int batch) { this.slots = slots; this.batch = batch; }
    static WormTier of(int slots) {
        for (var tier : values()) if (tier.slots == slots) return tier;
        throw new IllegalStateException("Invalid worm tier capacity: " + slots);
    }
    boolean bulk() { return ordinal() >= COLLECTOR.ordinal(); }
    WormTier next() {
        return switch (this) {
            case EXPANDED -> COLLECTOR;
            case COLLECTOR -> WIDE;
            default -> null;
        };
    }
    static int limit(WormTier first, WormTier second) { return Math.min(first.batch, second.batch); }
}
