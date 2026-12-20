package dev.voidaperture;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import static dev.voidaperture.VoidAperture.LOG;

/**
 * Only the server clock advances a route. Each medium has one direction, pause, effective
 * clock and latest accepted receipt regardless of the number of UI or automation handles.
 * Transfers are synchronous between native inventories that share one SavedData document.
 */
final class WormRoute {
    final UUID id;
    final Anchor first, second;
    final Lane items = new Lane(true), liquid = new Lane(false);
    boolean pending = true, runnable;
    long version;

    static final class Lane {
        boolean forward, paused;
        int ticks, last;
        long job;
        Lane(boolean forward) { this.forward = forward; }
        boolean due() {
            if (paused || ++ticks < 20) return false;
            ticks = 0;
            return true;
        }
        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putBoolean("Forward", forward);
            tag.putBoolean("Paused", paused);
            tag.putInt("Ticks", ticks);
            tag.putInt("LastAccepted", last);
            tag.putLong("Job", job);
            return tag;
        }
        void load(CompoundTag t, int cap) {
            forward = t.getBoolean("Forward");
            paused = t.getBoolean("Paused");
            ticks = t.getInt("Ticks");
            last = t.getInt("LastAccepted");
            job = t.getLong("Job");
            if (ticks < 0 || ticks >= 20 || last < 0 || last > cap || job < 0 || !save().equals(t))
                throw new IllegalStateException("Invalid cross-dimensional lane");
        }
    }

    WormRoute(UUID id, Anchor first, Anchor second) {
        if (first == second || !first.worm() || !second.worm() || first.peer != null || second.peer != null
                || first.natural() || second.natural()) throw new IllegalStateException("Invalid wormhole endpoints");
        this.id = id;
        this.first = first;
        this.second = second;
    }
    boolean stopped() { return pending || items.paused && liquid.paused; }
    void changed() {
        version++;
        first.revision++;
        second.revision++;
    }

    int itemLimit() { return WormTier.limit(first.tier(), second.tier()); }

    void advance(Relay.Flow flow) {
        if (!runnable || pending) return;
        if ((flow == null || flow.permits(false)) && items.due()) {
            var src = items.forward ? first : second;
            var dst = items.forward ? second : first;
            int n = Freight.move(src.buffer, dst.buffer, flow == null ? stack -> true : flow::accept, itemLimit());
            if (n > 0) receipt(items, n, "items");
        }
        if ((flow == null || flow.permits(true)) && liquid.due()) {
            var src = liquid.forward ? first : second;
            var dst = liquid.forward ? second : first;
            if (flow != null && !flow.accept(src.tank.contents())) return;
            int n = src.tank.transferTo(dst.tank, 1000, false);
            if (n > 0) receipt(liquid, n, "mB");
        }
    }
    private void receipt(Lane lane, int n, String unit) {
        lane.last = n;
        lane.job++;
        LOG.info("wormhole job={}:{}:{} v={} forward={} accepted={}", id, unit, lane.job, version, lane.forward, n);
    }
    CompoundTag save() {
        var t = new CompoundTag();
        t.putUUID("Id", id);
        t.putUUID("A", first.id);
        t.putUUID("B", second.id);
        t.putLong("Revision", version);
        t.putBoolean("Pending", pending);
        t.put("Items", items.save());
        t.put("Liquid", liquid.save());
        return t;
    }
    void load(CompoundTag t) {
        version = t.getLong("Revision");
        pending = t.getBoolean("Pending");
        items.load(t.getCompound("Items"), itemLimit());
        liquid.load(t.getCompound("Liquid"), 1000);
        if (version < 0 || !save().equals(t)) throw new IllegalStateException("Invalid wormhole route");
    }
}
