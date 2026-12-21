package dev.voidaperture;

import java.nio.file.Files;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import static dev.voidaperture.VoidAperture.*;

/**
 * Exactly one ledger per logical server. Upgraded anchors are indexed in their owning level,
 * but BOTH inventories, route clocks, recovery and accepted receipts are saved together here.
 * Never repurpose the classic same-level peer UUID for a dimensional target.
 */
final class Wormholes extends SavedData {
    static final String FILE = "void_aperture_wormholes";
    private record Node(ResourceKey<Level> dim, Anchor anchor, boolean recovery) {}
    private final Map<UUID,Node> nodes = new LinkedHashMap<>();
    private final Map<UUID,WormRoute> routes = new LinkedHashMap<>();
    private final Map<UUID,WormRoute> byAnchor = new HashMap<>();
    private final Map<UUID,UUID> selected = new HashMap<>();
    private boolean locked;
    private int schema = 1;
    // A spent nonce never becomes valid by copying the item or replaying its NBT.
    private final Map<UUID,CompoundTag> receipts = new LinkedHashMap<>();

    static Wormholes get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Wormholes::read, () -> {
            var n = new Wormholes();
            var file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE + ".dat");
            if (!Files.notExists(file)) n.freeze("Cannot decode cross-dimensional network; restore a backup.");
            return n;
        }, FILE);
    }
    private boolean freeze(String reason) {
        locked = true;
        LOG.error("Aperture network locked: {}", reason);
        return false;
    }
    boolean frozen() { return locked; }
    @Override public boolean isDirty() { return !locked && super.isDirty(); }

    // Restore the dimension's lookup indices without making a second copy of any stock.
    boolean attach(ServerLevel level, ApertureManager manager) {
        if (locked) return false;
        for (Node node : nodes.values()) if (node.dim == level.dimension()) {
            Anchor a = node.anchor;
            if (manager.find(a.id) != null || manager.recovery.containsKey(a.id)
                    || !node.recovery && manager.at(a.wall) != null)
                return freeze("Ambiguous migration for " + a.id + "; restore all dimensions together.");
        }
        boolean wasDirty = manager.isDirty();
        for (Node node : nodes.values()) if (node.dim == level.dimension()) {
            if (node.recovery) manager.recovery.put(node.anchor.id, node.anchor);
            else manager.add(node.anchor);
        }
        manager.setDirty(wasDirty);
        return true;
    }
    private void add(Node node) {
        Anchor a = node.anchor;
        if (!a.worm() || a.peer != null || a.natural() || node.recovery && !a.stocked()
                || nodes.putIfAbsent(a.id, node) != null) throw new IllegalStateException("Conflicting wormhole ID");
        a.buffer.addListener(ignored -> setDirty());
    }
    private void index(WormRoute r) {
        if (r.first.id.equals(r.second.id) || nodes.get(r.first.id).recovery
                || nodes.get(r.second.id).recovery || routes.putIfAbsent(r.id, r) != null
                || byAnchor.putIfAbsent(r.first.id, r) != null || byAnchor.putIfAbsent(r.second.id, r) != null)
            throw new IllegalStateException("Invalid wormhole pairing");
    }
    private void unlink(WormRoute route) {
        routes.remove(route.id);
        byAnchor.remove(route.first.id);
        byAnchor.remove(route.second.id);
        route.runnable = false;
        route.changed();
        setDirty();
    }
    void remove(Anchor a) {
        var n = nodes.get(a.id);
        if (n == null || n.anchor != a || n.recovery) throw new IllegalStateException("Stale wormhole");
        var route = byAnchor.get(a.id);
        if (route != null) unlink(route);
        selected.values().removeIf(a.id::equals);
        if (a.stocked()) nodes.put(a.id, new Node(n.dim, a, true));
        else nodes.remove(a.id);
        setDirty();
    }
    void cancel(ServerPlayer p) { selected.remove(p.getUUID()); }

    @Override public CompoundTag save(CompoundTag t) {
        if (locked) throw new IllegalStateException("Frozen wormholes");
        var ends = new ListTag();
        for (Node n : nodes.values()) {
            var e = new CompoundTag();
            e.putString("Dimension", n.dim.location().toString());
            e.put("Anchor", n.anchor.save());
            e.putBoolean("Recovery", n.recovery);
            ends.add(e);
        }
        var links = new ListTag();
        for (var r : routes.values()) links.add(r.save());
        t.putInt("Schema", schema);
        t.put("Nodes", ends);
        t.put("Routes", links);
        if (!receipts.isEmpty()) {
            var list = new ListTag();
            for (var entry : receipts.values()) list.add(entry.copy());
            t.put("Vials",list);
        }
        return t;
    }
    static Wormholes read(CompoundTag t) {
        int schema = t.getInt("Schema");
        if (schema != 1 && schema != 2 || !t.contains("Nodes", Tag.TAG_LIST) || !t.contains("Routes", Tag.TAG_LIST))
            throw new IllegalStateException("Unsupported wormhole data");
        var network = new Wormholes();
        network.schema = schema;
        var occupied = new HashSet<Map.Entry<ResourceKey<Level>,Surface>>();
        for (Tag entry : t.getList("Nodes", Tag.TAG_COMPOUND)) {
            var item = (CompoundTag)entry;
            var dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(item.getString("Dimension")));
            var a = Anchor.read(item.getCompound("Anchor"));
            if (schema == 1 && a.worm() && a.tier().bulk()) throw new IllegalStateException("Tier requires schema 2");
            boolean frozen = item.getBoolean("Recovery");
            if (!frozen && !occupied.add(Map.entry(dim, a.wall))) throw new IllegalStateException("Overlapping wormholes");
            network.add(new Node(dim, a, frozen));
        }
        for (Tag entry : t.getList("Routes", Tag.TAG_COMPOUND)) {
            var item = (CompoundTag)entry;
            var r = new WormRoute(item.getUUID("Id"), network.nodes.get(item.getUUID("A")).anchor,
                    network.nodes.get(item.getUUID("B")).anchor);
            r.load(item);
            network.index(r);
        }
        for (Tag item : t.getList("Vials", Tag.TAG_COMPOUND)) {
            CompoundTag record=(CompoundTag)item;
            if (decode(record)==null || network.receipts.put(record.getUUID("Receipt"),record.copy())!=null)
                throw new IllegalStateException("Invalid sealed vial");
        }
        if (!network.save(new CompoundTag()).equals(t)) throw new IllegalStateException("Lossy wormhole read");
        network.setDirty(false);
        return network;
    }

    private boolean usable(MinecraftServer server, Anchor a, ServerPlayer owner) {
        Node n = nodes.get(a.id);
        if (n == null || n.recovery || n.anchor != a || owner == null
                || !owner.isAlive() || owner.isSpectator() || !owner.mayBuild() || owner.getServer() != server) return false;
        ServerLevel level = server.getLevel(n.dim);
        if (level == null || !a.wall.loaded(level) || !level.shouldTickBlocksAt(a.wall.chunk())
                || !level.mayInteract(owner, a.wall.pos())) return false;
        return ApertureManager.get(level).ready(level, a);
    }
    WormRoute route(Anchor a) { return a != null ? byAnchor.get(a.id) : null; }
    ServerLevel level(MinecraftServer server, Anchor a) {
        var node = nodes.get(a.id);
        return node == null || node.anchor != a || node.recovery ? null : server.getLevel(node.dim);
    }
    static ServerPlayer online(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) return player;
        for (ServerLevel level : server.getAllLevels())
            for (ServerPlayer candidate : level.players()) if (candidate.getUUID().equals(id)) return candidate;
        return null;
    }
    ServerPlayer operator(MinecraftServer server,WormRoute route){
        if(route==null||locked)return null;
        for(var p:server.getPlayerList().getPlayers()){
            if((p.serverLevel()==level(server,route.first)||p.serverLevel()==level(server,route.second))&&check(server,route,p))return p;
        }
        return null;
    }
    boolean check(MinecraftServer server, WormRoute route, ServerPlayer p) {
        return !locked && usable(server, route.first, p) && usable(server, route.second, p)
                && !locked && routes.get(route.id) == route;
    }
    TerminalRoutes.Target terminalTarget(ServerPlayer player, net.minecraft.core.BlockPos terminal, UUID preferred) {
        var server = player.serverLevel().getServer();
        if (!server.isSameThread() || locked || !player.isAlive() || player.isSpectator() || !player.mayBuild()) return null;
        TerminalRoutes.Target found = null;
        for (WormRoute route : List.copyOf(routes.values())) {
            if (preferred != null && !preferred.equals(route.id) || route.pending) continue;
            // A local pair has no remote dimension for the terminal.
            if(level(server,route.first)==level(server,route.second))continue;
            Anchor local = level(server,route.first) == player.serverLevel() ? route.first
                    : level(server,route.second) == player.serverLevel() ? route.second : null;
            if (local == null || local.wall.pos().distSqr(terminal) > 25 || !check(server,route,player)) continue;
            Anchor remote = local == route.first ? route.second : route.first;
            var destination = level(server,remote);
            if (destination == null || found != null) return null;
            found = new TerminalRoutes.Target(route.id,local.id,remote.id,destination.dimension(),remote.wall.pos());
        }
        return found;
    }

    static void tick(MinecraftServer server) {
        get(server).advance(server, id -> online(server,id));
    }
    void advance(MinecraftServer server, Function<UUID,ServerPlayer> players) {
        if (locked || !server.isSameThread()) return;
        for (var route : List.copyOf(routes.values())) {
            if (routes.get(route.id) != route) continue;
            var owner = players.apply(route.first.owner);
            if(owner==null)owner=players.apply(route.second.owner);
            if(!check(server,route,owner))owner=operator(server,route);
            route.runnable = owner!=null;
            if (!route.runnable) continue;
            if (route.pending) {
                route.pending = false;
                route.changed();
                setDirty();
            }
            var flow = Relay.flow(server,this,route,owner);
            if (!route.stopped()) {
                route.advance(flow);
                setDirty();
            }
            if (flow != null && server.overworld().getGameTime()%10==0) flow.export();
        }
    }

    record View(int flags, int amount, int fluidId, int lastItems, int lastFluid, int capacity, int effectiveLimit) {}
    static View view(ServerLevel level, Anchor a,UUID actor) {
        var n = get(level.getServer());
        var route = n.byAnchor.get(a.id);
        boolean linked = route != null && !route.pending;
        boolean first = linked && route.first == a;
        int flags = 1 | (a.tier() == WormTier.BASIC ? 0 : 2) | (linked ? 4 : route != null ? 8 : 0)
                | (linked && route.runnable ? 16 : 0)
                | (linked && first == route.items.forward ? 32 : 0)
                | (linked && first == route.liquid.forward ? 64 : 0)
                | (!linked || route.items.paused ? 128 : 0)
                | (!linked || route.liquid.paused ? 256 : 0)
                | (a.id.equals(n.selected.get(actor)) ? 512 : n.selected.containsKey(actor) && route==null ? 4096 : 0);
        return new View(flags, a.tank.amount(), a.tank.amount() == 0 ? 0 :
                BuiltInRegistries.FLUID.getId(a.tank.contents().getFluid()),
                linked ? route.items.last : 0, linked ? route.liquid.last : 0, a.tier().slots,
                linked ? route.itemLimit() : 0);
    }
    static int state(ServerLevel level, Anchor a) {
        var r = get(level.getServer()).byAnchor.get(a.id);
        if (r == null) return 0;
        if (r.pending || !r.runnable) return 5;
        if (r.stopped()) return 3;
        return (r.first == a) == (r.items.paused ? r.liquid.forward : r.items.forward) ? 1 : 2;
    }

    static boolean valid(ServerPlayer p, ServerLevel level, Anchor a, long revision) {
        if (a == null || !a.worm() || level == null || !level.getServer().isSameThread() || p.serverLevel() != level
                || !p.isAlive() || p.isSpectator() || !p.mayBuild() || a.revision != revision)
            return false;
        var center = Vec3.atCenterOf(a.wall.pos()).add(Vec3.atLowerCornerOf(a.wall.face().getNormal()).scale(.5));
        return p.distanceToSqr(center) <= 25 && level.mayInteract(p, a.wall.pos())
                && ApertureManager.get(level).ready(level, a);
    }
    static void note(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text)); }
    static void upgrade(ServerPlayer p, Anchor a) {
        var level = p.serverLevel();
        var data = ApertureManager.get(level);
        var hand = p.getMainHandItem();
        if (data.locked() || a == null || !hand.is(WORM_UPGRADE.get()) || !p.mayBuild() || p.isSpectator()
                || !p.isAlive() || !data.ready(level,a)
                || !a.wall.equals(Surface.aim(p))) { note(p,"请对准人工锚面"); return; }
        if (a.worm()) { note(p,"已升级，不重复消耗"); return; }
        if(!a.mode.freight()){note(p,"只有物品洞可以升级为跨维虫洞");return;}
        if (!a.wall.complete(level)) { note(p,"升级虫洞需要完整方块表面"); return; }
        var s = data.warehouse.station(a.wall.pos());
        if (!a.paused || a.peer != null || s != null && a.id.equals(s.anchor)) {
            note(p,"先暂停、解除原链接及货栈绑定，原物品保留"); return;
        }
        create(level, data, a, false);
        data.selected.values().removeIf(a.id::equals);
        if (!p.isCreative()) hand.shrink(1);
        note(p,"原锚已升级 · 空手右击管理，两端分别登记，可跨维");
    }
    static void create(ServerLevel level, ApertureManager data, Anchor a, boolean expanded) {
        create(level,data,a,expanded ? WormTier.EXPANDED : WormTier.BASIC);
    }
    static void create(ServerLevel level, ApertureManager data, Anchor a, WormTier tier) {
        if (!data.live(a) || a.worm() || a.natural() || a.peer != null || tier != WormTier.BASIC && !a.buffer.isEmpty())
            throw new IllegalStateException("Invalid wormhole upgrade");
        a.tank = new WormTank();
        a.paused = true;
        a.broken = false;
        a.source = false;
        if (tier != WormTier.BASIC) a.buffer = new SimpleContainer(tier.slots);
        if (tier.bulk()) data.network.schema = 2;
        data.network.add(new Node(level.dimension(), a, false));
        data.network.setDirty();
        data.changed(a, null);
    }

    static boolean bulkAllowed(ServerPlayer p, ServerLevel level, Anchor a, long revision) {
        if (!valid(p,level,a,revision) || !a.tier().bulk()) return false;
        var net = get(level.getServer());
        if (net.locked) return false;
        var route = net.route(a);
        return route == null || (route.first == a) == route.items.forward;
    }

    static void promote(ServerPlayer p, Anchor a, WormTier expected) {
        var level = p.serverLevel(); var net = get(level.getServer());
        if (!WormTier.EXPERIMENTAL || !valid(p,level,a,a.revision) || a.tier() != expected) return;
        var next = expected.next(); var route = net.route(a);
        if (next == null || net.locked || route != null && !route.stopped()) {
            note(p,"高阶升级需先暂停两路；原有货物、液体和连线可保留"); return;
        }
        if (next == WormTier.WIDE && !WormUpgradeCost.whiteReady(p)) {
            note(p,"需本维度有运行中的白洞"); return;
        }
        var inventory = p.getInventory();
        var cost = WormUpgradeCost.forTier(next);
        if (!cost.pay(inventory)) { note(p,cost.hint()); return; }
        var bigger = new SimpleContainer(next.slots);
        for (int i=0;i<a.buffer.getContainerSize();i++) bigger.setItem(i,a.buffer.getItem(i).copy());
        a.buffer = bigger;
        bigger.addListener(ignored -> net.setDirty());
        net.schema = 2;
        if (route != null) route.changed(); else a.revision++;
        net.setDirty();
        note(p,"本端升级为 "+next.slots+" 格；原账保留。线路能力以两端较低者为准。");
    }

    static void action(ServerPlayer p, Anchor a, int button) {
        var level = p.serverLevel();
        if (a == null || button < 0 || button > 8 || !valid(p, level, a, a.revision)) return;
        var net = get(level.getServer());
        var route = net.byAnchor.get(a.id);
        if (button == 0) { net.link(p, a); return; }
        if (button == 6 || button == 7) {
            if (!a.tank.bucket(p, button == 6)) { note(p,"需主手单只普通桶、同种液体，完整收付 1000 mB"); return; }
            net.setDirty();
            note(p, "本机液罐 " + a.tank.amount() + " / 4000 mB");
            return;
        }
        if (button == 8) {
            if (route != null && !route.stopped() || a.stocked() || a.buffer.getContainerSize() != 9) {
                note(p, "仅限未扩容、双停、空仓和空罐"); return;
            }
            int chest = -1, shard = -1;
            var inventory = p.getInventory();
            for (int i = 0; i < inventory.items.size(); i++) {
                var item = inventory.getItem(i);
                if (CrystalMenu.chest(item)) chest = i;
                if (item.is(STABLE.get()) && !item.hasTag()) shard = i;
            }
            if (!p.isCreative()) {
                if (chest < 0 || shard < 0) { note(p,"需要无标签普通木箱和稳定碎片各 1"); return; }
                inventory.removeItem(chest, 1);
                inventory.removeItem(shard, 1);
                inventory.setChanged();
            }
            a.buffer = new SimpleContainer(18);
            a.buffer.addListener(ignored -> net.setDirty());
            a.revision++;
            net.setDirty();
            note(p,"本机已扩至 18 格，不增加吞吐量");
            return;
        }
        if (route == null) { note(p,"请先选定两个虫洞端点"); return; }
        if (button == 5) {
            if (!route.stopped()) { note(p,"请先暂停两路"); return; }
            net.unlink(route);
            note(p,"连接或意向已解除，各端本机仓和罐保留");
            return;
        }
        if (route.pending) { note(p,"待两端自然加载后核准"); return; }
        var lane = button == 1 || button == 3 ? route.items : route.liquid;
        if (button <= 2) {
            if (lane.paused && !net.check(level.getServer(), route, p)) { note(p,"两端可运行后再启用"); return; }
            lane.paused = !lane.paused;
            note(p, (button == 1 ? "物品" : "流体") + (lane.paused ? "已暂停" : "已启用"));
        } else {
            if (!lane.paused || !net.check(level.getServer(), route, p)
                    || (button == 3 ? !route.first.buffer.isEmpty() || !route.second.buffer.isEmpty()
                            : route.first.tank.amount() != 0 || route.second.tank.amount() != 0)) {
                note(p,"此路暂停并清空两端对应缓冲，且两端可运行才可反向"); return;
            }
            lane.forward = !lane.forward;
            note(p,"仅此路反向，仍暂停");
        }
        route.changed();
        net.setDirty();
    }
    private void link(ServerPlayer p, Anchor a) {
        if (byAnchor.containsKey(a.id)) { note(p,"端点已有连接或意向"); return; }
        var start = selected.get(p.getUUID());
        if (start == null) {
            selected.put(p.getUUID(), a.id);
            note(p,"首端已选 · 默认物出液入。再选另一只虫洞（可跨维），/va cancel 取消");
            return;
        }
        if (start.equals(a.id)) { selected.remove(p.getUUID()); note(p,"已取消首端登记"); return; }
        var n = nodes.get(start);
        if (n == null || n.recovery
                || byAnchor.containsKey(n.anchor.id)) { selected.remove(p.getUUID(),start); note(p,"首端已失效，请重新登记空闲虫洞"); return; }
        var route = new WormRoute(UUID.randomUUID(), n.anchor, a);
        index(route);
        route.runnable = check(p.getServer(), route, p);
        if (!routes.containsKey(route.id)) { note(p,"端点失效，请检查宿主"); return; }
        selected.remove(p.getUUID(),start);
        route.pending = !route.runnable;
        route.changed();
        setDirty();
        note(p, route.pending ? "只登记了意向 · 端点未就绪，不扣货，不强载" : "虫洞接通 · 首端送物、此端送液");
    }

    static int execute(ServerPlayer p, Anchor a, String op) {
        var level = p.serverLevel();
        if (!valid(p,level,a,a.revision)) return 0;
        var net = get(level.getServer());
        var route = net.byAnchor.get(a.id);
        switch (op) {
            case "open" -> p.openMenu(new SimpleMenuProvider((id,inv,player) -> new WormMenu(id,inv,level,a),
                    Component.literal("虫洞物流")));
            case "link" -> action(p,a,0);
            case "unlink" -> action(p,a,5);
            case "pause", "resume" -> {
                boolean pause = op.equals("pause");
                if (route == null || route.pending || !pause && !net.check(level.getServer(),route,p)) {
                    note(p,"尚未接通或两端不可运行"); return 0;
                }
                route.items.paused = route.liquid.paused = pause;
                route.changed();
                net.setDirty();
                note(p, pause ? "两路已暂停" : "两路已运行");
            }
            case "status" -> note(p, "虫洞 " + a.id + " · 本机 " + Freight.quantity(a.buffer) + " 件 / " +
                    a.tank.amount() + " mB · " + (route == null ? "未配对" : route.pending ? "意向等待" :
                    !route.runnable ? "等待两端加载及可操作玩家在线" : route.stopped() ? "已暂停" : "运行中"));
            case "remove" -> {
                if (route != null || a.stocked() || !p.isCreative() && p.getInventory().getFreeSlot() < 0) {
                    note(p,"先暂停解链、清空本机仓与罐，并留一个背包空位"); return 0;
                }
                var result = new ItemStack(WORM_PORTABLE.get());
                if (a.tier() == WormTier.EXPANDED) result.getOrCreateTag().putBoolean("Expanded", true);
                if (a.tier().bulk()) result.getOrCreateTag().putInt("WormSlots", a.tier().slots);
                ApertureManager.get(level).detach(a);
                if (!p.isCreative()) p.getInventory().add(result);
                note(p,"已回收便携式虫洞，重新放置时分配新 ID");
            }
            default -> { return 0; }
        }
        return 1;
    }
    private static WormVial.Sample decode(CompoundTag record) {
        if (record==null) return null;
        var sample = new ItemStack(WORM_VIAL.get());
        sample.setTag(record.copy());
        return WormVial.inspect(sample,WORM_VIAL.get());
    }
    private int issue(ServerPlayer p, Anchor a) {
        UUID receipt;
        do { receipt=UUID.randomUUID(); } while (receipts.containsKey(receipt));
        int n=WormVial.claim(p,p.getUUID(),a.tank,WORM_VIAL.get(),receipt);
        if (n>0) {
            receipts.put(receipt,p.getMainHandItem().getTag().copy());
            setDirty();
        }
        return n;
    }
    void vial(ServerPlayer p, Anchor a) {
        if (!valid(p,p.serverLevel(),a,a.revision)) return;
        ItemStack item=p.getMainHandItem();
        int n=0;
        if (!item.hasTag()) n=issue(p,a);
        else {
            var sample=WormVial.inspect(item,WORM_VIAL.get());
            if (sample!=null) {
                n=WormVial.deposit(p,p.getUUID(),a.tank,WORM_VIAL.get(),decode(receipts.get(sample.receipt())));
                if (n>0) {
                    receipts.remove(sample.receipt());
                    setDirty();
                }
            }
        }
        note(p,n>0?"折相量筒已整笔转移 "+n+" mB":"仅凭有效量筒整笔收付，检查容量、流体和凭证");
    }
    int recover(ServerPlayer p, ApertureManager data, Anchor a) {
        var node = nodes.get(a.id);
        if (locked || node == null || node.anchor != a || !node.recovery || p.isSpectator() || !p.isAlive() || !p.mayBuild()
                || p.serverLevel().dimension() != node.dim || data.recovery.get(a.id) != a) return 0;
        int items = 0;
        for (int i = 0; i < a.buffer.getContainerSize(); i++) {
            var stack = a.buffer.getItem(i);
            if (stack.isEmpty()) continue;
            int free = p.getInventory().getFreeSlot();
            if (free < 0) break;
            items += stack.getCount();
            p.getInventory().setItem(free, a.buffer.removeItemNoUpdate(i));
        }
        int fluid = p.getMainHandItem().is(WORM_VIAL.get()) ? issue(p,a) : a.tank.bucket(p,false) ? 1000 : 0;
        if (items + fluid > 0) {
            p.getInventory().setChanged();
            setDirty();
        }
        if (!a.stocked()) {
            data.recovery.remove(a.id);
            nodes.remove(a.id);
        }
        note(p,"已领 " + items + " 件 / " + fluid + " mB；剩 " + Freight.quantity(a.buffer) + " 件 / "
                + a.tank.amount() + " mB。整桶用主手空桶，余量用空折相量筒。");
        return 1;
    }
}
