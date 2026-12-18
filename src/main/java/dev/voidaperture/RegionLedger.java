package dev.voidaperture;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** The manager serializes this ledger and both anchors in the SAME SavedData. Never prune spent IDs. */
final class RegionLedger {
    enum State { WAIT, SKIP, LIVE, SPENT }
    record Entry(int fresh, State state, UUID link) {
        Entry {
            if (fresh <= 0 || fresh > RegionPlan.ALL || state != State.WAIT && fresh != RegionPlan.ALL ||
                    (state == State.LIVE || state == State.SPENT) != (link != null))
                throw new IllegalStateException("Malformed candidate record");
        }
    }
    private final Map<Long, Entry> regions = new TreeMap<>();
    private final Map<UUID, Long> links = new HashMap<>();
    int density = -1;
    Entry at(long key) { return regions.get(key); }

    boolean observe(long key, int bit) {
        Entry prev = at(key);
        if (prev != null && (prev.state != State.WAIT || (prev.fresh & bit) != 0)) return false;
        regions.put(key, new Entry(bit | (prev == null ? 0 : prev.fresh), State.WAIT, null));
        return true;
    }
    void finish(long key, UUID id) {
        Entry prev = at(key);
        if (prev == null || prev.state != State.WAIT || prev.fresh != RegionPlan.ALL ||
                id != null && links.putIfAbsent(id, key) != null) throw new IllegalStateException("Duplicate candidate");
        regions.put(key, new Entry(prev.fresh, id == null ? State.SKIP : State.LIVE, id));
    }
    void retire(UUID link) {
        Long key = links.get(link);
        if (key == null) return; // Manual test pair
        regions.put(key, new Entry(RegionPlan.ALL, State.SPENT, link));
    }
    void validate(Map<UUID, Long> active) {
        links.forEach((link, key) -> {
            Long live = active.get(link);
            if (at(key).state == State.LIVE ? !key.equals(live) : live != null)
                throw new IllegalStateException("Candidate/link mismatch " + link);
        });
    }

    CompoundTag save() {
        CompoundTag out = new CompoundTag();
        out.putInt("Version", 1);
        out.putInt("AttemptPercent", density);
        ListTag list = new ListTag();
        regions.forEach((key, entry) -> {
            var tag = new CompoundTag();
            tag.putLong("Region", key);
            tag.putInt("Fresh", entry.fresh);
            tag.putString("State", entry.state.name());
            if (entry.link != null) tag.putUUID("Link", entry.link);
            list.add(tag);
        });
        out.put("Entries", list);
        return out;
    }
    static RegionLedger read(CompoundTag tag) {
        var out = new RegionLedger();
        out.density = tag.getInt("AttemptPercent");
        if (tag.getInt("Version") != 1 || out.density < -1 || out.density > 100)
            throw new IllegalStateException("Unsupported candidate configuration");
        for (Tag t : tag.getList("Entries", Tag.TAG_COMPOUND)) {
            var in = (CompoundTag) t;
            long key = in.getLong("Region");
            var entry = new Entry(in.getInt("Fresh"), State.valueOf(in.getString("State")),
                    in.hasUUID("Link") ? in.getUUID("Link") : null);
            if (out.density <= 0 || out.regions.put(key, entry) != null ||
                    entry.link != null && out.links.put(entry.link, key) != null)
                throw new IllegalStateException("Conflicting candidate records");
        }
        if (!out.save().equals(tag)) throw new IllegalStateException("Lossy candidate ledger");
        return out;
    }
}
