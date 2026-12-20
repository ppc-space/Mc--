package dev.voidaperture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.function.BiPredicate;

import dev.voidaperture.hollow.HollowGate;
import dev.voidaperture.projection.ProjectionRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Fixed, server-derived build plans. No custom ItemStack/BlockEntity NBT goes into the world. */
@Mod.EventBusSubscriber(modid = VoidAperture.ID)
public final class BuildPrinter {
    static final int INTERVAL = 5;
    static final int MAX_JOBS = 8;
    static final int MAX_CELLS = 4096;
    // Fail-closed proof-of-concept until separately verified under normal & abrupt saves.
    static final boolean AVAILABLE = Boolean.getBoolean("va.experimentalMultiblockPrinter");
    private static final Map<MinecraftServer, RuntimeState> SERVERS = new WeakHashMap<>();

    enum Kind { WAREHOUSE, RELAY, RING, SINGULARITY, ORBIT }
    enum Policy { PLACE, EXISTING, CLEAR, UNCLAIMED }

    /** 'matches' permits cosmetic/normal operational states, never permission checks. */
    record Cell(BlockPos pos, Policy policy, BlockState expected,
                java.util.function.Predicate<BlockState> matches) {
        Cell {
            pos = pos.immutable();
            Objects.requireNonNull(policy);
            if (policy == Policy.PLACE && (expected == null || expected.isAir()
                    || !(expected.getBlock().asItem() instanceof BlockItem)))
                throw new IllegalArgumentException("Printable cell needs a real block item");
            if ((policy == Policy.PLACE || policy == Policy.EXISTING) && matches == null)
                throw new IllegalArgumentException("Missing state predicate");
        }
        static Cell place(BlockPos at, BlockState wanted) { return place(at, wanted, wanted::equals); }
        static Cell place(BlockPos at, BlockState wanted, java.util.function.Predicate<BlockState> matches) {
            return new Cell(at, Policy.PLACE, wanted, matches);
        }
        static Cell existing(BlockPos at, java.util.function.Predicate<BlockState> matches) {
            return new Cell(at, Policy.EXISTING, null, matches);
        }
        static Cell clear(BlockPos at) { return new Cell(at, Policy.CLEAR, null, null); }
        Item material() { return expected.getBlock().asItem(); }
    }

    /** A future adapter must validate core identity and its own claims, not merely matching block IDs. */
    record Blueprint(Kind kind, int template, ServerLevel level, BlockPos core, UUID owner,
                     BiPredicate<ServerPlayer, BlockPos> actorAllowed,
                     List<Cell> cells, java.util.function.Predicate<BlockPos> foreignClaim) {
        Blueprint(Kind kind, int template, ServerLevel level, BlockPos core, UUID owner,
                  BiPredicate<ServerPlayer, BlockPos> actorAllowed,List<Cell> cells) {
            this(kind,template,level,core,owner,actorAllowed,cells,null);
        }
        Blueprint {
            core = core.immutable();
            var anchor = core;
            cells = List.copyOf(cells);
            if (cells.isEmpty() || cells.size() > MAX_CELLS ||
                    cells.stream().map(Cell::pos).distinct().count() != cells.size() ||
                    cells.stream().noneMatch(c -> c.pos.equals(anchor) && c.policy == Policy.EXISTING))
                throw new IllegalArgumentException("Invalid fixed printer plan");
        }
        Key key() { return new Key(level.dimension().location().toString(), core); }
    }

    enum Status { OFF, READY, NEED_MATERIALS, BLOCKED, NOT_LOADED, DENIED, RUNNING, PAUSED, DONE, FROZEN, BUSY }
    record Bill(Status status, BlockPos location, Map<Item, Integer> required, Map<Item, Integer> inBag,
                List<Cell> missing, int matched) {
        int count(Item item, boolean owned) { return (owned ? inBag : required).getOrDefault(item, 0); }
    }
    record View(Status status, int missing, int matched, int placed, boolean preview,
                int missingFrames, int framesHeld, int missingPorts, int portsHeld) {}

    private record Key(String dimension, BlockPos core) {}
    private static final class Job {
        Blueprint plan;
        final Path journal;
        Status status = Status.RUNNING;
        int placed;
        final Set<BlockPos> credited = new HashSet<>();
        PrinterRecovery.Seal seal;
        long next;
        Job(Blueprint plan, Path journal) { this.plan = plan; this.journal = journal; }
    }
    private static final class RuntimeState {
        boolean normalShutdown;
        final Map<Key,UUID> seenClean = new LinkedHashMap<>(32,.75f,true) {
            @Override protected boolean removeEldestEntry(Map.Entry<Key,UUID> e){return size()>128;}
        };
        final Map<Key, Job> jobs = new HashMap<>();
        final Map<UUID, Key> owners = new HashMap<>();
        final Map<Key, Key> reserved = new HashMap<>();
        final Map<UUID, Blueprint> preview = new HashMap<>();
        final Map<Key, UUID> beganHere = new HashMap<>();
    }

    private static RuntimeState runtime(ServerLevel level) {
        return SERVERS.computeIfAbsent(level.getServer(), ignored -> new RuntimeState());
    }

    private static boolean allowed(Blueprint b, ServerPlayer p) {
        return p != null && p.serverLevel() == b.level
                && b.level.getServer().isSameThread() && p.isAlive() && !p.isSpectator() && !(p instanceof net.minecraftforge.common.util.FakePlayer) && p.mayBuild()
                && b.actorAllowed.test(p, b.core);
    }

    private static boolean blocked(Blueprint b,BlockPos at){
        return b.foreignClaim==null?ProjectionClaims.blocked(b.level,at):b.foreignClaim.test(at);
    }

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    /** Read-only counterpart, independent of the experimental printer toggle or job state.
     * Chunk availability is checked before any per-cell world-state or adapter matcher read. */
    static boolean canViewLayers(Blueprint b,ServerPlayer p){
        return loaded(b.level,b.core)&&allowed(b,p);
    }
    static LayerBlueprintGrid.Health layerHealth(Blueprint b,ServerPlayer p,Cell c){
        var l=b.level;
        var at=c.pos;
        if(c.policy==Policy.UNCLAIMED)return LayerBlueprintGrid.Health.EMPTY;
        if(l.isOutsideBuildHeight(at)||!l.getWorldBorder().isWithinBounds(at)
                ||reservedByOther(l,at,b.core))return LayerBlueprintGrid.Health.PROTECTED;
        if(!loaded(l,at))return LayerBlueprintGrid.Health.UNLOADED;
        if(!l.mayInteract(p,at)||!MachineBoundary.permits(l,at)||b.foreignClaim!=null&&b.foreignClaim.test(at))
            return LayerBlueprintGrid.Health.PROTECTED;
        BlockState seen=l.getBlockState(at);
        boolean dryAir=seen.isAir()&&seen.getFluidState().isEmpty();
        if(c.policy==Policy.CLEAR){
            if(blocked(b,at))return LayerBlueprintGrid.Health.PROTECTED;
            return dryAir?LayerBlueprintGrid.Health.CLEAR:LayerBlueprintGrid.Health.OBSTRUCTED;
        }
        if(c.matches.test(seen)){
            if(c.policy==Policy.PLACE&&b.foreignClaim==null&&ProjectionClaims.blocked(l,at)&&!b.actorAllowed.test(p,at))
                return LayerBlueprintGrid.Health.PROTECTED;
            // Some previously unbound ports are normalized on form. The drawing nevertheless
            // says which direction will be required, without changing print/formation acceptance.
            if(c.expected!=null&&LayerBlueprintMenu.face(c.expected)!=0
                    &&LayerBlueprintMenu.face(c.expected)!=LayerBlueprintMenu.face(seen))return LayerBlueprintGrid.Health.WRONG;
            return LayerBlueprintGrid.Health.MATCH;
        }
        if(blocked(b,at))return LayerBlueprintGrid.Health.PROTECTED;
        if(c.policy==Policy.EXISTING)return dryAir?LayerBlueprintGrid.Health.MANUAL:LayerBlueprintGrid.Health.WRONG;
        return dryAir?LayerBlueprintGrid.Health.MISSING:LayerBlueprintGrid.Health.WRONG;
    }

    static Bill audit(Blueprint b, ServerPlayer p) {
        if (!allowed(b,p)) return new Bill(Status.DENIED,b.core,Map.of(),Map.of(),List.of(),0);
        var level = b.level;
        var need = new LinkedHashMap<Item,Integer>();
        var supply = new LinkedHashMap<Item,Integer>();
        for (ItemStack stack : p.getInventory().items)
            if (plainBlock(stack)) supply.merge(stack.getItem(),stack.getCount(),Integer::sum);
        var missing = new ArrayList<Cell>();
        int matched = 0;
        Status first = Status.READY;
        BlockPos problem = b.core;
        var runtime = runtime(level);
        var key = b.key();
        for (Cell c : b.cells) {
            if (c.policy == Policy.UNCLAIMED) continue;
            var reservation = runtime.reserved.get(new Key(key.dimension,c.pos));
            Status cell = Status.READY;
            if (reservation != null && !key.equals(reservation)) cell = Status.BLOCKED;
            else if (!loaded(level,c.pos)) cell = Status.NOT_LOADED;
            else if (level.isOutsideBuildHeight(c.pos) || !level.getWorldBorder().isWithinBounds(c.pos)
                    || !MachineBoundary.permits(level,c.pos) || !level.mayInteract(p,c.pos))
                cell = Status.DENIED;
            else if (b.foreignClaim != null && b.foreignClaim.test(c.pos)) cell = Status.BLOCKED;
            else {
                BlockState have = level.getBlockState(c.pos);
                if (c.policy == Policy.CLEAR) {
                    if (!have.isAir() || !have.getFluidState().isEmpty() || blocked(b,c.pos)) cell = Status.BLOCKED;
                } else if (c.matches.test(have)) {
                    if (b.foreignClaim == null && c.policy == Policy.PLACE && ProjectionClaims.blocked(level,c.pos)
                            && !b.actorAllowed.test(p,c.pos)) cell = Status.BLOCKED;
                    else matched++;
                }
                else if (c.policy != Policy.PLACE || !have.isAir() || !have.getFluidState().isEmpty() || ProjectionClaims.blocked(level,c.pos))
                    cell = Status.BLOCKED;
                else {
                    missing.add(c);
                    need.merge(c.material(),1,Integer::sum);
                }
            }
            if (cell != Status.READY && first == Status.READY) {
                first = cell;
                problem = c.pos;
            }
        }
        if (first == Status.READY)
            first = missing.isEmpty() ? Status.DONE :
                    need.entrySet().stream().allMatch(e -> supply.getOrDefault(e.getKey(),0)>=e.getValue())
                    ? Status.READY : Status.NEED_MATERIALS;
        return new Bill(first,problem,need,supply,List.copyOf(missing),matched);
    }

    static boolean plainBlock(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem && !stack.hasTag()
                && !ProjectionRules.isVirtual(stack) && !HollowGate.isExclusive(stack)
                // Forge extension capabilities can be serialized even without an ItemStack tag.
                && !stack.serializeNBT().contains("ForgeCaps");
    }

    private static Path path(Blueprint plan) {
        return PrinterRecovery.path(plan.level,plan.core);
    }

    private static void write(Path path, String line, boolean create) throws IOException {
        Files.createDirectories(path.getParent());
        try (FileChannel channel = create
                ? FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
                : FileChannel.open(path, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            ByteBuffer bytes = StandardCharsets.UTF_8.encode(line + "\n");
            while (bytes.hasRemaining()) channel.write(bytes);
            channel.force(true);
        }
    }

    static View view(Blueprint b, ServerPlayer p) {
        if (!AVAILABLE || !allowed(b,p)) return new View(Status.OFF,0,0,0,false,0,0,0,0);
        var r = runtime(b.level);
        Bill report = audit(b,p);
        Job j = r.jobs.get(b.key());
        var recovery=PrinterRecovery.get(b.level);
        if(!recovery.valid())return new View(Status.FROZEN,0,0,0,false,0,0,0,0);
        var sealed = recovery.at(b.core);
        Status s;
        if(j!=null){
            if(j.plan.kind!=b.kind||j.plan.template!=b.template){s=Status.BUSY;}
            else if((j.status==Status.BLOCKED||j.status==Status.DENIED||j.status==Status.NOT_LOADED
                    ||j.status==Status.NEED_MATERIALS)&&ready(j,report)){s=Status.PAUSED;}
            else{s=j.status;}
        }else if(sealed!=null){
            if(sealed.kind()!=b.kind||sealed.template()!=b.template){s=Status.BUSY;}
            else if(!observedClean(r,b,sealed)||report.status==Status.DONE){s=Status.FROZEN;}
            else if(report.status==Status.READY){s=matches(sealed,b,p)?Status.PAUSED:Status.FROZEN;}
            else{s=report.status;}
        }else if(!Files.notExists(path(b))&&!r.beganHere.containsKey(b.key())){s=Status.FROZEN;}
        else{s=r.owners.containsKey(p.getUUID())?Status.BUSY:report.status;}
        Item frame = WarehouseBlocks.FRAME.get().asItem(), port = WarehouseBlocks.PORT.get().asItem();
        return new View(s,report.missing.size(),report.matched,j == null ? (sealed!=null?sealed.placed():0) : j.placed,r.preview.get(p.getUUID())!=null && r.preview.get(p.getUUID()).key().equals(b.key()) && r.preview.get(p.getUUID()).template==b.template,
                report.count(frame,false),report.count(frame,true),report.count(port,false),report.count(port,true));
    }

    static boolean preview(Blueprint b, ServerPlayer p) {
        if (!AVAILABLE || !allowed(b,p)) return false;
        var state = runtime(b.level);
        Blueprint previous = state.preview.get(p.getUUID());
        if (previous != null && previous.key().equals(b.key()) && previous.template==b.template) state.preview.remove(p.getUUID());
        else {
            state.preview.put(p.getUUID(),b);
            show(b,p,audit(b,p));
        }
        return true;
    }

    private static void show(Blueprint b, ServerPlayer p, Bill bill) {
        // Shared transient effects, never fake blocks, drops, entities, collision or block writes.
        for (Cell c : bill.missing.stream().limit(24).toList()) {
            for (int x : new int[]{0,1}) for (int y : new int[]{0,1}) for (int z : new int[]{0,1})
                b.level.sendParticles(ParticleTypes.END_ROD,c.pos.getX()+x,c.pos.getY()+y,
                        c.pos.getZ()+z,1,0,0,0,0);
        }
        if (bill.status == Status.BLOCKED && loaded(b.level,bill.location))
            b.level.sendParticles(ParticleTypes.ANGRY_VILLAGER,bill.location.getX()+.5,bill.location.getY()+1.1,
                    bill.location.getZ()+.5,2,.15,.15,.15,0);
    }

    static boolean startOrPause(Blueprint b, ServerPlayer p) {
        if (!AVAILABLE || !allowed(b,p)) return false;
        // Only the player starting or resuming a job supplies the next blocks.
        b=new Blueprint(b.kind,b.template,b.level,b.core,p.getUUID(),b.actorAllowed,b.cells,b.foreignClaim);
        var runtime = runtime(b.level);
        Key key = b.key();
        Job old = runtime.jobs.get(key);
        if (old != null) {
            if (old.plan.kind!=b.kind || old.plan.template!=b.template
                    || old.status == Status.FROZEN || old.status == Status.DONE) return false;
            if (old.status == Status.RUNNING) {
                old.status=Status.PAUSED;
                Bill paused=audit(b,p);
                if(ready(old,paused)) old.seal=PrinterRecovery.get(b.level).pause(b,p,old.placed);
                return true;
            }
            if(old.plan.cells.size()!=b.cells.size()||!ready(old,audit(b,p)))return false;
            // Predicates are rebuilt per menu. Compare physical reservations instead.
            var previous=new HashMap<BlockPos,Cell>();
            for(var cell:old.plan.cells)previous.put(cell.pos,cell);
            for(var cell:b.cells){
                var prior=previous.get(cell.pos);
                if(prior==null||prior.policy!=cell.policy||prior.expected!=cell.expected)return false;
            }
            var assigned=runtime.owners.get(p.getUUID());
            if(assigned!=null&&!assigned.equals(key))return false;
            runtime.owners.remove(old.plan.owner,key);
            old.plan=b;
            runtime.owners.put(p.getUUID(),key);
            old.seal=null;
            PrinterRecovery.get(b.level).revoke(b.core);
            old.status = Status.RUNNING;
            old.next = b.level.getGameTime() + INTERVAL;
            return true;
        }
        Bill report=audit(b,p);
        if(runtime.jobs.size()>=MAX_JOBS||runtime.owners.containsKey(p.getUUID())||report.status!=Status.READY)return false;
        var recover=PrinterRecovery.get(b.level);
        if(!recover.valid())return false;
        var sealed=recover.at(b.core);
        try{
            Path journal=path(b);
            int placed=0;
            if(sealed!=null){
                if(!matches(sealed,b,p)||!PrinterRecovery.endsIn(journal,sealed))return false;
                // Consume the sole durable clean marker BEFORE scheduling any new work.
                write(journal,"RESUME2 "+sealed.token(),false);
                placed=sealed.placed();recover.revoke(b.core);
            }else{
                boolean known=runtime.beganHere.containsKey(key);
                write(journal,"BEGIN "+b.kind+" "+b.template+" "+key.dimension+" "+b.core.toShortString()+" "+b.owner,!known);
            }
            Job next=new Job(b,journal);
            next.placed=placed;
            for(Cell c:b.cells)if(c.policy==Policy.PLACE&&c.matches.test(b.level.getBlockState(c.pos)))next.credited.add(c.pos);
            next.next=b.level.getGameTime()+INTERVAL;
            runtime.jobs.put(key,next);
            runtime.owners.put(p.getUUID(),key);
            runtime.beganHere.put(key,p.getUUID());
            for(Cell c:b.cells)if(c.policy!=Policy.UNCLAIMED)runtime.reserved.put(new Key(key.dimension,c.pos),key);
            return true;
        } catch (IOException failure) {
            VoidAperture.LOG.warn("Printer did not start: existing or inaccessible journal at {}",b.core);
            return false;
        }
    }

    private static boolean observedClean(RuntimeState r,Blueprint b,PrinterRecovery.Seal s){
        if(s.token().equals(r.seenClean.get(b.key())))return true;
        if(!PrinterRecovery.endsIn(path(b),s))return false;
        r.seenClean.put(b.key(),s.token());return true;
    }
    private static boolean matches(PrinterRecovery.Seal s,Blueprint b,ServerPlayer p) {
        if(s.kind()!=b.kind||s.template()!=b.template)return false;
        String proof=b.kind==Kind.ORBIT?OrbitMachine.get(b.level).constructionWitness(b.core,p):"-";
        if(!s.proof().equals(proof)||s.core()!=b.core.asLong())return false;
        if(s.fingerprint().startsWith("P"))return s.fingerprint().equals(PrinterRecovery.fingerprint(b));
        // Legacy receipts included personal inventory. Recount real blocks instead.
        // Callers also require an intact journal. No refund or free placement is granted.
        var bill=audit(b,p);
        return bill.status==Status.READY&&bill.matched>=s.placed()&&PrinterRecovery.endsIn(path(b),s);
    }
    private static boolean ready(Job j,Bill bill) {
        return bill.status==Status.READY&&bill.missing.stream().noneMatch(c->j.credited.contains(c.pos));
    }
    static boolean hasCheckpointOrJournal(ServerLevel l,BlockPos core){
        var recover=PrinterRecovery.get(l);
        return !recover.valid()||recover.at(core)!=null||!Files.notExists(PrinterRecovery.path(l,core));
    }
    static boolean mayReregisterOrbit(ServerLevel l,BlockPos core,ServerPlayer p,UUID serial){
        return mayReregisterOrbit(l,core,p,serial,dev.voidaperture.orbit.OrbitShape.Layout.COMPACT_V3.template(
            dev.voidaperture.orbit.OrbitShape.Arm.E));
    }
    static boolean mayReregisterOrbit(ServerLevel l,BlockPos core,ServerPlayer p,UUID serial,int template){
        if(!AVAILABLE||serial==null||runtime(l).jobs.containsKey(new Key(l.dimension().location().toString(),core)))return false;
        var r=PrinterRecovery.get(l);
        var s=r.at(core);
        return r.valid()&&s!=null&&s.kind()==Kind.ORBIT&&s.template()==template&&s.proof().equals("C"+serial)
                &&PrinterRecovery.endsIn(PrinterRecovery.path(l,core),s);
    }

    static boolean cancel(Blueprint b, ServerPlayer p) {
        if (!AVAILABLE || !allowed(b,p)) return false;
        var r = runtime(b.level);
        Job job = r.jobs.get(b.key());
        if(job==null){
            var recover=PrinterRecovery.get(b.level);var s=recover.at(b.core);
            if(!recover.valid()||s==null||audit(b,p).status!=Status.READY||!matches(s,b,p)||!PrinterRecovery.endsIn(path(b),s))return false;
            try{
                write(path(b),"STOPPED2 "+s.token(),false);
                recover.revoke(b.core);r.beganHere.put(b.key(),p.getUUID());return true;
            }catch(IOException failure){return false;}
        }
        if (job.status==Status.FROZEN||job.plan.kind!=b.kind||job.plan.template!=b.template)return false;
        finish(r,job,"STOPPED");
        return job.status != Status.FROZEN;
    }

    static boolean reservedByOther(ServerLevel l,BlockPos cell,BlockPos siteCore){
        var r=SERVERS.get(l.getServer());
        if(!AVAILABLE||r==null)return false;
        String dimension=l.dimension().location().toString();
        var reservation=r.reserved.get(new Key(dimension,cell));
        return reservation!=null&&!reservation.equals(new Key(dimension,siteCore));
    }
    static boolean activeAt(ServerLevel l,BlockPos core){
        var r=SERVERS.get(l.getServer());
        return AVAILABLE&&((r!=null&&r.jobs.containsKey(new Key(l.dimension().location().toString(),core)))||PrinterRecovery.get(l).at(core)!=null);
    }

    /** Actual core removal cancels without refund; a frozen journal must remain frozen. */
    static void coreRemoved(ServerLevel l,BlockPos core,Kind kind){
        if(!AVAILABLE)return;
        var recover=PrinterRecovery.get(l);var seal=recover.at(core);
        if(seal!=null&&seal.kind()==kind){
            try{write(PrinterRecovery.path(l,core),"REMOVED2 "+seal.token(),false);}
            catch(IOException failure){VoidAperture.LOG.warn("Could not append removed core journal at {}",core);}
            recover.revoke(core);
        }
        var r=SERVERS.get(l.getServer());
        if(r!=null){
            var key=new Key(l.dimension().location().toString(),core);
            var job=r.jobs.get(key);
            if(job!=null&&job.plan.kind==kind&&job.status!=Status.FROZEN)finish(r,job,"CORE REMOVED");
            r.preview.entrySet().removeIf(e->e.getValue().kind==kind&&e.getValue().key().equals(key));
        }
    }

    private static void finish(RuntimeState r, Job j, String reason) {
        try {
            // Durable evidence is deliberately kept after cancellation/completion: no auto-refund/replay.
            write(j.journal,reason,false);
            j.seal=null;PrinterRecovery.get(j.plan.level).revoke(j.plan.core);
            r.jobs.remove(j.plan.key(),j);
            r.owners.remove(j.plan.owner,j.plan.key());
            for (Cell c:j.plan.cells) r.reserved.remove(new Key(j.plan.key().dimension,c.pos),j.plan.key());
        } catch (IOException failure) { j.status = Status.FROZEN; }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event) {
        if (!AVAILABLE || event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var r = SERVERS.get(level.getServer());
        if (r == null) return;
        if (level.getGameTime() % 12 == 0) {
            for (var entry : List.copyOf(r.preview.entrySet())) {
                Blueprint plan = entry.getValue();
                if (plan.level != level) continue;
                ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (!allowed(plan,viewer)) r.preview.remove(entry.getKey(),plan);
                else show(plan,viewer,audit(plan,viewer));
            }
        }
        for (Job job : List.copyOf(r.jobs.values())) {
            if (job.plan.level != level || job.status != Status.RUNNING || level.getGameTime() < job.next) continue;
            job.next = level.getGameTime() + INTERVAL;
            ServerPlayer player = level.players().stream().filter(p -> p.getUUID().equals(job.plan.owner)).findFirst().orElse(null);
            if (!allowed(job.plan,player)) { job.status = Status.PAUSED; continue; }
            Bill bill = audit(job.plan,player);
            if (bill.status == Status.DONE) { finish(r,job,"DONE"); continue; }
            if (bill.status != Status.READY) { job.status = bill.status; continue; }
            if(!ready(job,bill)){job.status=Status.BLOCKED;continue;}
            Cell cell = bill.missing.get(0);
            try {
                switch (place(job, player, cell)) {
                    case PLACED -> {
                        job.placed++;job.credited.add(cell.pos);
                        if (bill.missing.size()==1 && audit(job.plan,player).status==Status.DONE)
                            finish(r,job,"DONE");
                    }
                    case BLOCKED -> job.status = Status.BLOCKED;
                    case FROZEN -> job.status = Status.FROZEN;
                }
            } catch (RuntimeException failure) {
                job.status = Status.FROZEN;
                VoidAperture.LOG.error("Printer froze at {}",cell.pos,failure);
            }
        }
    }

    private enum Placement { PLACED, BLOCKED, FROZEN }

    private static Placement place(Job j, ServerPlayer player, Cell cell) {
        Blueprint b=j.plan;
        ServerLevel l=b.level;
        Inventory inventory=player.getInventory();
        ItemStack payment = ItemStack.EMPTY;
        int slot = -1;
        for (int i=0;i<inventory.items.size();i++) {
            ItemStack candidate = inventory.items.get(i);
            if (candidate.is(cell.material()) && plainBlock(candidate)) { slot=i; payment=candidate; break; }
        }
        if (slot<0 || !allowed(b,player) || !loaded(l,cell.pos) || !l.mayInteract(player,cell.pos)
                || ProjectionClaims.blocked(l,cell.pos) || blocked(b,cell.pos) || !l.getBlockState(cell.pos).isAir() || !l.getFluidState(cell.pos).isEmpty()
                || !cell.expected.canSurvive(l,cell.pos) || !l.isUnobstructed(cell.expected,cell.pos,CollisionContext.empty())
                || l.captureBlockSnapshots || l.restoringBlockSnapshots || !l.capturedBlockSnapshots.isEmpty())
            return Placement.BLOCKED;
        // Only this tier's audited, blank structural items are printable. Future adapters must explicitly expand it.
        if (!(cell.expected.is(WarehouseBlocks.FRAME.get()) || cell.expected.is(WarehouseBlocks.PORT.get())
                || b.kind == Kind.RING && cell.expected.is(Blocks.AMETHYST_BLOCK)
                || b.kind == Kind.SINGULARITY && cell.expected.is(SingularityBlocks.LENS.get())
                || b.kind == Kind.ORBIT && (cell.expected.is(OrbitMachine.LENS.get())
                    || cell.expected.is(OrbitMachine.BEACON.get()))))
            return Placement.BLOCKED;

        int before=payment.getCount();
        try {
            write(j.journal,"INTENT "+cell.pos.asLong()+" "+BuiltInRegistries.ITEM.getKey(cell.material())+" "+slot+" "+before,false);
        } catch (IOException failure) { return Placement.FROZEN; }
        BlockSnapshot previous = BlockSnapshot.create(l.dimension(),l,cell.pos,Block.UPDATE_ALL);
        boolean candidate=false;
        try {
            // Follow Forge's single-block placement pattern: suppress notifications until after the real player's
            // cancellable event. Do not synthesize another player, make an item copy, or mutate an arbitrary BE.
            l.captureBlockSnapshots = true;
            try { candidate = l.setBlock(cell.pos,cell.expected,Block.UPDATE_ALL); }
            finally { l.captureBlockSnapshots = false; }
            var snapshots = List.copyOf(l.capturedBlockSnapshots);
            l.capturedBlockSnapshots.clear();
            if (!candidate || snapshots.size()!=1 || !snapshots.get(0).getPos().equals(cell.pos)
                    || ForgeEventFactory.onBlockPlace(player,previous,net.minecraft.core.Direction.UP)
                    || !allowed(b,player) || inventory.items.get(slot)!=payment || payment.getCount()!=before
                    || !plainBlock(payment) || !l.getBlockState(cell.pos).equals(cell.expected)) {
                if (candidate && (!loaded(l,cell.pos) || !l.getBlockState(cell.pos).equals(cell.expected)
                        || !restore(l,previous))) return Placement.FROZEN;
                write(j.journal,"REFUSED "+cell.pos.asLong(),false);
                return Placement.BLOCKED;
            }
            payment.shrink(1);
            inventory.setChanged();
            var chunk = l.getChunkSource().getChunkNow(cell.pos.getX() >> 4,cell.pos.getZ() >> 4);
            if (chunk == null) return Placement.FROZEN;
            cell.expected.onPlace(l,cell.pos,previous.getReplacedBlock(),false);
            l.markAndNotifyBlock(cell.pos,chunk,previous.getReplacedBlock(),cell.expected,Block.UPDATE_ALL,512);
            write(j.journal,"PLACED "+cell.pos.asLong(),false);
            return Placement.PLACED;
        } catch (IOException | RuntimeException failure) {
            // Mark uncertain. Never refund a possibly published block or retry this cell automatically.
            if (candidate && payment.getCount()==before && loaded(l,cell.pos)
                    && l.getBlockState(cell.pos).equals(cell.expected)) restore(l,previous);
            VoidAperture.LOG.error("Unsettled printer transaction at {}",cell.pos,failure);
            return Placement.FROZEN;
        } finally {
            l.capturedBlockSnapshots.clear();
        }
    }

    private static boolean restore(ServerLevel l, BlockSnapshot snapshot) {
        l.restoringBlockSnapshots = true;
        try { return snapshot.restore(true,false); }
        finally { l.restoringBlockSnapshots = false; }
    }

    @SubscribeEvent public static void stopping(ServerStoppingEvent event){
        // Forge 47 posts this only on a normal tick-loop exit. The crash branch skips it.
        var r=SERVERS.get(event.getServer());if(r!=null)r.normalShutdown=true;
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){
        var r=SERVERS.remove(event.getServer());if(r==null||!r.normalShutdown)return;
        for(var j:r.jobs.values())if(j.status==Status.PAUSED&&j.seal!=null){
            try{write(j.journal,j.seal.line(),false);}
            catch(IOException failure){VoidAperture.LOG.warn("Printer checkpoint not sealed at {}",j.plan.core);}
        }
    }
}
