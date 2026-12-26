package dev.voidaperture;

import java.util.*;
import java.nio.file.Files;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import static dev.voidaperture.VoidAperture.LOG;

/** One per ServerLevel; maps, inventory and link commits are only touched on the server thread. */
final class ApertureManager extends SavedData {
    static final String FILE = "void_aperture_v0";
    private final Map<UUID, Anchor> byId = new HashMap<>();
    private final Map<Surface, Anchor> faces = new HashMap<>();
    private final Map<Long, Set<Anchor>> chunks = new HashMap<>();
    private final Set<Long> active = new HashSet<>();
    final Map<UUID, Anchor> recovery = new HashMap<>();
    final Map<UUID, UUID> selected = new HashMap<>();
    final Map<UUID, Surface> samples = new HashMap<>();
    final NaturalPairs natural = new NaturalPairs();
    final Warehouse warehouse = new Warehouse(this);
    final Relay relay = new Relay(this);
    final Gate gate = new Gate();
    final Visuals visuals = new Visuals();

    static ApertureManager get(ServerLevel level) {
        // DimensionDataStorage.get() treats decoder failures as "missing". Never turn
        // that into an empty writable manager over a pre-existing data file.
        var manager = level.getDataStorage().computeIfAbsent(ApertureManager::read, () -> {
            var data = new ApertureManager();
            var root = level.getServer().getWorldPath(LevelResource.ROOT);
            var path = DimensionType.getStorageFolder(level.dimension(), root).resolve("data").resolve(FILE + ".dat");
            if (!Files.notExists(path)) {
                data.locked = true;
                LOG.error("Aperture data unavailable; disabling anchors and preserving {}. Restore a known backup and restart.", path);
            }
            return data;
        }, FILE);
        if (!manager.locked && manager.network == null && level.getServer().isSameThread() && level.getServer().overworld() != null) {
            manager.network = Wormholes.get(level.getServer());
            if (!manager.network.attach(level, manager)) manager.locked = true;
        }
        return manager;
    }
    private boolean locked;
    Wormholes network;
    boolean locked() { return locked || network != null && network.frozen(); }
    @Override public boolean isDirty() {
        return !locked() && super.isDirty();
    }
    Anchor at(Surface s) { return faces.get(s); }
    Anchor find(UUID id) { return byId.get(id); }
    boolean live(Anchor a) { return a != null && find(a.id) == a; }

    void add(Anchor a) {
        if (locked() || byId.containsKey(a.id) || at(a.wall) != null || a.natural() && at(a.wall.upper()) != null)
            throw new IllegalStateException("Conflicting anchor " + a.id);
        byId.put(a.id, a);
        faces.put(a.wall, a);
        if (a.natural()) faces.put(a.wall.upper(), a);
        chunks.computeIfAbsent(a.wall.chunk(), k -> new HashSet<>()).add(a);
        active.add(a.wall.chunk());
        a.buffer.addListener(c -> setDirty());
        setDirty();
    }

    void connect(Anchor first, Anchor second) {
        if (first.worm() || second.worm() || first == second || !live(first) || !live(second) || first.peer != null || second.peer != null ||
                first.natural() != second.natural() || !first.mode.compatible(second.mode)) throw new IllegalStateException("Invalid link");
        first.link = second.link = UUID.randomUUID();
        first.peer = second.id;
        second.peer = first.id;
        first.lastTransfer = second.lastTransfer = 0;
        first.source = true;
        second.source = false;
        first.paused = second.paused = first.broken = second.broken = false;
        changed(first, second);
        LOG.info("link {} {}@{} -> {}@{}", first.link, first.id, first.wall, second.id, second.wall);
    }
    void changed(Anchor a, Anchor b) {
        a.revision++;
        if (b != null) b.revision++;
        warehouse.anchorChanged(a);
        if (b != null) warehouse.anchorChanged(b);
        setDirty();
    }

    Anchor peer(Anchor a) {
        if (a.peer == null) return null;
        Anchor b = find(a.peer);
        return b != null && a.id.equals(b.peer) && a.link.equals(b.link)
                && a.natural() == b.natural() && a.source != b.source && a.mode == b.mode ? b : null;
    }
    void disconnect(Anchor a, boolean broken) {
        Anchor b = peer(a);
        if (b != null) {
            b.link = b.peer = null;
            b.mode = b.mode.kind();
            b.lastTransfer = b.delivered = 0;
            b.source = false;
            b.broken = broken;
            b.paused = true;
        }
        a.link = a.peer = null;
        a.mode = a.mode.kind();
        a.lastTransfer = a.delivered = 0;
        a.source = false;
        a.paused = true;
        changed(a, b);
    }

    private void erase(Anchor a) {
        byId.remove(a.id);
        faces.remove(a.wall);
        if (a.natural()) faces.remove(a.wall.upper());
        long k = a.wall.chunk();
        Set<Anchor> group = chunks.get(k);
        group.remove(a);
        if (group.isEmpty()) {
            chunks.remove(k);
            active.remove(k);
        }
        a.revision++;
        setDirty();
    }

    /** Compare identities, then remove BOTH endpoints before any externally visible side effects. */
    boolean consume(Anchor a) {
        if (!live(a) || !a.natural()) return false;
        Anchor b = peer(a);
        if (b == null) return false;
        natural.ledger.retire(a.link);
        erase(a);
        erase(b);
        return true;
    }

    void detach(Anchor a) {
        // Only an authorized collapse in Gate may consume a natural pair.
        if (locked() || !live(a) || a.natural()) return;
        if (a.worm()) {
            relay.removedAnchor(a);
            network.remove(a);
            erase(a);
            if (a.stocked()) recovery.put(a.id, a);
        } else {
            disconnect(a, true);
            erase(a);
            if (!a.buffer.isEmpty()) recovery.put(a.id, a);
        }
        LOG.info("detach {} at {} recovery={}", a.id, a.wall, recovery.containsKey(a.id));
    }

    /** An unavailable chunk is a pause, never a reason to erase. */
    boolean ready(ServerLevel level, Anchor a) {
        if (locked() || !live(a) || !a.wall.loaded(level)) return false;
        if (!a.valid(level)) {
            if (!a.natural()) detach(a);
            return false;
        }
        return true;
    }
    void checkAt(ServerLevel level, BlockPos pos) {
        if (!chunks.containsKey(net.minecraft.world.level.ChunkPos.asLong(pos))) return;
        for (Direction facing : Direction.values()) {
            Anchor a = at(new Surface(pos, facing));
            if (a != null && !a.natural()) ready(level, a);
        }
    }

    void chunk(long key, boolean loaded) {
        if (!loaded) active.remove(key);
        else if (chunks.containsKey(key)) active.add(key);
    }
    double nearestRift(net.minecraft.world.phys.Vec3 at) {
        double best=Double.POSITIVE_INFINITY;
        for(Anchor a:byId.values())if(a.natural())best=Math.min(best,a.wall.pos().distToCenterSqr(at));
        return Math.sqrt(best);
    }
    void near(BlockPos p, int radiusChunks, Consumer<Anchor> visitor) {
        for (int x = -radiusChunks; x <= radiusChunks; x++)
            for (int z = -radiusChunks; z <= radiusChunks; z++) {
                long key = net.minecraft.world.level.ChunkPos.asLong((p.getX() >> 4) + x, (p.getZ() >> 4) + z);
                Set<Anchor> group = chunks.get(key);
                if (group != null) List.copyOf(group).forEach(visitor);
            }
    }
    void eachLoaded(ServerLevel level, Consumer<Anchor> visitor) {
        for (long key : List.copyOf(active)) {
            Set<Anchor> set = chunks.get(key);
            if (set == null) continue;
            if (!set.iterator().next().wall.loaded(level)) {
                active.remove(key);
                continue;
            }
            for (Anchor a : List.copyOf(set)) if (ready(level, a)) visitor.accept(a);
        }
    }

    @Override public CompoundTag save(CompoundTag tag) {
        if (locked) throw new IllegalStateException("Aperture data is locked");
        tag.putInt("Schema", 5);
        tag.put("Relays", relay.save());
        tag.put("Warehouses", warehouse.save());
        tag.put("NaturalRegions", natural.ledger.save());
        ListTag entries = new ListTag(), frozen = new ListTag();
        // No shadow copy of the cross-dimensional inventory in the dimension file.
        byId.values().stream().filter(a -> !a.worm()).forEach(a -> entries.add(a.save()));
        recovery.values().stream().filter(a -> !a.worm()).forEach(a -> frozen.add(a.save()));
        tag.put("Live", entries);
        tag.put("Recovery", frozen);
        return tag;
    }

    static ApertureManager read(CompoundTag tag) {
        if ((tag.getInt("Schema") < 2 || tag.getInt("Schema") > 5) || !tag.contains("Live", Tag.TAG_LIST) || !tag.contains("Recovery", Tag.TAG_LIST))
            throw new IllegalStateException("Expected anchor schema 2–5; do not migrate previous test worlds in place");
        for (String key : List.of("Live", "Recovery")) {
            ListTag list = (ListTag) tag.get(key);
            if (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)
                throw new IllegalStateException("Invalid list " + key);
        }
        var data = new ApertureManager();
        data.natural.ledger = RegionLedger.read(tag.getCompound("NaturalRegions"));
        for (Tag t : tag.getList("Live", Tag.TAG_COMPOUND)) {
            Anchor a = Anchor.read((CompoundTag)t);
            if (a.worm()) throw new IllegalStateException("Duplicate network inventory");
            data.add(a);
        }
        for (Tag t : tag.getList("Recovery", Tag.TAG_COMPOUND)) {
            Anchor a = Anchor.read((CompoundTag) t);
            if (a.worm() || a.natural() || a.peer != null || a.buffer.isEmpty() || data.byId.containsKey(a.id) || data.recovery.put(a.id, a) != null)
                throw new IllegalStateException("Conflicting recovery " + a.id);
        }
        Map<UUID, Long> activePairs = new HashMap<>();
        for (Anchor a : data.byId.values()) {
            if ((a.peer != null || a.natural()) && data.peer(a) == null)
                throw new IllegalStateException("Orphaned or invalid link " + a.id);
            if (a.natural() && a.source && activePairs.put(a.link, RegionPlan.region(a.wall.chunk())) != null)
                throw new IllegalStateException("Duplicate natural link " + a.link);
        }
        data.natural.ledger.validate(activePairs);
        if (tag.getInt("Schema") >= 3) data.warehouse.read(tag.getCompound("Warehouses"));
        if (tag.getInt("Schema") >= 5) data.relay.read(tag.getCompound("Relays"));
        data.setDirty(false);
        return data;
    }
}
