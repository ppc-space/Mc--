package dev.voidaperture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Pure deterministic model of the 15 physical cells in one Boundary Relay.
 * Never gets a chunk, claims a block, inspects an unclaimed cell or modifies world state.
 * Keep claims, capability invalidation and loaded-only reads in the server adapter.
 */
final class RelayStructure {
    private RelayStructure() {}

    enum Facing {
        NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);
        final int x, z;
        Facing(int x, int z) {
            this.x = x;
            this.z = z;
        }
        Facing clockwise() { return values()[(ordinal() + 1) & 3]; }
        Facing opposite() { return values()[(ordinal() + 2) & 3]; }
        Facing counterClockwise() { return values()[(ordinal() + 3) & 3]; }
    }

    enum Kind { CONTROLLER, FRAME, LEFT_PORT, RIGHT_PORT, MOUNT }
    enum BlockKind { CONTROLLER, FRAME, PORT, OTHER }
    enum PortFacingPolicy {
        /** Operational check: require the port front to point outward (visual AND I/O side). */
        EXACT,
        /**
         * Build preview/formation only: disregard the preconfigured port facing.
         * Caller must atomically normalize both ports to their expected faces before activation.
         * Never relax controller orientation, claims, required components or block entity checks.
         */
        NORMALIZE_ON_FORM
    }

    record Pos(int x, int y, int z) implements Comparable<Pos> {
        Pos offset(int dx, int dy, int dz) {
            return new Pos(Math.addExact(x, dx), Math.addExact(y, dy), Math.addExact(z, dz));
        }
        Chunk chunk() { return new Chunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16)); }
        @Override
        public int compareTo(Pos b) {
            int cx = Integer.compare(x, b.x);
            if (cx != 0) return cx;
            int cy = Integer.compare(y, b.y);
            return cy != 0 ? cy : Integer.compare(z, b.z);
        }
    }

    record Chunk(int x, int z) implements Comparable<Chunk> {
        @Override
        public int compareTo(Chunk b) {
            int cx = Integer.compare(x, b.x);
            return cx != 0 ? cx : Integer.compare(z, b.z);
        }
    }

    record Part(Kind kind, Pos pos, Facing face) {
        Part {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(pos);
            if (kind == Kind.FRAME ? face != null : face == null)
                throw new IllegalArgumentException("Only an ordinary frame has no designated face");
        }
        boolean port() { return kind == Kind.LEFT_PORT || kind == Kind.RIGHT_PORT; }
        BlockKind material() {
            return switch (kind) {
                case CONTROLLER -> BlockKind.CONTROLLER;
                case FRAME, MOUNT -> BlockKind.FRAME;
                case LEFT_PORT, RIGHT_PORT -> BlockKind.PORT;
            };
        }
    }

    /** All coordinates relative to the controller, from a player facing its front. */
    private record Local(Kind kind, int left, int up, int back) {}
    private static final List<Local> FORM = List.of(
        new Local(Kind.CONTROLLER, 0, 0, 0),
        new Local(Kind.FRAME, 1, 0, 0),
        new Local(Kind.FRAME, -1, 0, 0),
        new Local(Kind.FRAME, 1, 0, 1),
        new Local(Kind.FRAME, 0, 0, 1),
        new Local(Kind.FRAME, -1, 0, 1),
        new Local(Kind.LEFT_PORT, 1, 1, 0),
        new Local(Kind.RIGHT_PORT, -1, 1, 0),
        new Local(Kind.FRAME, 1, 1, 1),
        new Local(Kind.MOUNT, 0, 1, 1),
        new Local(Kind.FRAME, -1, 1, 1),
        new Local(Kind.FRAME, 1, 2, 0),
        new Local(Kind.FRAME, 0, 2, 0),
        new Local(Kind.FRAME, -1, 2, 0),
        new Local(Kind.FRAME, 0, 2, 1)
    );

    static final class Plan {
        private final Pos at;
        private final Facing front;
        private final List<Part> parts;
        private final List<Pos> claims;
        private final List<Chunk> chunks;
        private final Part left, right, mount;

        private Plan(Pos at, Facing front) {
            this.at = Objects.requireNonNull(at);
            this.front = Objects.requireNonNull(front);
            Facing leftFacing = front.clockwise(), rightFacing = front.counterClockwise(), back = front.opposite();
            parts = FORM.stream().map(l -> new Part(l.kind,
                at.offset(leftFacing.x * l.left + back.x * l.back, l.up, leftFacing.z * l.left + back.z * l.back),
                switch (l.kind) {
                    case FRAME -> null;
                    case CONTROLLER -> front;
                    case LEFT_PORT -> leftFacing;
                    case RIGHT_PORT -> rightFacing;
                    case MOUNT -> back;
                })).toList();
            claims = parts.stream().map(Part::pos).sorted().toList();
            chunks = claims.stream().map(Pos::chunk).distinct().sorted().toList();
            left = find(Kind.LEFT_PORT);
            right = find(Kind.RIGHT_PORT);
            mount = find(Kind.MOUNT);
        }

        private Part find(Kind kind) {
            return parts.stream().filter(p -> p.kind == kind).findFirst().orElseThrow();
        }
        Pos at() { return at; }
        Facing front() { return front; }
        List<Part> parts() { return parts; }
        List<Pos> claims() { return claims; }
        List<Chunk> chunks() { return chunks; }
        Part left() { return left; }
        Part right() { return right; }
        Part mount() { return mount; }
    }

    static Plan plan(Pos controller, Facing front) { return new Plan(controller, front); }

    /**
     * The caller implements `loaded` with a non-loading chunk probe. `readLoaded` must read
     * state/BE from that already loaded chunk or return null when it disappeared; it may
     * never use a chunk lookup that creates, waits on, or tickets unavailable chunks.
     * `inBounds` is an arithmetic/WorldBorder check (no chunk access).
     * `claimedByOther` is an in-memory structure registry check, including other machine types.
     */
    interface Access {
        boolean inBounds(Pos pos);
        boolean loaded(Chunk chunk);
        boolean claimedByOther(Pos pos);
        Observed readLoaded(Pos pos);
    }

    record Observed(BlockKind material, Facing face, boolean portEntity) {
        Observed { Objects.requireNonNull(material); }
    }

    enum Failure { OUT_OF_BOUNDS, UNLOADED, CLAIMED, WRONG_BLOCK, WRONG_FACING, MISSING_PORT_ENTITY }
    /** For UNLOADED, `part` is a representative required cell in the offending chunk. */
    record Issue(Failure failure, Part part) {
        Issue {
            Objects.requireNonNull(failure);
            Objects.requireNonNull(part);
        }
    }
    record Check(List<Issue> issues) {
        Check { issues = List.copyOf(issues); }
        boolean ok() { return issues.isEmpty(); }
        Issue first() { return ok() ? null : issues.get(0); }
    }

    static Check inspect(Plan plan, Access view, PortFacingPolicy policy) {
        Objects.requireNonNull(plan);
        Objects.requireNonNull(view);
        Objects.requireNonNull(policy);
        ArrayList<Issue> issues = new ArrayList<>();
        for (Part cell : plan.parts) if (!view.inBounds(cell.pos))
            issues.add(new Issue(Failure.OUT_OF_BOUNDS, cell));
        if (!issues.isEmpty()) return new Check(issues);

        // List every initially unavailable chunk; do not read block state or claims yet.
        for (Chunk chunk : plan.chunks) if (!view.loaded(chunk)) {
            Part representative = plan.parts.stream().filter(p -> p.pos.chunk().equals(chunk)).findFirst().orElseThrow();
            issues.add(new Issue(Failure.UNLOADED, representative));
        }
        if (!issues.isEmpty()) return new Check(issues);

        // Report all conflicts before looking at state; in particular, a port with the
        // right id but claimed by another device is never available for this footprint.
        for (Part cell : plan.parts) if (view.claimedByOther(cell.pos))
            issues.add(new Issue(Failure.CLAIMED, cell));
        if (!issues.isEmpty()) return new Check(issues);
        TreeSet<Chunk> vanished = new TreeSet<>();
        for (Part cell : plan.parts) {
            Observed actual = view.readLoaded(cell.pos);
            if (actual == null) {
                if (vanished.add(cell.pos.chunk())) issues.add(new Issue(Failure.UNLOADED, cell));
                continue;
            }
            if (cell.material() != actual.material) issues.add(new Issue(Failure.WRONG_BLOCK, cell));
            else if (cell.port() && !actual.portEntity) issues.add(new Issue(Failure.MISSING_PORT_ENTITY, cell));
            else if ((cell.kind == Kind.CONTROLLER || (cell.port() && policy == PortFacingPolicy.EXACT))
                    && actual.face != cell.face) issues.add(new Issue(Failure.WRONG_FACING, cell));
        }
        // If a chunk changed during the snapshot, don't claim/unform based on partial results.
        if (!vanished.isEmpty()) issues.removeIf(issue -> issue.failure != Failure.UNLOADED);
        return new Check(issues);
    }
}
