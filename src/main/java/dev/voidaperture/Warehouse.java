package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import static dev.voidaperture.WarehouseBlocks.*;

/**
 * Per-level authority, saved alongside anchors. Positions identify structure parts, never inventories.
 * A binding pins both the anchor UUID and the current link UUID. Reshaping a controller, breaking
 * a member, or re-pairing cannot inherit an earlier item handler. The only stock is Anchor.buffer.
 */
final class Warehouse {
    private final ApertureManager data;
    private final Map<BlockPos, Station> controllers = new HashMap<>();
    private final Map<BlockPos, Station> claims = new HashMap<>();
    Warehouse(ApertureManager data) { this.data = data; }

    record View(int status, int flags, int slotsUsed, int count, int last, int x, int y, int z, int facing) {}
    record Check(int status, BlockPos at) {}
    static boolean loaded(ServerLevel level, BlockPos p) {
        return level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) != null;
    }

    static final class Station {
        final BlockPos pos, input, output;
        final Direction front;
        final Surface back;
        final UUID owner;
        final List<BlockPos> cells;
        final Set<WarehousePort> ports = Collections.newSetFromMap(new WeakHashMap<>());
        boolean formed, enabled;
        long revision;
        UUID anchor, link;
        Station(BlockPos at, Direction front, UUID owner) {
            this.pos = at.immutable();
            this.front = front;
            this.owner = owner;
            if (!front.getAxis().isHorizontal()) throw new IllegalArgumentException("Vertical controller");
            // Left from the point of view of a player looking into the controller facing.
            input = pos.relative(front.getClockWise());
            output = pos.relative(front.getCounterClockWise());
            Direction away = front.getOpposite();
            back = new Surface(pos.above().relative(away), away);
            cells = List.of(pos, input, output, input.relative(away), pos.relative(away), output.relative(away),
                    input.above(), output.above(), back.pos());
        }
        void clearBinding() {
            anchor = link = null;
            enabled = false;
        }
        boolean matches(Anchor a) {
            return formed && a != null && a.mode==SupplyMode.BUFFER && !a.natural() && back.equals(a.wall) && a.id.equals(anchor)
                    && link != null && link.equals(a.link);
        }
        void updated() {
            revision++;
            var invalidate = new ArrayList<>(ports);
            ports.clear();
            for (var port : invalidate) port.forget(this);
        }
        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("Pos", pos.asLong());
            tag.putString("Front", front.getName());
            tag.putUUID("Owner", owner);
            tag.putBoolean("Formed", formed);
            tag.putBoolean("Enabled", enabled);
            if (anchor != null) {
                tag.putUUID("Anchor", anchor);
                tag.putUUID("Link", link);
            }
            return tag;
        }
    }

    CompoundTag save() {
        CompoundTag out = new CompoundTag();
        out.putInt("Version", 1);
        var entries = new ListTag();
        controllers.values().stream().sorted(Comparator.comparing(s -> s.pos)).forEach(s -> entries.add(s.save()));
        out.put("Controllers", entries);
        return out;
    }
    void read(CompoundTag tag) {
        if (tag.getInt("Version") != 1 || !tag.contains("Controllers", Tag.TAG_LIST))
            throw new IllegalStateException("Invalid depot registry");
        for (Tag entry : tag.getList("Controllers", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag)entry;
            var s = new Station(BlockPos.of(t.getLong("Pos")), Objects.requireNonNull(Direction.byName(t.getString("Front"))), t.getUUID("Owner"));
            if (controllers.put(s.pos, s) != null) throw new IllegalStateException("Duplicate depot");
            s.formed = t.getBoolean("Formed");
            s.enabled = t.getBoolean("Enabled");
            if (s.formed) for (BlockPos cell : s.cells)
                if (claims.put(cell, s) != null) throw new IllegalStateException("Overlapping depots");
            if (t.hasUUID("Anchor")) {
                s.anchor = t.getUUID("Anchor");
                s.link = t.getUUID("Link");
                if (!s.matches(data.find(s.anchor))) throw new IllegalStateException("Stale depot link");
            } else if (s.enabled) throw new IllegalStateException("Unauthorized depot");
        }
        if (!save().equals(tag)) throw new IllegalStateException("Lossy depot registry");
    }

    boolean warpVacant(BlockPos core){return !data.locked()&&!controllers.containsKey(core);}
    boolean warpForm(ServerLevel w,BlockPos core,UUID owner){
        var s=controllers.get(core);
        if(data.locked()||s==null||!s.owner.equals(owner)||footprint(w,s).status()!=0)return false;
        for(var at:s.cells)claims.put(at,s);
        s.formed=true;s.updated();display(w,s);data.setDirty();return true;
    }
    boolean warpIdle(BlockPos core,UUID owner){
        var s=controllers.get(core);
        return !data.locked()&&s!=null&&s.owner.equals(owner)&&!s.enabled&&s.anchor==null;
    }
    void placed(ServerLevel level, BlockPos pos, Direction front, UUID owner) {
        if (data.locked()) return;
        if (controllers.containsKey(pos)) removed(level, pos);
        var s = new Station(pos, front, owner);
        controllers.put(s.pos, s);
        data.setDirty();
    }
    void removed(ServerLevel level, BlockPos pos) {
        if (data.locked()) return;
        Station c = controllers.remove(pos);
        Station s = claims.get(pos);
        if (s != null) {
            s.formed = false;
            s.clearBinding();
            for (BlockPos part : s.cells) claims.remove(part, s);
            s.updated();
            display(level, s);
        }
        if (c != null || s != null) data.setDirty();
    }
    void anchorChanged(Anchor a) {
        if (a.natural()) return;
        var s = claims.get(a.wall.pos());
        if (s != null && a.id.equals(s.anchor)) {
            if (!s.matches(a)) s.clearBinding();
            s.updated();
            data.setDirty();
        }
    }

    /** Nothing is written into unloaded chunks. Only these three visual blocks can change. */
    private void display(ServerLevel level, Station s) {
        if (loaded(level, s.pos)) {
            var state = level.getBlockState(s.pos);
            if (state.is(CONTROL.get()) && state.getValue(FACING) == s.front && state.getValue(FORMED) != s.formed){
                level.setBlock(s.pos, state.setValue(FORMED, s.formed), Block.UPDATE_CLIENTS);
                if(s.formed)FormationFx.flash(level,s.pos,0x3efed6);
            }
        }
        for (BlockPos p : List.of(s.input, s.output)) if (loaded(level,p)) {
            if (claims.containsKey(p) && claims.get(p) != s || data.relay.station(p) != null || Singularity.claimed(level,p) || CriticalRing.claimed(level,p) || OrbitMachine.claimed(level,p)) continue;
            var state = level.getBlockState(p);
            if (state.is(PORT.get())) {
                var role = !s.formed ? Role.UNBOUND : p.equals(s.input) ? Role.INPUT : Role.OUTPUT;
                var next = state.setValue(ROLE, role).setValue(FACING, s.front);
                if (state != next) level.setBlock(p, next, Block.UPDATE_CLIENTS);
            }
        }
    }
    private Check footprint(ServerLevel level, Station s) {
        for (BlockPos p : s.cells) if (!loaded(level,p)) return new Check(2,p);
        for (BlockPos p : s.cells) {
            Station claimant = claims.get(p);
            if (claimant != null && claimant != s || data.relay.station(p) != null || Singularity.claimed(level,p) || CriticalRing.claimed(level,p) || OrbitMachine.claimed(level,p)) return new Check(3,p);
            var state = level.getBlockState(p);
            if (!level.getWorldBorder().isWithinBounds(p) || (p.equals(s.pos)
                    ? !state.is(CONTROL.get()) || state.getValue(FACING) != s.front
                    : p.equals(s.input) || p.equals(s.output)
                    ? !state.is(PORT.get()) || !(level.getBlockEntity(p) instanceof WarehousePort)
                    : !state.is(FRAME.get()))) return new Check(1,p);
        }
        return new Check(0, s.pos);
    }
    private static boolean usable(ServerLevel level, Station s, ServerPlayer p) {
        return MachineBoundary.permits(level,s.pos) && p.serverLevel() == level && level.getServer().isSameThread() && p.isAlive() && !p.isSpectator()
                && p.mayBuild()  && p.distanceToSqr(Vec3.atCenterOf(s.pos)) <= 36
                && loaded(level,s.pos) && level.mayInteract(p, s.pos) && level.getWorldBorder().isWithinBounds(s.pos)
                && level.getBlockState(s.pos).is(CONTROL.get()) && level.getBlockState(s.pos).getValue(FACING) == s.front;
    }

    static Session open(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        var data = ApertureManager.get(level);
        var w = data.warehouse;
        var s = w.controllers.get(pos);
        if (data.locked() || s == null || !usable(level, s, p)) return null;
        w.display(level,s);
        return w.new Session(level, s);
    }

    /**
     * No client position, UUID or direction is trusted. Old sessions are permanently stale
     * after the station changes or the face is replaced, even if the new host looks identical.
     */
    final class Session {
        private final ServerLevel level;
        private final Station station;
        private long revision, anchorRevision;
        private Anchor local;
        private Session(ServerLevel level, Station s) {
            this.level = level;
            this.station = s;
            capture();
        }
        private void capture() {
            revision = station.revision;
            local = data.at(station.back);
            anchorRevision = local == null ? 0 : local.revision;
        }
        boolean valid(ServerPlayer p) {
            return !data.locked() && controllers.get(station.pos) == station && revision == station.revision
                    && data.at(station.back) == local && (local == null || local.revision == anchorRevision)
                    && usable(level, station, p);
        }
        View view(ServerPlayer p) {
            if (!valid(p)) return null;
            Station s = station;
            Check check = footprint(level, s);
            boolean owned = local != null && !local.natural();
            Anchor b = owned ? data.peer(local) : null;
            boolean complete = s.formed && check.status == 0;
            int flags = (complete ? 1 : 0) | (s.anchor != null ? 2 : 0) | (s.enabled ? 4 : 0)
                    | (owned && local.source ? 8 : 0) | (owned && local.paused ? 16 : 0)
                    | (b != null ? 32 : 0) | (owned ? 64 : 0);
            int status = check.status;
            if (status == 0 && s.formed) {
                if (local == null) status = 4;
                else if (!owned) status = 5;
                else if (b == null) status = 6;
                else if (s.anchor == null) status = 7;
                else if (!s.matches(local)) status = 15;
                else if (!s.enabled) status = 8;
                else if (local.paused || b.paused) status = 9;
                else if (!b.wall.loaded(level) || !b.valid(level)) status = 10;
                else if (full(local.source ? b.buffer : local.buffer)) status = 11;
                else status = local.source ? 12 : 13;
            }
            BlockPos pos = check.status != 0 ? check.at : b == null ? BlockPos.ZERO : b.wall.pos();
            int used = 0;
            if (owned) for (int i=0;i<9;i++) if (!local.buffer.getItem(i).isEmpty()) used++;
            return new View(status, flags, used, owned ? Freight.quantity(local.buffer) : 0,
                    owned && b != null ? local.lastTransfer : 0, pos.getX(), pos.getY(), pos.getZ(), s.front.get3DDataValue());
        }
        BuildPrinter.Blueprint blueprint() {
            var parts = new ArrayList<BuildPrinter.Cell>();
            var s = station;
            for (BlockPos pos : s.cells) {
                if (pos.equals(s.pos)) parts.add(BuildPrinter.Cell.existing(pos,
                        state -> state.is(CONTROL.get()) && state.getValue(FACING) == s.front));
                else if (pos.equals(s.input) || pos.equals(s.output)) parts.add(BuildPrinter.Cell.place(pos,
                        PORT.get().defaultBlockState().setValue(FACING,s.front),
                        state -> state.is(PORT.get()) && (state.getValue(ROLE) == Role.UNBOUND
                        || state.getValue(FACING) == s.front && claims.get(pos) == s)));
                else parts.add(BuildPrinter.Cell.place(pos,FRAME.get().defaultBlockState()));
            }
            return new BuildPrinter.Blueprint(BuildPrinter.Kind.WAREHOUSE, 1, level, s.pos, s.owner,
                    (p,pos) -> {
                        if (controllers.get(s.pos) != s || data.locked() || !usable(level,s,p)) return false;
                        if (pos.equals(s.pos)) return true;
                        if (claims.get(pos)==s) return true;
                        var a = data.at(s.back);
                        return pos.equals(s.back.pos()) && a != null && !a.natural()
                                && ProjectionClaims.blockedWithoutOrbit(level,pos)
                                && data.relay.station(pos)==null && !CriticalRing.claimed(level,pos)
                                && !Singularity.claimed(level,pos) && !OrbitMachine.claimed(level,pos);
                    }, parts);
        }
        BuildPrinter.View printer(ServerPlayer p) { return BuildPrinter.view(blueprint(),p); }
        boolean printButton(ServerPlayer p, int button) {
            var plan=blueprint();
            return switch (button) {
                case 5 -> BuildPrinter.preview(plan,p);
                case 6 -> BuildPrinter.startOrPause(plan,p);
                case 7 -> BuildPrinter.cancel(plan,p);
                default -> false;
            };
        }

        private boolean fail(ServerPlayer p, String message) {
            Gate.note(p, message);
            return false;
        }
        boolean action(ServerPlayer p, int button) {
            boolean both=button==WarehouseMenu.FORM_BIND;
            if (!valid(p) || !both&&(button<0||button>4)) return false;
            if(both){
                if(station.formed||station.anchor!=null)return false;
                button=1;
            }
            var s = station;
            if (button == 4 || button == 2 && s.enabled) {
                if (s.anchor == null) return false;
                if (button == 4) s.clearBinding();
                else s.enabled = false;
                s.updated();
            } else {
                Check check = footprint(level,s);
                if (check.status != 0) return fail(p, switch (check.status) {
                    case 2 -> "区域未加载 "; case 3 -> "格位已占用 "; default -> "缺件或朝向不符 ";
                } + check.at.toShortString());
                for (BlockPos pos : s.cells) if (!level.mayInteract(p,pos)) return fail(p,"没有全部格位的操作权限");
                if (button == 0) {
                    if (!s.formed) {
                        for (var pos : s.cells) claims.put(pos, s);
                        s.formed = true;
                        s.updated();
                    }
                    display(level,s);
                } else {
                    if (!s.formed&&!both) return fail(p,"请先检查成型");
                    if (local == null || local.natural() || !data.ready(level, local))
                        return fail(p,"请在上层后中框架背面挂便携洞");
                    if (local.mode!=SupplyMode.BUFFER) return fail(p,"请使用物品洞的普通传输模式");
                    Anchor b = data.peer(local);
                    if (b == null || !level.mayInteract(p, b.wall.pos()) ||
                            s.back.pos().distSqr(b.wall.pos()) > Rules.RANGE * Rules.RANGE)
                        return fail(p,"请先在背面锚点菜单完成同维配对");
                    if (button == 1) {
                        if (!s.matches(local)) {
                            if(both){
                                for(var pos:s.cells)claims.put(pos,s);
                                s.formed=true;
                            }
                            s.anchor = local.id;
                            s.link = local.link;
                            s.enabled = false;
                            s.updated();
                        }
                    } else {
                        if (!s.matches(local)) return fail(p,"线路已变，请重新绑定");
                        if (button == 2) {
                            s.enabled = true;
                            s.updated();
                        } else {
                            local.paused = b.paused = !local.paused;
                            data.changed(local,b);
                        }
                    }
                }
            }
            data.setDirty();
            capture();
            VoidAperture.LOG.info("depot {} button={} formed={} link={} enabled={} paused={}", s.pos, button,
                    s.formed, s.link, s.enabled, local != null && local.paused);
            return true;
        }
    }

    private static boolean full(SimpleContainer buffer) {
        for (int i = 0; i < buffer.getContainerSize(); i++) {
            var item = buffer.getItem(i);
            if (item.isEmpty() || item.getCount() < Math.min(buffer.getMaxStackSize(),item.getMaxStackSize())) return false;
        }
        return true;
    }

    Station station(BlockPos pos) { return claims.get(pos); }
    // Called on every simulated and actual operation, including cached Forge capability handles.
    Anchor access(ServerLevel level, WarehousePort port, Station s, long token, Direction side) {
        var pos = port.getBlockPos();
        if (data.locked() || !level.getServer().isSameThread() || s == null || !s.enabled || s.revision != token
                || port.isRemoved() || !loaded(level,pos) || level.getBlockEntity(pos) != port || station(pos) != s) return null;
        boolean in = s.input.equals(pos);
        if (in ? side != s.front : !s.output.equals(pos) || side != s.front && side != Direction.DOWN) return null;
        var state = level.getBlockState(pos);
        if (!state.is(PORT.get()) || state.getValue(FACING) != s.front
                || state.getValue(ROLE) != (in ? Role.INPUT : Role.OUTPUT) || footprint(level,s).status != 0) return null;
        Anchor a = data.at(s.back);
        if (!s.matches(a) || in != a.source || !data.ready(level,a)) return null;
        Anchor peer = data.peer(a);
        if (peer == null || a.wall.pos().distSqr(peer.wall.pos()) > Rules.RANGE * Rules.RANGE) return null;
        if (in && (a.paused || peer.paused || !data.ready(level,peer) || full(peer.buffer))) return null;
        return a;
    }
}
