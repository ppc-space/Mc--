package dev.voidaperture.orbit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** Per-dimension arbitration of the four Orbit work seats. It grants turns, not production
 * authority: the caller must recheck the live arm and return true only after real work. */
public final class OrbitSeatRotation<O,S> {
    private static final int SEATS = 4;
    private static final int ARMS = 4;

    @FunctionalInterface public interface Attempt<S> {
        boolean advance(S station, int arm);
    }

    private static final class Station<S> {
        final S key;
        int nextArm, tried;
        Station(S key) { this.key = key; }

        boolean tryOne(Attempt<S> step) {
            for (int i = 0; i < ARMS; i++) {
                int arm = (nextArm + i) % ARMS;
                int bit = 1 << arm;
                if ((tried & bit) != 0) continue;
                tried |= bit;
                if (step.advance(key, arm)) {
                    nextArm = (arm + 1) % ARMS;
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Owner<O,S> {
        final O key;
        final List<Station<S>> stations = new ArrayList<>();
        int nextStation;
        Owner(O key) { this.key = key; }

        boolean tryOne(Attempt<S> step) {
            int n = stations.size(), index = nextStation;
            for (int i = 0; i < n; i++) {
                if (stations.get(index).tryOne(step)) {
                    nextStation = (index + 1) % n;
                    return true;
                }
                index = (index + 1) % n;
            }
            return false;
        }
    }

    private List<Owner<O,S>> owners = List.of();
    private int nextOwner;

    /** Register the currently installed stations in stable order. Preserve the identity of the
     * next claimant where possible so adding a station doesn't continually reset the queue. */
    public void setRoster(Collection<S> roster, Function<? super S, ? extends O> ownerOf) {
        O nextKey = owners.isEmpty() ? null : owners.get(nextOwner).key;
        Map<O,S> nextStations = new HashMap<>();
        Map<S,Station<S>> oldStations = new HashMap<>();
        for (var owner : owners) {
            nextStations.put(owner.key, owner.stations.get(owner.nextStation).key);
            for (var station : owner.stations) oldStations.put(station.key, station);
        }
        var byOwner = new LinkedHashMap<O,Owner<O,S>>();
        for (S key : roster) {
            var owner = byOwner.computeIfAbsent(Objects.requireNonNull(ownerOf.apply(key)), Owner::new);
            if (key.equals(nextStations.get(owner.key))) owner.nextStation = owner.stations.size();
            var existing = oldStations.get(key);
            owner.stations.add(existing != null ? existing : new Station<>(key));
        }
        owners = List.copyOf(byOwner.values());
        nextOwner = 0;
        for (int i = 0; i < owners.size(); i++) {
            if (owners.get(i).key.equals(nextKey)) { nextOwner = i; break; }
        }
    }

    /** Once per game tick. A blocked candidate consumes no seat and is not retried this tick.
     * Each success rotates all three levels; a complete unsuccessful pass stops the scan. */
    public void run(Attempt<S> step) {
        int n = owners.size();
        if (n == 0) return;
        for (var owner : owners) for (var station : owner.stations) station.tried = 0;
        int seats = 0, misses = 0, index = nextOwner;
        while (seats < SEATS && misses < n) {
            var owner = owners.get(index);
            index = (index + 1) % n;
            if (owner.tryOne(step)) {
                nextOwner = index;
                misses = 0;
                seats++;
            } else misses++;
        }
    }
}
