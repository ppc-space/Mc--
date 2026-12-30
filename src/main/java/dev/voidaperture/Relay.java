package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

import static dev.voidaperture.WarehouseBlocks.*;
import static dev.voidaperture.RelayStructure.*;

/** A station holds permissions and routing metadata, never stocks. Each physical port owns one side. */
final class Relay {
    private static final String TARGET = "VoidApertureRelayTarget";
    private final ApertureManager data;
    private final Map<BlockPos,Station> controls = new HashMap<>(), claims = new HashMap<>();
    private final Map<UUID,Station> bound = new HashMap<>();
    Relay(ApertureManager data) { this.data = data; }
    Station station(BlockPos p) { return claims.get(p); }
    static BlockPos pos(Pos p) { return new BlockPos(p.x(),p.y(),p.z()); }
    private static Direction dir(Facing f) { return Direction.valueOf(f.name()); }
    private static Pos at(BlockPos p) { return new Pos(p.getX(),p.getY(),p.getZ()); }
    private static LevelChunk chunk(ServerLevel l,BlockPos p) {
        return l.getChunkSource().getChunkNow(p.getX() >> 4,p.getZ() >> 4);
    }
    static boolean liquid(FluidStack liquid) {
        return liquid != null && !liquid.isEmpty() && !liquid.hasTag() &&
                (liquid.getFluid() == Fluids.WATER || liquid.getFluid() == Fluids.LAVA);
    }
    static String key(ItemStack item) { return String.valueOf(ForgeRegistries.ITEMS.getKey(item.getItem())); }
    static String key(FluidStack stack) { return String.valueOf(ForgeRegistries.FLUIDS.getKey(stack.getFluid())); }

    static final class Station {
        final Plan plan;
        final BlockPos control;
        final Direction front;
        final UUID owner;
        final Surface back;
        final int[] media = {1,2}; // 0 off, 1 item, 2 liquid; direction comes only from the route
        final String[] filter = {"",""};
        final UUID[] push = new UUID[2]; // nonce of the adjacent explicitly designated barrel
        final Set<RelayIO> handles = Collections.newSetFromMap(new WeakHashMap<>());
        boolean formed, enabled;
        UUID anchor, link;
        long version, displayVersion = -1;
        Station(BlockPos pos, Direction front, UUID owner) {
            this.owner = owner; this.front = front; this.control = pos.immutable();
            plan = plan(at(pos),Facing.valueOf(front.name()));
            back = new Surface(pos(plan.mount().pos()),dir(plan.mount().face()));
        }
        void changed() {
            version++;
            var old = List.copyOf(handles);
            handles.clear();
            for (var h : old) h.invalidate();
        }
        Part port(int i) { return i == 0 ? plan.left() : plan.right(); }
        BlockPos portPos(int i) { return pos(port(i).pos()); }
        Direction side(int i) { return dir(port(i).face()); }
        int index(BlockPos p) { return p.equals(portPos(0)) ? 0 : p.equals(portPos(1)) ? 1 : -1; }
        boolean matches(Anchor a,WormRoute r) {
            return formed && a != null && a.worm() && !a.natural() && back.equals(a.wall) && a.id.equals(anchor)
                    && r != null && !r.pending && r.id.equals(link) && (r.first == a || r.second == a);
        }
        int role(int i, WormRoute r) {
            if (anchor == null || r == null || !r.id.equals(link) || media[i] == 0) return 0;
            boolean outgoing = anchor.equals(r.first.id) == (media[i] == 1 ? r.items.forward : r.liquid.forward);
            return (media[i] == 1 ? 1 : 3) + (outgoing ? 0 : 1);
        }
        boolean accepts(int i,String id) { return filter[i].isEmpty() || filter[i].equals(id); }
        CompoundTag save() {
            var t = new CompoundTag();
            t.putUUID("Owner",owner);
            t.putLong("Pos",control.asLong());
            t.putString("Facing",front.getName());
            t.putBoolean("Formed",formed);
            t.putBoolean("Enabled",enabled);
            if (anchor != null) { t.putUUID("Anchor",anchor); t.putUUID("Link",link); }
            for (int i=0;i<2;i++) {
                t.putInt("Channel"+i,media[i]);
                t.putString("Filter"+i,filter[i]);
                if (push[i] != null) t.putUUID("Target"+i,push[i]);
            }
            return t;
        }
    }
    CompoundTag save() {
        var tag = new CompoundTag(); tag.putInt("Version",1);
        var list = new ListTag();
        controls.values().stream().sorted(Comparator.comparing(s -> s.control)).forEach(s -> list.add(s.save()));
        tag.put("Controllers",list);
        return tag;
    }
    void read(CompoundTag tag) {
        for (var entry : tag.getList("Controllers",Tag.TAG_COMPOUND)) {
            var t = (CompoundTag)entry;
            var s = new Station(BlockPos.of(t.getLong("Pos")),Objects.requireNonNull(Direction.byName(t.getString("Facing"))),t.getUUID("Owner"));
            if (controls.put(s.control,s) != null) throw new IllegalStateException("Duplicate relay");
            s.formed = t.getBoolean("Formed"); s.enabled = t.getBoolean("Enabled");
            if (s.formed) for (var c : s.plan.claims())
                if (data.warehouse.station(pos(c)) != null || claims.put(pos(c),s) != null)
                    throw new IllegalStateException("Overlapping relay");
            if (t.hasUUID("Anchor")) {
                s.anchor = t.getUUID("Anchor"); s.link = t.getUUID("Link");
                if (!s.formed || bound.put(s.anchor,s) != null) throw new IllegalStateException("Invalid relay binding");
            } else if (s.enabled) throw new IllegalStateException("Unbound relay");
            for (int i=0;i<2;i++) {
                s.media[i] = t.getInt("Channel"+i);
                if (s.media[i] < 0 || s.media[i] > 2) throw new IllegalStateException("Invalid channel");
                s.filter[i] = t.getString("Filter"+i);
                if (t.hasUUID("Target"+i)) s.push[i] = t.getUUID("Target"+i);
            }
        }
        if (!save().equals(tag)) throw new IllegalStateException("Invalid relay data");
    }
    boolean warpVacant(BlockPos core){return !data.locked()&&!controls.containsKey(core);}
    boolean warpForm(ServerLevel w,BlockPos core,UUID owner){
        var s=controls.get(core);
        if(data.locked()||s==null||!s.owner.equals(owner)||!inspect(w,s).ok())return false;
        for(var at:s.plan.claims())claims.put(pos(at),s);
        s.formed=true;s.changed();display(w,s,null);data.setDirty();return true;
    }
    boolean warpIdle(BlockPos core,UUID owner){
        var s=controls.get(core);
        return !data.locked()&&s!=null&&s.owner.equals(owner)&&!s.enabled&&s.anchor==null;
    }
    void placed(ServerLevel level,BlockPos p,Direction front,UUID owner) {
        if (data.locked()) return;
        if (controls.containsKey(p)) removed(level,p);
        controls.put(p.immutable(),new Station(p,front,owner));
        data.setDirty();
    }
    private void unbind(Station s) {
        if (s.anchor != null) bound.remove(s.anchor,s);
        s.anchor = s.link = null;
        s.push[0] = s.push[1] = null;
        s.enabled = false;
        s.changed();
        data.setDirty();
    }
    void removedAnchor(Anchor a) {
        var s = bound.get(a.id);
        if (s != null) unbind(s);
    }
    void removed(ServerLevel level, BlockPos p) {
        if (data.locked()) return;
        if (controls.remove(p) != null) data.setDirty();
        Station s = station(p);
        if (s == null) return;
        s.formed = false;
        for (var part : s.plan.claims()) claims.remove(pos(part),s);
        unbind(s);
        display(level,s,null);
    }

    private Check inspect(ServerLevel level, Station s) {
        return RelayStructure.inspect(s.plan,new Access() {
            public boolean inBounds(Pos p) {
                var real = pos(p);
                return !level.isOutsideBuildHeight(real) && level.getWorldBorder().isWithinBounds(real);
            }
            public boolean loaded(Chunk c) { return level.getChunkSource().getChunkNow(c.x(),c.z()) != null; }
            public boolean claimedByOther(Pos p) {
                var real = pos(p);
                var old = claims.get(real);
                return old != null && old != s || data.warehouse.station(real) != null || Singularity.claimed(level,real) || CriticalRing.claimed(level,real) || OrbitMachine.claimed(level,real);
            }
            public Observed readLoaded(Pos p) {
                BlockPos real = pos(p); var c = chunk(level,real);
                if (c == null) return null;
                var state = c.getBlockState(real);
                BlockKind kind = state.is(RELAY.get()) ? BlockKind.CONTROLLER : state.is(PORT.get()) ?
                        BlockKind.PORT : state.is(FRAME.get()) ? BlockKind.FRAME : BlockKind.OTHER;
                Facing front = state.hasProperty(FACING) ? Facing.valueOf(state.getValue(FACING).name()) : null;
                return new Observed(kind,front,kind == BlockKind.PORT &&
                        c.getBlockEntity(real,LevelChunk.EntityCreationType.CHECK) instanceof WarehousePort port && !port.isRemoved());
            }
        },s.formed ? PortFacingPolicy.EXACT : PortFacingPolicy.NORMALIZE_ON_FORM);
    }
    private static Role model(int role) {
        return switch(role) {
            case 1 -> Role.RELAY_INPUT; case 2 -> Role.RELAY_OUTPUT;
            case 3 -> Role.FLUID_INPUT; case 4 -> Role.FLUID_OUTPUT;
            default -> Role.UNBOUND;
        };
    }
    private void display(ServerLevel level,Station s,WormRoute r) {
        var c = chunk(level,s.control);
        if (c != null) {
            BlockState state = c.getBlockState(s.control);
            if (state.is(RELAY.get()) && state.getValue(FORMED) != s.formed){
                level.setBlock(s.control,state.setValue(FORMED,s.formed),Block.UPDATE_CLIENTS);
                if(s.formed)FormationFx.flash(level,s.control,0xffb14e);
            }
        }
        for (int i=0;i<2;i++) {
            var p = s.portPos(i);
            if (claims.get(p) != null && claims.get(p) != s || data.warehouse.station(p) != null || Singularity.claimed(level,p) || CriticalRing.claimed(level,p) || OrbitMachine.claimed(level,p)) continue;
            var near = chunk(level,p);
            if (near == null) continue;
            var state = near.getBlockState(p);
            if (!state.is(PORT.get())) continue;
            var next = state.setValue(ROLE,model(s.role(i,r)));
            if (s.formed) next = next.setValue(FACING,s.side(i));
            if (state != next) level.setBlock(p,next,Block.UPDATE_CLIENTS);
        }
        s.displayVersion = r == null ? -1 : r.version;
    }
    /** A nonce lives on the chosen vanilla barrel itself: a replacement at the same coordinates is not trusted. */
    static BarrelBlockEntity barrel(ServerLevel l, Station s, int i, ServerPlayer owner, boolean configure) {
        var p = s.portPos(i).relative(s.side(i)); var c = chunk(l,p);
        if (c==null || !l.getWorldBorder().isWithinBounds(p) || !MachineBoundary.permits(l,p)
                || (owner==null ? configure : !owner.mayBuild()||!l.mayInteract(owner,p))
                || !c.getBlockState(p).is(Blocks.BARREL)
                || !(c.getBlockEntity(p,LevelChunk.EntityCreationType.CHECK) instanceof BarrelBlockEntity b)
                || b.getClass() != BarrelBlockEntity.class || b.isRemoved()) return null;
        var safe = b.saveWithoutMetadata();
        if (safe.contains("LootTable") || !safe.getString("Lock").isEmpty()) return null;
        var saved = b.getPersistentData();
        if (!configure && (s.push[i] == null || !saved.hasUUID(TARGET) || !s.push[i].equals(saved.getUUID(TARGET)))) return null;
        return b;
    }
    private static int room(BarrelBlockEntity b,ItemStack item) {
        if (b == null || item.isEmpty()) return 0;
        for (int slot=0;slot<b.getContainerSize();slot++) {
            var old = b.getItem(slot);
            if (old.isEmpty() || ItemStack.isSameItemSameTags(old,item) &&
                    old.getCount() < Math.min(item.getMaxStackSize(),b.getMaxStackSize())) return slot+1;
        }
        return 0;
    }
    /** At most one small batch; never scans adjacent blocks or calls unknown export handlers. */
    private static int push(ServerLevel l,Station s,Anchor a,int i,ServerPlayer p,int remaining) {
        var barrel = barrel(l,s,i,p,false);
        if (barrel == null) return remaining;
        for (int j=0;j<a.buffer.getContainerSize() && remaining>0;j++) {
            var src = a.buffer.getItem(j);
            if (!MachineBoundary.mayHaul(src) || !s.accepts(i,key(src))) continue;
            int slot = room(barrel,src)-1;
            if (slot < 0) continue;
            int held = barrel.getItem(slot).getCount();
            int n = Math.min(Math.min(src.getMaxStackSize(),barrel.getMaxStackSize())-held,Math.min(remaining,src.getCount()));
            if (n <= 0) continue;
            var to = src.copyWithCount(held+n); var left = src.copyWithCount(src.getCount()-n);
            barrel.setItem(slot,to);
            a.buffer.setItem(j,left.isEmpty() ? ItemStack.EMPTY : left);
            barrel.setChanged();
            remaining -= n;
        }
        return remaining;
    }

    /** Both local and remote claims, owner and route are recomputed on every access; no chunk tickets. */
    static final class Flow {
        final ServerLevel aLevel,bLevel;
        final Station a,b;
        final WormRoute route;
        final ServerPlayer owner;
        final boolean joined;
        final boolean[] lane = new boolean[2];
        Flow(ServerLevel al,ServerLevel bl,Station a,Station b,WormRoute r,ServerPlayer who) {
            this.aLevel=al; this.bLevel=bl; this.a=a; this.b=b; this.route=r; this.owner=who;
            joined = ready(al,a,r.first,r,who) && ready(bl,b,r.second,r,who);
            if (joined) for (int i=0;i<2;i++) {
                int medium = a.media[i];
                lane[i] = medium != 0 && medium == b.media[i] && a.filter[i].equals(b.filter[i]);
            }
        }
        private static boolean ready(ServerLevel l, Station s, Anchor a,WormRoute r,ServerPlayer owner) {
            if (s == null || !s.enabled || !s.matches(a,r)) return false;
            var data = ApertureManager.get(l); var registry = data.relay;
            if (data.locked() || !registry.inspect(l,s).ok()) return false;
            for (var p : s.plan.claims()) if ((owner!=null&&!l.mayInteract(owner,pos(p))) || !MachineBoundary.permits(l,pos(p)) || registry.station(pos(p)) != s) return false;
            return true;
        }
        boolean permits(boolean fluid) {
            for (int i=0;i<2;i++) if (lane[i] && a.media[i] == (fluid ? 2 : 1)) return true;
            return false;
        }
        boolean accept(ItemStack stack) {
            for (int i=0;i<2;i++) if (lane[i] && a.media[i] == 1 && a.accepts(i,key(stack))) {
                var dst = route.items.forward ? b : a;
                if (dst.push[i] == null || room(barrel(route.items.forward ? bLevel : aLevel,dst,i,owner,false),stack) != 0)
                    return true;
            }
            return false;
        }
        boolean accept(FluidStack fluid) {
            if (!liquid(fluid)) return false;
            for (int i=0;i<2;i++) if (lane[i] && a.media[i] == 2 && a.accepts(i,key(fluid))) return true;
            return false;
        }
        void export() {
            if (!joined) return;
            var dst = route.items.forward ? b : a; var l = route.items.forward ? bLevel : aLevel;
            var anchor = route.items.forward ? route.second : route.first;
            // One shared budget across all automation faces, regardless of media configuration.
            int remaining = route.itemLimit() <= Rules.BATCH ? Rules.BATCH : route.itemLimit() / 2;
            for (int i=0;i<2 && remaining>0;i++) if (lane[i] && dst.role(i,route) == 2 && dst.push[i] != null)
                remaining = push(l,dst,anchor,i,owner,remaining);
        }
    }
    // The caller has checked both loaded endpoints. Exports still require a bound barrel nonce.
    static Flow automatedFlow(MinecraftServer server,Wormholes net,WormRoute r) {
        return flow(server,net,r,null,true);
    }
    static Flow observeFlow(MinecraftServer server,Wormholes net,WormRoute r,ServerPlayer owner) {
        return flow(server,net,r,owner,false);
    }
    private static Flow flow(MinecraftServer server,Wormholes net,WormRoute r,ServerPlayer owner,boolean synchronize) {
        ServerLevel al=net.level(server,r.first), bl=net.level(server,r.second);
        if (al == null || bl == null) return null;
        var ar = ApertureManager.get(al).relay; var br = ApertureManager.get(bl).relay;
        var a=ar.bound.get(r.first.id); var b=br.bound.get(r.second.id);
        if (a == null && b == null) return null;
        if (synchronize && a != null && a.displayVersion != r.version) ar.sync(al,a,r);
        if (synchronize && b != null && b.displayVersion != r.version) br.sync(bl,b,r);
        return new Flow(al,bl,a,b,r,owner);
    }
    private void sync(ServerLevel l,Station s,WormRoute r) {
        if (!r.id.equals(s.link)) { unbind(s); display(l,s,null); return; }
        if (!inspect(l,s).ok()) return;
        for (int i=0;i<2;i++) if (s.role(i,r) != 2 && s.push[i] != null) {
            s.push[i] = null;
            data.setDirty();
        }
        s.changed(); display(l,s,r);
    }

    record View(int status,int flags,int left,int right,int count,int amount,
                int x,int y,int z,int facing,int lastItems,int lastFluid,int free) {}
    private static boolean usable(ServerPlayer p, ServerLevel l, Station s) {
        if (!MachineBoundary.permits(l,s.control) || p.serverLevel()!=l || !l.getServer().isSameThread() || !p.isAlive() || p.isSpectator() || !p.mayBuild()
                || chunk(l,s.control)==null || !l.mayInteract(p,s.control)) return false;
        var center = Vec3.atCenterOf(s.control).add(Vec3.atLowerCornerOf(s.front.getNormal()).scale(.5));
        if (p.distanceToSqr(center)>25 || !l.getWorldBorder().isWithinBounds(s.control)) return false;
        var state = chunk(l,s.control).getBlockState(s.control);
        return state.is(RELAY.get()) && state.getValue(FACING)==s.front;
    }
    static Session open(ServerPlayer p,BlockPos c) {
        var l = p.serverLevel(); var data = ApertureManager.get(l); var registry=data.relay;
        var s=registry.controls.get(c);
        if (data.locked() || s==null || !usable(p,l,s)) return null;
        var a = data.at(s.back); var r = data.network.route(a);
        if (s.anchor != null && !s.matches(a,r)) registry.unbind(s);
        if (s.formed && registry.inspect(l,s).ok()) registry.display(l,s,r);
        return registry.new Session(l,s);
    }
    final class Session {
        final ServerLevel level;
        final Station s;
        Anchor local;
        long version,anchorVersion;
        Session(ServerLevel l, Station s) { this.level=l; this.s=s; capture(); }
        void capture() {
            local = data.at(s.back);
            version = s.version;
            anchorVersion = local==null?0:local.revision;
        }
        boolean valid(ServerPlayer p) {
            return !data.locked() && controls.get(s.control)==s && s.version==version && data.at(s.back)==local
                    && (local==null || local.revision==anchorVersion) && usable(p,level,s);
        }
        View view(ServerPlayer p) {
            if (!valid(p)) return null;
            Check check = inspect(level,s);
            var issue=check.first();
            boolean owned = local!=null && local.worm() && !local.natural();
            var route=owned?data.network.route(local):null;
            boolean linked=route!=null && !route.pending;
            boolean remote=false, mismatch=false;
            if (linked && s.matches(local,route)) {
                var other = route.first==local?route.second:route.first;
                ServerLevel dest = data.network.level(level.getServer(),other);
                if (dest!=null) {
                    var peer=ApertureManager.get(dest).relay.bound.get(other.id);
                    remote=peer!=null && peer.enabled && peer.matches(other,route);
                    if (remote) for (int i=0;i<2;i++)
                        if (s.media[i]!=peer.media[i] || !s.filter[i].equals(peer.filter[i])) mismatch=true;
                }
            }
            int flags=(check.ok()&&s.formed?1:0)|(s.anchor!=null?2:0)|(s.enabled?4:0)|(linked?8:0)
                    |(linked&&route.runnable?16:0)|(owned?32:0)|(!linked||route.items.paused?64:0)
                    |(!linked||route.liquid.paused?128:0)|(remote?256:0)|(!s.filter[0].isEmpty()?512:0)
                    |(!s.filter[1].isEmpty()?1024:0)|(s.push[0]!=null?2048:0)|(s.push[1]!=null?4096:0);
            int status = issue!=null ? switch(issue.failure()) {
                case UNLOADED -> 2; case CLAIMED -> 3; default -> 1;
            } : !s.formed ? 0 : local==null || !local.worm()?4:!owned?5:!linked?6:
                    s.anchor==null?7:!s.matches(local,route)?14:!s.enabled?8:!route.runnable?10:!remote?9:
                    mismatch?13:route.stopped()?11:12;
            if (status==12) {
                for (int i=0;i<2;i++) if (s.role(i,route)==2 && s.push[i]!=null) {
                    var b=barrel(level,s,i,p,false);
                    if (b==null || full(b)) status=15;
                }
                if (status==12 && (s.role(0,route)==4 || s.role(1,route)==4) && local.tank.amount()>=4000) status=16;
            }
            BlockPos problem=issue==null?BlockPos.ZERO:pos(issue.part().pos());
            int free=0;
            if (owned) for (int i=0;i<local.buffer.getContainerSize();i++) if (local.buffer.getItem(i).isEmpty()) free++;
            return new View(status,flags,s.role(0,route),s.role(1,route),
                    owned?Freight.quantity(local.buffer):0,owned?local.tank.amount():0,
                    problem.getX(),problem.getY(),problem.getZ(),s.front.get3DDataValue(),
                    linked?route.items.last:0,linked?route.liquid.last:0,free);
        }
        BuildPrinter.Blueprint printerPlan() {
            List<BuildPrinter.Cell> cells = new ArrayList<>();
            for (Part part : s.plan.parts()) {
                BlockPos at = pos(part.pos());
                if (part.kind() == Kind.CONTROLLER)
                    cells.add(BuildPrinter.Cell.existing(at, state -> state.is(RELAY.get())
                            && state.getValue(FACING) == s.front));
                else if (part.port()) {
                    Direction outward = dir(part.face());
                    var desired = PORT.get().defaultBlockState().setValue(FACING, outward);
                    cells.add(BuildPrinter.Cell.place(at, desired, state -> {
                        if (!state.is(PORT.get()) || state.getValue(FACING) != outward
                                || (state.getValue(ROLE) != Role.UNBOUND && claims.get(at) != s)) return false;
                        var loaded = chunk(level, at);
                        return loaded != null && loaded.getBlockEntity(at, LevelChunk.EntityCreationType.CHECK)
                                instanceof WarehousePort port && !port.isRemoved();
                    }));
                } else cells.add(BuildPrinter.Cell.place(at, FRAME.get().defaultBlockState()));
            }
            return new BuildPrinter.Blueprint(BuildPrinter.Kind.RELAY, 1, level, s.control, s.owner,
                    (p, target) -> {
                        if (data.locked() || controls.get(s.control) != s || !usable(p, level, s)) return false;
                        return ownPrinterCell(target);
                    }, cells);
        }
        private boolean ownPrinterCell(BlockPos at) {
            if (data.warehouse.station(at) != null || Singularity.claimed(level, at)
                    || CriticalRing.claimed(level, at) || OrbitMachine.claimed(level, at)
                    || (claims.get(at) != null && claims.get(at) != s)) return false;
            for (Direction face : Direction.values()) {
                Surface thisFace = new Surface(at, face);
                Anchor a = data.at(thisFace);
                if (a != null && (!thisFace.equals(s.back) || !a.worm() || a.natural())) return false;
                if (data.at(new Surface(at.relative(face), face.getOpposite())) != null) return false;
            }
            return true;
        }
        private boolean fail(ServerPlayer p,String msg) { Gate.note(p,msg); return false; }
        boolean action(ServerPlayer p,int button) {
            boolean both=button==RelayMenu.FORM_BIND;
            if (!valid(p)||!both&&(button<0||button>9))return false;
            if(both){
                if(s.formed||s.anchor!=null)return false;
                button=1;
            }
            var r=data.network.route(local);
            if (button==5 || button==2 && s.enabled) {
                if (s.anchor==null) return false;
                if (button==5) unbind(s); else s.enabled=false;
            } else {
                if (!inspect(level,s).ok()) return fail(p,"请核对缺件、朝向、冲突及区块载入");
                for (var part : s.plan.claims()) if (!level.mayInteract(p,pos(part))) return fail(p,"没有全部结构格位权限");
                if (button==0) {
                    for (var part : s.plan.claims()) claims.put(pos(part),s);
                    s.formed=true;
                } else {
                    if (!s.formed&&!both || local==null || !local.worm() || local.natural()
                            || !data.ready(level,local) || r==null || r.pending) return fail(p,"请先在 M 背面绑定一对已接通的虫洞");
                    if (button==1) {
                        if (s.anchor!=null || bound.containsKey(local.id)) return fail(p,"已被绑定");
                        if(both){
                            for(var part:s.plan.claims())claims.put(pos(part),s);
                            s.formed=true;
                        }
                        s.anchor=local.id; s.link=r.id; bound.put(local.id,s); s.enabled=false;
                    } else {
                        if (!s.matches(local,r) || s.enabled) return fail(p,"先绑定并撤销自动化授权再改配置");
                        if (button==2) {
                            if (s.media[0]==0 && s.media[1]==0) return fail(p,"两个侧口均已关闭");
                            for (int i=0;i<2;i++) if (s.push[i]!=null && (s.role(i,r)!=2 || barrel(level,s,i,p,false)==null))
                                return fail(p,"请先指定外侧相邻单木桶");
                            s.enabled=true;
                        } else {
                            int i=button==3||button==6||button==8?0:1;
                            if (button==3 || button==4) {
                                int next=(s.media[i]+1)%3;
                                if (!empty(level,r,p,s.media[i],next)) return fail(p,"请先排空两端涉及的物品或流体缓冲");
                                s.media[i]=next; s.filter[i]=""; s.push[i]=null;
                            } else if (button==6 || button==7) {
                                var v=p.getOffhandItem();
                                if (!empty(level,r,p,s.media[i],s.media[i])) return fail(p,"请先排空该路缓冲");
                                if (v.isEmpty()) s.filter[i]="";
                                else if (s.media[i]==1) s.filter[i]=key(v);
                                else if (s.media[i]==2 && v.is(Items.WATER_BUCKET)) s.filter[i]="minecraft:water";
                                else if (s.media[i]==2 && v.is(Items.LAVA_BUCKET)) s.filter[i]="minecraft:lava";
                                else return fail(p,"副手放匹配物品、水桶、熔岩桶；空副手清除");
                            } else {
                                if (s.role(i,r)!=2) return fail(p,"只有物品出口可主动推入木桶");
                                if (s.push[i]!=null) s.push[i]=null;
                                else {
                                    var b=barrel(level,s,i,p,true);
                                    if (b==null) return fail(p,"侧口外需一个可操作的普通木桶");
                                    s.push[i]=UUID.randomUUID();
                                    b.getPersistentData().putUUID(TARGET,s.push[i]);
                                    b.setChanged();
                                }
                            }
                        }
                    }
                }
            }
            s.changed(); data.setDirty();
            if (s.formed) display(level,s,r);
            capture(); return true;
        }
    }
    private boolean empty(ServerLevel l,WormRoute r,ServerPlayer p,int m1,int m2) {
        if (!data.network.check(l.getServer(),r,p)) return false;
        if ((m1==1 || m2==1) && (!r.first.buffer.isEmpty() || !r.second.buffer.isEmpty())) return false;
        return !(m1==2 || m2==2) || r.first.tank.amount()==0 && r.second.tank.amount()==0;
    }
    private static boolean full(BarrelBlockEntity b) {
        for (int j=0;j<b.getContainerSize();j++) {
            var stack=b.getItem(j);
            if (stack.isEmpty() || stack.getCount()<Math.min(stack.getMaxStackSize(),b.getMaxStackSize())) return false;
        }
        return true;
    }
}
