package dev.voidaperture;

import dev.voidaperture.orbit.*;
import dev.voidaperture.orbit.OrbitShape.Arm;
import dev.voidaperture.orbit.OrbitShape.Layout;
import dev.voidaperture.orbit.OrbitProduction.*;
import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.*;

public final class OrbitMachine extends SavedData {
    /** R5 stored production by the detached pedestal position. Move its single ledger in place. */
    public static boolean moveLegacyCommand(ServerLevel level,UUID owner,BlockPos oldPos,BlockPos newPos){
        var data=get(level);
        if(data.invalid!=null)return false;
        var old=data.stations.get(oldPos);
        if(old==null||!old.printed||!old.legacyPedestal||!old.owner.equals(owner))return true;
        if(data.stations.containsKey(newPos)||data.claims.containsKey(newPos)
                ||data.constructionPermits.containsKey(newPos)||data.claims.get(oldPos)!=old)return false;
        var moved=new Station(old.id,owner,newPos.immutable(),old.layout);
        moved.printed=true;moved.arms.putAll(old.arms);moved.epoch=old.epoch+1;
        moved.program.load(old.program.save());moved.presets.putAll(old.presets);
        data.stations.remove(oldPos);data.claims.remove(oldPos);
        data.cachedChunks.remove(old);data.verified.clear();
        data.stations.put(moved.origin,moved);data.installClaims(moved);data.rosterDirty=true;data.dirty=true;data.setDirty();
        return true;
    }
    /** An assembled printer opens the existing four-arm production menu at its own terminal. */
    public static void openCommand(ServerLevel level,ServerPlayer player,BlockPos pos){
        if(!may(level,player,pos)||!loaded(level,pos))return;
        if(command(level,pos,player.getUUID())==null){
            player.displayClientMessage(Component.literal("请确认整机已成型并加载"),true);return;
        }
        OrbitMenu.open(level,player,pos);
    }
    static dev.voidaperture.orbitprint.Printer command(ServerLevel l,BlockPos pos,UUID owner){
        return dev.voidaperture.orbitprint.Printer.attached(l,pos,owner);
    }
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, VoidAperture.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,VoidAperture.ID);
    static final RegistryObject<Block> CORE = BLOCKS.register("orbit_controller",Core::new);
    static final RegistryObject<Block> LENS = BLOCKS.register("orbit_lens",Lens::new);
    static final RegistryObject<Block> BEACON = BLOCKS.register("orbit_beacon",Beacon::new);
    static final RegistryObject<BlockEntityType<Port>> PORT = ENTITIES.register("orbit_beacon",() -> BlockEntityType.Builder.of(Port::new,BEACON.get()).build(null));
    static final DirectionProperty FACE = BlockStateProperties.HORIZONTAL_FACING;
    private static BiPredicate<ServerLevel,BlockPos> additionalClaim=(l,p)->false;
    static void register(IEventBus bus) {
        BLOCKS.register(bus); ENTITIES.register(bus);
        for(var block: BLOCKS.getEntries()) VoidAperture.ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(),new Item.Properties()));
        OrbitMenu.register(bus);
        OrbitOrdersWire.register();
        OrbitVisuals.register();
        MinecraftForge.EVENT_BUS.addListener(OrbitMachine::levelTick);
        MinecraftForge.EVENT_BUS.addListener(OrbitMachine::broken);
        MinecraftForge.EVENT_BUS.addListener(OrbitMachine::placed);
    }
    public static void setAdditionalClaim(BiPredicate<ServerLevel,BlockPos> hook) { additionalClaim=Objects.requireNonNull(hook); }
    record ArmState(Ledger ledger,boolean enabled) {}
    static final class Station {
        final UUID id, owner;
        final BlockPos origin;
        final Layout layout;
        boolean printed,legacyPedestal;
        final OrbitProgram program=new OrbitProgram();
        final Map<Integer,OrbitPresets.Preset> presets=new HashMap<>();
        int ejectMask;
        int outputMask; // Explicit authorization for each outward-only ground port.
        long epoch;
        int workSinceDisplay,waitPower,waitPrice; // transient telemetry only; not an authorization or production input
        final EnumMap<Arm,ArmState> arms=new EnumMap<>(Arm.class);
        Station(UUID id,UUID owner,BlockPos origin){this(id,owner,origin,Layout.COMPACT_V3);}
        Station(UUID id,UUID owner,BlockPos origin,Layout layout){this.id=id;this.owner=owner;this.origin=origin;this.layout=layout;}
    }
    record PortKey(Station station,Arm arm) {}
    final Map<BlockPos,Station> stations=new LinkedHashMap<>();
    // Fairness cursors are transient. World reload never grants debt, skips fees or advances a ledger.
    private final OrbitSeatRotation<UUID,Station> seats=new OrbitSeatRotation<>();
    private boolean rosterDirty=true;
    private static final Arm[] ARM_ORDER=Arm.values();
    final Map<BlockPos,Station> claims=new HashMap<>();
    final Map<BlockPos,PortKey> ports=new HashMap<>();
    // Unformed construction is deliberately session-only; no production station or saved claim.
    // Production uses the registered structure, never a borrowed player's permissions.
    private static boolean operational(ServerLevel l,Station s,Arm arm){
        var port=portPos(s,arm);
        return l.getServer().isSameThread()&&!invalidPosition(l,s.origin)&&!invalidPosition(l,port)
            &&l.getWorldBorder().isWithinBounds(s.origin)&&l.getWorldBorder().isWithinBounds(port);
    }
    boolean playerGate(ServerLevel l,PortKey k,ServerPlayer p){
        return l.mayInteract(p,k.station.origin)&&l.mayInteract(p,portPos(k.station,k.arm))&&gate(l,k);
    }
    final Map<BlockPos,UUID> constructionOwners=new HashMap<>();
    record ConstructionPermit(UUID owner,UUID serial) {}
    final Map<BlockPos,ConstructionPermit> constructionPermits=new HashMap<>();
    final Map<BlockPos,Arm> expansionAppearance=new HashMap<>();
    private final OrbitVisuals display=new OrbitVisuals();
    CompoundTag invalid;
    boolean dirty=true;
    static OrbitMachine get(ServerLevel l){return l.getDataStorage().computeIfAbsent(OrbitMachine::load, OrbitMachine::new,"void_aperture_orbit");}
    public static boolean claimed(ServerLevel l,BlockPos p){var d=get(l);return d.invalid!=null||d.claims.containsKey(p);}
    public static boolean controller(BlockState s){return s.is(CORE.get())||dev.voidaperture.orbitprint.OrbitPrint.isConsole(s);}
    static BlockPos pos(OrbitShape.Point p){return new BlockPos(p.x(),p.y(),p.z());}
    static OrbitShape.Point pt(BlockPos p){return new OrbitShape.Point(p.getX(),p.getY(),p.getZ());}
    static BlockPos portPos(Station s,Arm arm){return s.printed?s.origin:s.origin.offset(pos(s.layout.beacon(arm)));}
    static boolean loaded(ServerLevel l,BlockPos p){return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
    static boolean invalidPosition(ServerLevel l, BlockPos p){return !loaded(l,p)||!MachineBoundary.permits(l,p);}
    boolean foreign(ServerLevel l,BlockPos p,Station s){
        var claimant=claims.get(p);
        if(claimant!=null&&claimant!=s||MachineBoundary.logisticsClaim(l,p)||additionalClaim.test(l,p)) return true;
        for(var side:Direction.values()) if(MachineBoundary.mounted(l,p,side)) return true;
        return false;
    }
    OrbitShape.Assembly audit(ServerLevel l,Station s,Set<Arm> arms){
        if(s.printed){
            var printer=command(l,s.origin,s.owner);
            boolean ready=printer!=null&&printer.verifyProduction(at->!invalidPosition(l,at)
                &&l.getWorldBorder().isWithinBounds(at)&&!foreign(l,at,s));
            var result=new OrbitShape.Check(ready?OrbitShape.Status.READY:OrbitShape.Status.WRONG_BLOCK,pt(s.origin));
            var selected=new EnumMap<Arm,OrbitShape.Check>(Arm.class);
            for(var a:arms)selected.put(a,result);
            return new OrbitShape.Assembly(result,selected);
        }
        return s.layout.audit(new OrbitForgeWorld(l,CORE.get(),WarehouseBlocks.FRAME.get(),LENS.get(),BEACON.get(),p->foreign(l,p,s)),pt(s.origin),arms);
    }
    static boolean may(ServerLevel l,ServerPlayer p,BlockPos target){
        return p.serverLevel()==l && !p.isSpectator() && p.isAlive() && p.getAbilities().mayBuild &&
            p.distanceToSqr(target.getX()+0.5,target.getY()+0.5,target.getZ()+0.5)<=36 && l.mayInteract(p,target);
    }
    boolean hasBuildRights(ServerLevel l,Station s,ServerPlayer p,Arm arm){
        if(s.printed){
            var printer=command(l,s.origin,p.getUUID());
            return printer!=null&&printer.verifyProduction(at->l.mayInteract(p,at));
        }
        for(var cell:s.layout.cells(Set.of(arm))) if(!l.mayInteract(p,s.origin.offset(pos(cell.point()))))return false;
        return true;
    }
    private static UUID serial(ServerLevel l,ItemStack stack){
        return dev.voidaperture.hollow.HollowGate.isAuthentic(l,stack)?stack.getTag().getUUID("Serial"):null;
    }
    private static boolean carries(ServerLevel l,ServerPlayer p,UUID proof){
        return proof.equals(serial(l,p.getMainHandItem()))||proof.equals(serial(l,p.getOffhandItem()));
    }
    private boolean permittedConstruction(ServerLevel l,ServerPlayer p,BlockPos origin){
        var permit=constructionPermits.get(origin);
        return permit!=null&&carries(l,p,permit.serial);
    }
    String constructionWitness(BlockPos core,ServerPlayer player){
        var station=stations.get(core);
        if(station!=null)return "S"+station.id;
        var level=player.serverLevel();
        if(!permittedConstruction(level,player,core))return null;
        return "C"+constructionPermits.get(core).serial;
    }
    private static boolean resumeProof(ServerLevel level,BlockPos core,ServerPlayer player,UUID proof){
        return BuildPrinter.mayReregisterOrbit(level,core,player,proof,Layout.COMPACT_V3.template(Arm.E));
    }
    private boolean freshRegistration(ServerLevel level,BlockPos core,ServerPlayer player){
        return !BuildPrinter.activeAt(level,core)&&!BuildPrinter.hasCheckpointOrJournal(level,core)
                &&constructionOwners.containsKey(core);
    }
    boolean canRegisterConstruction(ServerLevel level,ServerPlayer player,BlockPos core){
        if(invalid!=null||stations.containsKey(core)||player.isCreative())return false;
        if(freshRegistration(level,core,player))return true;
        // activeAt also covers a sealed, resumable checkpoint: the strict helper, not this predicate,
        // rejects live jobs and verifies the on-disk checkpoint for the actual held receipt.
        return resumeProof(level,core,player,serial(level,player.getMainHandItem()))
            ||resumeProof(level,core,player,serial(level,player.getOffhandItem()));
    }
    boolean registerConstruction(ServerLevel level,ServerPlayer player,BlockPos core){
        if(!BuildPrinter.AVAILABLE||!may(level,player,core)||invalidPosition(level,core)
            ||!level.getBlockState(core).is(CORE.get())||!Layout.COMPACT_V3.aligned(pt(core))||ProjectionClaims.blocked(level,core)
            ||!canRegisterConstruction(level,player,core))return false;
        boolean fresh=freshRegistration(level,core,player);
        var proof=serial(level,player.getMainHandItem());
        if(proof==null||!fresh&&!resumeProof(level,core,player,proof))proof=serial(level,player.getOffhandItem());
        if(proof==null||!fresh&&!resumeProof(level,core,player,proof))return false;
        constructionPermits.put(core.immutable(),new ConstructionPermit(player.getUUID(),proof));
        return true;
    }
    BuildPrinter.Blueprint printPlan(ServerLevel l,ServerPlayer p,BlockPos origin,Arm arm){
        if(!BuildPrinter.AVAILABLE||invalid!=null||p.isCreative()||!may(l,p,origin)||invalidPosition(l,origin)
            ||!l.getBlockState(origin).is(CORE.get()))return null;
        var station=stations.get(origin);
        if(station!=null&&station.printed)return null;
        var layout=station==null?Layout.COMPACT_V3:station.layout;
        if(!layout.aligned(pt(origin)))return null;
        UUID actor=p.getUUID();
        if(station==null && (arm!=Arm.E||!permittedConstruction(l,p,origin))
            ||station!=null && (station.arms.containsKey(arm)))return null;
        return constructionPlan(l,p,origin,station,layout,arm,false);
    }
    BuildPrinter.Blueprint layerPlan(ServerLevel l,ServerPlayer p,BlockPos origin){
        if(invalid!=null||!may(l,p,origin)||invalidPosition(l,origin)||!l.getBlockState(origin).is(CORE.get()))return null;
        var station=stations.get(origin);
        if(station!=null&&station.printed)return null;
        // An unformed site gets only its authorized starter. The read-only tool cannot register a permit.
        if(station==null)return printPlan(l,p,origin,Arm.E);
        if(!station.layout.aligned(pt(origin)))return null;
        return constructionPlan(l,p,origin,station,station.layout,Arm.E,true);
    }
    private BuildPrinter.Blueprint constructionPlan(ServerLevel l,ServerPlayer p,BlockPos origin,Station station,
            Layout layout,Arm arm,boolean readOnly){
        UUID actor=p.getUUID();
        var cells=new ArrayList<BuildPrinter.Cell>();
        for(var cell:layout.cells(readOnly?EnumSet.allOf(Arm.class):Set.of(arm))){
            BlockPos at=origin.offset(pos(cell.point()));
            switch(cell.role()){
                case CORE -> cells.add(BuildPrinter.Cell.existing(at,st->st.is(CORE.get())));
                case FRAME -> cells.add(BuildPrinter.Cell.place(at,WarehouseBlocks.FRAME.get().defaultBlockState(),st->st.is(WarehouseBlocks.FRAME.get())));
                case FOCUSER -> cells.add(BuildPrinter.Cell.place(at,LENS.get().defaultBlockState().setValue(FACE,OrbitForgeWorld.direction(cell.outward()))));
                case BEACON -> {
                    var expected=BEACON.get().defaultBlockState().setValue(FACE,OrbitForgeWorld.direction(cell.outward()));
                    cells.add(BuildPrinter.Cell.place(at,expected,st->st.equals(expected)&&l.getBlockEntity(at) instanceof Port));
                }
                case CLEAR -> cells.add(BuildPrinter.Cell.clear(at));
            }
        }
        return new BuildPrinter.Blueprint(BuildPrinter.Kind.ORBIT,readOnly?100+layout.id:layout.template(arm),l,origin,actor,
            (player,at)->(readOnly||!player.isCreative())&&invalid==null&&may(l,player,origin)&&loaded(l,origin)
                &&l.getBlockState(origin).is(CORE.get())&&stations.get(origin)==station
                &&(station==null?permittedConstruction(l,player,origin):readOnly||!station.arms.containsKey(arm)),
            cells,at->ProjectionClaims.blockedWithoutOrbit(l,at)||foreign(l,at,station));
    }
    private static void initPrintedProgram(ServerLevel level,Station station){
        if(!station.printed||!FoldWorldProfile.industry(level))return;
        for(Arm arm:ARM_ORDER)station.arms.putIfAbsent(arm,new ArmState(Ledger.fresh(new Identity(station.id,arm,0)),true));
        station.program.setEnabled(true);
    }
    boolean configure(ServerLevel l,ServerPlayer p,BlockPos origin,Arm arm,ItemStack proof) {
        if(invalid!=null||BuildPrinter.activeAt(l,origin)||!may(l,p,origin)||invalidPosition(l,origin))return false;
        Station s=stations.get(origin);
        boolean initial=s==null;
        boolean printed=dev.voidaperture.orbitprint.OrbitPrint.isConsole(l.getBlockState(origin));
        if(!initial&&s.printed!=printed||printed&&command(l,origin,p.getUUID())==null)return false;
        var permit=constructionPermits.get(origin);
        if(initial&&permit!=null&&(!permit.serial.equals(serial(l,proof))))return false;
        if(initial && arm!=Arm.E || !initial && (s.arms.containsKey(arm)))return false;
        if(initial){
            s=new Station(UUID.randomUUID(),p.getUUID(),origin.immutable());
            s.printed=printed;
        }
        if(!audit(l,s,Set.of(arm)).permits(arm)||!hasBuildRights(l,s,p,arm))return false;
        if(initial&&printed&&OrbitMoving.isToken(proof)){
            var printer=command(l,origin,p.getUUID());
            return OrbitMoving.redeem(l,p,origin,printer,proof,id->{
                if(stations.containsKey(origin)||stations.values().stream().anyMatch(x->x.id.equals(id)))return false;
                var moved=new Station(id,p.getUUID(),origin.immutable());
                moved.printed=true;moved.arms.put(arm,new ArmState(Ledger.fresh(new Identity(id,arm,0)),true));
                initPrintedProgram(l,moved);
                stations.put(origin,moved);
                installClaims(moved);rosterDirty=true;dirty=true;setDirty();
                return true;
            });
        }
        // The fifth upgrade and the paid deployment authorize only the attached warp array.
        boolean upgraded=initial&&printed&&command(l,origin,p.getUUID()).isWarp();
        if(initial&&!upgraded&&!OrbitForgeBoundary.spendHeartProof(l,origin,proof,s.id))return false;
        s.arms.put(arm,new ArmState(Ledger.fresh(new Identity(s.id,arm,0)),true));
        if(initial)initPrintedProgram(l,s);
        stations.putIfAbsent(origin,s);
        if(initial)rosterDirty=true;
        constructionPermits.remove(origin); constructionOwners.remove(origin); expansionAppearance.remove(origin);
        installClaims(s); s.epoch++; dirty=true; setDirty();return true;
    }
    public static boolean commissionCreative(ServerLevel w,ServerPlayer p,BlockPos pos,
            dev.voidaperture.orbitprint.Printer printer){
        var data=get(w);
        if(!p.isCreative()||p.serverLevel()!=w||data.invalid!=null||data.stations.containsKey(pos)
                ||data.claims.containsKey(pos)||command(w,pos,p.getUUID())!=printer||!w.mayInteract(p,pos))return false;
        var s=new Station(UUID.randomUUID(),p.getUUID(),pos.immutable());
        s.printed=true;
        s.arms.put(Arm.E,new ArmState(Ledger.fresh(new Identity(s.id,Arm.E,0)),true));
        initPrintedProgram(w,s);
        data.stations.put(pos,s);data.installClaims(s);data.rosterDirty=true;data.dirty=true;data.setDirty();
        return true;
    }
    /** Reattach the original commission without minting a portable core or using a second proof. */
    public static boolean restoreWarp(ServerLevel w,ServerPlayer p,BlockPos pos,
            dev.voidaperture.orbitprint.Printer printer,ItemStack seal){
        var data=get(w);
        if(data.invalid!=null||data.stations.containsKey(pos)||data.claims.containsKey(pos)
            ||!printer.isWarp()||!printer.verifyProduction(at->w.mayInteract(p,at))
            ||!dev.voidaperture.orbitprint.OrbitPrint.isConsole(w.getBlockState(pos)))return false;
        return OrbitMoving.applyToken(w,p,pos,seal,id->{
            if(data.stations.values().stream().anyMatch(st->st.id.equals(id)))return false;
            var moved=new Station(id,p.getUUID(),pos.immutable());
            moved.printed=true;moved.arms.put(Arm.E,new ArmState(Ledger.fresh(new Identity(id,Arm.E,0)),true));
            initPrintedProgram(w,moved);
            data.stations.put(pos,moved);data.installClaims(moved);
            data.rosterDirty=true;data.dirty=true;data.setDirty();return true;
        });
    }
    /** A commissioned but empty station returns the same core sealed with its existing authority. */
    public static boolean withPrinterDismantle(ServerLevel level,ServerPlayer player,BlockPos console,
            java.util.function.Function<ItemStack,Boolean> dismantle){
        if(!level.getServer().isSameThread()||player.serverLevel()!=level||player.gameMode.getGameModeForPlayer()!=net.minecraft.world.level.GameType.SURVIVAL)return false;
        var data=get(level);
        if(data.invalid!=null)return false;
        var s=data.stations.get(console);
        if(s==null)return Boolean.TRUE.equals(dismantle.apply(new ItemStack(dev.voidaperture.orbitprint.OrbitPrint.printerItem())));
        if(!s.printed||data.claims.get(console)!=s
           ||s.outputMask!=0||s.program.substrates()!=0||!OrbitMoving.active(level,s))return false;
        for(var arm:Arm.values()){
            var a=s.arms.get(arm);
            if(a!=null&&(a.enabled||a.ledger.sample()!=null||a.ledger.buffer()!=0||a.ledger.progress()!=0))return false;
            var r=s.program.rule(arm);
            if(s.program.armBusy(arm)||r.remaining()!=0||r.high()!=0)return false;
        }
        return OrbitMoving.sealDismantle(level,player,s,dismantle);
    }
    boolean detachForMove(Station s){
        if(invalid!=null||!s.printed||stations.get(s.origin)!=s||claims.get(s.origin)!=s)return false;
        stations.remove(s.origin);
        claims.remove(s.origin,s);
        ports.entrySet().removeIf(e->e.getValue().station==s);
        cachedChunks.remove(s);
        verified.clear();rosterDirty=true;dirty=true;setDirty();return true;
    }
    void installClaims(Station s){
        if(s.printed){
            var previous=claims.putIfAbsent(s.origin,s);
            if(previous!=null&&previous!=s)throw new IllegalArgumentException("Conflicting production console");
            return;
        }
        for(var cell:s.layout.cells(s.arms.keySet())) {
            var p=s.origin.offset(pos(cell.point()));var old=claims.putIfAbsent(p,s);
            if(old!=null&&old!=s)throw new IllegalArgumentException("Orbit claims overlap");
        }
        for(var arm:s.arms.keySet())ports.put(portPos(s,arm),new PortKey(s,arm));
    }
    static OrbitMachine load(CompoundTag tag){
        var d=new OrbitMachine();
        try {
            int schema=tag.getInt("schema");
            if((schema<1||schema>4)||!tag.contains("stations",Tag.TAG_LIST))throw new IllegalArgumentException();
            for(Tag t:tag.getList("stations",Tag.TAG_COMPOUND)){
                var n=(CompoundTag)t;
                if(schema==1&&n.contains("layout")||schema>=2&&!n.contains("layout",Tag.TAG_INT))
                    throw new IllegalArgumentException("Invalid Orbit layout tag");
                var layout=schema==1?Layout.LEGACY_V2:Layout.byId(n.getInt("layout"));
                var s=new Station(n.getUUID("id"),n.getUUID("owner"),BlockPos.of(n.getLong("origin")),layout);
                if(n.contains("printed")&&(schema<3||!n.contains("printed",Tag.TAG_BYTE)||n.getByte("printed")!=1))
                    throw new IllegalArgumentException("Invalid printed station tag");
                s.printed=n.getBoolean("printed");s.legacyPedestal=s.printed&&!n.getBoolean("embedded");
                s.outputMask=s.printed?n.getInt("outputMask")&15:0;
                s.ejectMask=n.getInt("ejectMask")&(s.printed?s.outputMask:15);
                if(s.printed&&n.contains("program",Tag.TAG_COMPOUND))s.program.load(n.getCompound("program"));
                if(s.printed&&n.contains("presets",Tag.TAG_COMPOUND))OrbitPresets.load(s.presets,n.getCompound("presets"));
                for(Tag a:n.getList("arms",Tag.TAG_COMPOUND)){
                    var r=(CompoundTag)a;var ledger=OrbitLedgerCodec.load(r.getCompound("ledger"));
                    if(!s.id.equals(ledger.port().structure())||s.arms.put(ledger.port().arm(),new ArmState(ledger,r.getBoolean("enabled")))!=null)throw new IllegalArgumentException();
                }
                if(!s.printed&&!s.layout.aligned(pt(s.origin))||!s.arms.containsKey(Arm.E)||d.stations.put(s.origin,s)!=null)throw new IllegalArgumentException();
                d.installClaims(s);
            }
        } catch(RuntimeException e){ d.stations.clear();d.claims.clear();d.ports.clear();d.invalid=tag.copy(); }
        return d;
    }
    @Override public CompoundTag save(CompoundTag tag){
        if(invalid!=null)return invalid.copy();
        var list=new ListTag();for(var s:stations.values()){
            var n=new CompoundTag();n.putUUID("owner",s.owner);n.putUUID("id",s.id);n.putLong("origin",s.origin.asLong());n.putInt("layout",s.layout.id);n.putInt("ejectMask",s.ejectMask);if(s.printed){n.putBoolean("printed",true);n.putBoolean("embedded",!s.legacyPedestal);n.putInt("outputMask",s.outputMask);n.put("program",s.program.save());n.put("presets",OrbitPresets.save(s.presets));}
            var arms=new ListTag();for(var a:s.arms.values()){
                var r=new CompoundTag();r.put("ledger",OrbitLedgerCodec.save(a.ledger));r.putBoolean("enabled",a.enabled);arms.add(r);
            }
            n.put("arms",arms);list.add(n);
        }
        tag.putInt("schema",stations.values().stream().anyMatch(s->s.printed)?4:2);tag.put("stations",list);return tag;
    }
    static boolean itemAllowed(ItemStack item){return OrbitResourcePolicy.itemAllowed(item);}
    public static boolean portableOrbitCore(ItemStack item){return OrbitMoving.isToken(item);}
    static boolean programSampleAllowed(ItemStack item){
        var s=OrbitForgeBoundary.item(item,OrbitResourcePolicy::advancedItemAllowed);
        return OrbitOrders.isOrdinary(s)||OrbitOrders.isRare(s);
    }
    static boolean fluidAllowed(FluidStack f){return OrbitResourcePolicy.fluidAllowed(f);}
    static ItemStack item(Sample s,int n){return OrbitResourcePolicy.restoreItem(s,n);}
    static FluidStack fluid(Sample s,int n) {
        if(s==null||s.medium()!=Medium.FLUID||n<=0)return FluidStack.EMPTY;
        var f=ForgeRegistries.FLUIDS.getValue(new ResourceLocation(s.key()));
        return f==Fluids.WATER||f==Fluids.LAVA?new FluidStack(f,n):FluidStack.EMPTY;
    }
    boolean gate(ServerLevel l,PortKey k) {
        if(invalid!=null||stations.get(k.station.origin)!=k.station||!OrbitMoving.active(l,k.station))return false;
        var s=k.station;
        return operational(l,s,k.arm)
            &&audit(l,s,Set.of(k.arm)).permits(k.arm);
    }
    static List<Set<Long>> chunks(Station station) {
        if(station.printed)return Collections.nCopies(4,Set.of(net.minecraft.world.level.ChunkPos.asLong(station.origin)));
        var origin=station.origin;
        var out=new ArrayList<Set<Long>>();
        for(var arm:Arm.values()) {
            Set<Long> chunks=new HashSet<>();
            for(var c:station.layout.cells(Set.of(arm))) {var p=origin.offset(pos(c.point()));chunks.add(net.minecraft.world.level.ChunkPos.asLong(p.getX()>>4,p.getZ()>>4));}
            out.add(Set.copyOf(chunks));
        }
        return out;
    }
    static boolean chunksLoaded(ServerLevel l,Set<Long> chunks) {
        for(long chunk:chunks) if(l.getChunkSource().getChunkNow((int)chunk,(int)(chunk>>>32))==null)return false;
        return true;
    }
    private final Map<Station,List<Set<Long>>> cachedChunks=new IdentityHashMap<>();
    private final Map<PortKey,Boolean> verified=new HashMap<>();
    private static void levelTick(TickEvent.LevelTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !(event.level instanceof ServerLevel l))return;
        var d=get(l);
        long now=l.getGameTime();
        if(d.invalid!=null||d.stations.isEmpty()){
            if(now%10==0&&(!d.constructionPermits.isEmpty()||d.display.hadViewers()))d.display.sync(l,d,now);
            return;
        }
        // Rotated arms may not be visited on exactly the 20th tick. Expire the whole cache here.
        if(d.dirty||now%20==0){d.verified.clear();d.dirty=false;}
        boolean metered=FoldWorldProfile.active(l,FoldWorldProfile.STRUCTURES);
        boolean mustMeter=FoldWorldProfile.forbidUnmetered(l);
        int fluidPrice=FoldWorldProfile.orbitFluidPrice(l);
        if(d.rosterDirty){
            d.seats.setRoster(d.stations.values(),s->s.owner);
            d.rosterDirty=false;
        }
        for(var s:d.stations.values()){s.waitPower=0;s.waitPrice=0;}
        // A printed structure shares attachment and whole-machine audit across its four arms this tick.
        Map<Station,Boolean> attached=new IdentityHashMap<>(), printedAudit=new IdentityHashMap<>();
        d.seats.runGroups((s,index,available)->{
            if(s.printed&&s.program.enabled())return s.program.advance(l,s,now,index,available);
            return d.tryAdvance(l,now,s,ARM_ORDER[index],metered,mustMeter,fluidPrice,attached,printedAudit)?1:0;
        });
        if(now%20==0)for(var s:d.stations.values())if(loaded(l,s.origin)&&R2Orbit.free(l,s))R2Orbit.export(l,s);
        if(now%10==0){
            for(var s:d.stations.values())if(s.ejectMask!=0&&loaded(l,s.origin))eject(l,s);
            d.display.sync(l,d,now);
            for(var station:d.stations.values()){
                if(station.printed&&loaded(l,station.origin)
                        &&l.getBlockEntity(station.origin) instanceof dev.voidaperture.orbitprint.Member member){
                    int mode=!OrbitVisuals.FX?0:station.workSinceDisplay!=0?2:
                        station.arms.values().stream().anyMatch(ArmState::enabled)?1:0;
                    member.updatePrism(mode);
                }
                station.workSinceDisplay=0;
            }
        }
    }
    private static void eject(ServerLevel l,Station s){
        var printer=s.printed?command(l,s.origin,s.owner):null;
        if(s.printed&&printer==null)return;
        for(var arm:ARM_ORDER){
            var a=s.arms.get(arm);
            if((s.ejectMask&(1<<arm.ordinal()))==0||a==null||a.ledger().buffer()==0)continue;
            var face=OrbitForgeWorld.direction(arm);
            var at=s.printed?printer.outputPosition(face):portPos(s,arm);
            if(!loaded(l,at))continue;
            var be=l.getBlockEntity(at);
            if(s.printed?be instanceof dev.voidaperture.orbitprint.Member:be instanceof Port)
                AutoOutput.pushPort(l,be,face);
        }
    }
    /** True only after the authoritative ledger has advanced or produced. */
    private boolean tryAdvance(ServerLevel l,long now,Station s,Arm arm,boolean metered,boolean mustMeter,int fluidPrice,
                               Map<Station,Boolean> attached,Map<Station,Boolean> printedAudit){
        var a=s.arms.get(arm);
        if(a==null||!a.enabled||!OrbitMoving.active(l,s))return false;
        var sample=a.ledger.sample();
        if(sample==null||sample.capacity()-a.ledger.buffer()<sample.batch())return false;
        if(s.printed&&!attached.computeIfAbsent(s,v->command(l,v.origin,v.owner)!=null))return false;
        if(sample.medium()==Medium.ITEM?!itemAllowed(item(sample,1)):!fluidAllowed(fluid(sample,1)))return false;
        if(!operational(l,s,arm))return false;
        var k=new PortKey(s,arm);
        if(!chunksLoaded(l,cachedChunks.computeIfAbsent(s,v->chunks(s)).get(arm.ordinal()))){verified.remove(k);return false;}
        if(a.ledger.progress()+1==OrbitProduction.PERIOD || !verified.containsKey(k)){
            boolean ok=s.printed?printedAudit.computeIfAbsent(s,v->audit(l,v,Set.of(arm)).permits(arm))
                                :audit(l,s,Set.of(arm)).permits(arm);
            verified.put(k,ok);
        }
        if(!Boolean.TRUE.equals(verified.get(k)))return false;
        if(R2Orbit.free(l,s)){metered=false;mustMeter=false;}
        if(metered){
            int fee=FoldOrbitWork.fee(sample,fluidPrice);
            var worked=FoldOrbitWork.advance(a.ledger,now,fee,FoldEnergy.availableAt(l,s.origin,s.owner),
                (cost,step)->FoldEnergy.tryWork(l,s.origin,s.owner,cost,step),
                next->{s.arms.put(arm,new ArmState(next,true));setDirty();});
            if(worked==FoldOrbitWork.Result.PRICE_LOCKED)s.waitPrice|=1<<arm.ordinal();
            if(worked==FoldOrbitWork.Result.WAIT_POWER)s.waitPower|=1<<arm.ordinal();
            if(worked!=FoldOrbitWork.Result.ADVANCED && worked!=FoldOrbitWork.Result.PRODUCED)return false;
        }else{
            if(mustMeter){s.waitPower|=1<<arm.ordinal();return false;}
            var stepped=a.ledger.tick(a.ledger.port(),OrbitProduction.Gate.READY,now);
            if(stepped.state()!=OrbitProduction.State.ADVANCED && stepped.state()!=OrbitProduction.State.PRODUCED)return false;
            s.arms.put(arm,new ArmState(stepped.next(),true));setDirty();
        }
        recordVisualWork(s,arm);
        return true;
    }
    /** Work lights update only when the authoritative production code has advanced an arm. */
    static void recordVisualWork(Station station,Arm arm){station.workSinceDisplay|=1<<arm.ordinal();}
    private static void broken(BlockEvent.BreakEvent e){if(e.getLevel() instanceof ServerLevel l){var d=get(l);var s=d.claims.get(e.getPos());if(s!=null){d.dirty=true;s.epoch++;}}}
    private static void placed(BlockEvent.EntityPlaceEvent e){if(e.getLevel() instanceof ServerLevel l){var d=get(l);var s=d.claims.get(e.getPos());if(s!=null){d.dirty=true;s.epoch++;}}}
    private static java.util.function.Supplier<PortKey> memberOutput(ServerLevel level,BlockPos console,Arm arm,UUID owner,
            java.util.function.BooleanSupplier live) {
        if(!level.getServer().isSameThread()||!live.getAsBoolean())return null;
        final var data=get(level);
        if(data.invalid!=null)return null;
        var s=data.stations.get(console);
        if(s==null||!s.printed||(s.outputMask&(1<<arm.ordinal()))==0)return null;
        var a=s.arms.get(arm);
        if(a==null||a.ledger.sample()==null)return null;
        long version=a.ledger.port().version(),epoch=s.epoch;
        var key=new PortKey(s,arm);
        return ()->{
            if(!level.getServer().isSameThread()||s.epoch!=epoch||!live.getAsBoolean()||
                    (s.outputMask&(1<<arm.ordinal()))==0||!data.gate(level,key))return null;
            var current=s.arms.get(arm);
            return current!=null&&current.ledger.port().version()==version?key:null;
        };
    }
    public static IItemHandler memberOutputItems(ServerLevel level,BlockPos console,Arm arm,UUID owner,
            java.util.function.BooleanSupplier live){
        var guarded=memberOutput(level,console,arm,owner,live);return guarded==null?null:outputItems(guarded,level);
    }
    public static IFluidHandler memberOutputFluids(ServerLevel level,BlockPos console,Arm arm,UUID owner,
            java.util.function.BooleanSupplier live){
        var guarded=memberOutput(level,console,arm,owner,live);return guarded==null?null:outputFluids(guarded,level);
    }
    boolean commandAction(ServerLevel l,ServerPlayer p,Station station,Arm arm,int op){
        if(!station.printed||!station.arms.containsKey(arm)
            ||command(l,station.origin,p.getUUID())==null)return false;
        var at=station.origin;var key=new PortKey(station,arm);var hand=p.getMainHandItem();
        return switch(op){
            case 0->sample(l,p,at,Direction.UP,hand,key);
            case 1->withdrawManual(l,p,at,OrbitForgeWorld.direction(arm),hand,key);
            case 2->retire(l,p,at,Direction.UP,hand,key);
            default->false;
        };
    }
    static boolean sample(ServerLevel l,ServerPlayer p,BlockPos at,Direction face,ItemStack hand) {
        var d=get(l);return sample(l,p,at,face,hand,d.ports.get(at));
    }
    private static boolean sample(ServerLevel l,ServerPlayer p,BlockPos at,Direction face,ItemStack hand,PortKey k){
        var d=get(l); if(face!=Direction.UP||k==null||!may(l,p,at)||!d.playerGate(l,k,p))return false;
        var arm=k.station.arms.get(k.arm); if(arm.ledger.sample()!=null||hand.isEmpty()||arm.ledger.port().version()==Long.MAX_VALUE)return false;
        Sample s=OrbitForgeBoundary.item(hand,stack->k.station.program.enabled()?programSampleAllowed(stack):itemAllowed(stack));
        ItemStack returned=ItemStack.EMPTY;
        if(s==null&&(hand.is(Items.WATER_BUCKET)||hand.is(Items.LAVA_BUCKET))&&hand.getCount()==1&&!hand.hasTag()){
            s=OrbitForgeBoundary.fluid(new FluidStack(hand.is(Items.WATER_BUCKET)?Fluids.WATER:Fluids.LAVA,1000),OrbitMachine::fluidAllowed);
            returned=new ItemStack(Items.BUCKET);
        }
        if(s==null)return false;
        var next=arm.ledger.configure(s);
        hand.shrink(1); if(!returned.isEmpty())p.setItemInHand(InteractionHand.MAIN_HAND,returned);
        k.station.arms.put(k.arm,new ArmState(next,arm.enabled));d.setDirty();return true;
    }
    static boolean withdrawManual(ServerLevel l,ServerPlayer p,BlockPos at,Direction face,ItemStack hand){
        var d=get(l);return withdrawManual(l,p,at,face,hand,d.ports.get(at));
    }
    private static boolean withdrawManual(ServerLevel l,ServerPlayer p,BlockPos at,Direction face,ItemStack hand,PortKey k){
        var d=get(l);
        if(k==null||face!=OrbitForgeWorld.direction(k.arm)||!may(l,p,at)||!d.playerGate(l,k,p))return false;
        var arm=k.station.arms.get(k.arm);var s=arm.ledger.sample();if(s==null)return false;
        if(s.medium()==Medium.FLUID && hand.is(Items.BUCKET)&&hand.getCount()==1&&!hand.hasTag()&&arm.ledger.buffer()>=1000){
            var f=fluid(s,1000);if(f.isEmpty())return false;
            var take=arm.ledger.withdraw(arm.ledger.port(),OrbitProduction.Gate.READY,1000,true);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(f.getFluid()==Fluids.WATER?Items.WATER_BUCKET:Items.LAVA_BUCKET));
            k.station.arms.put(k.arm,new ArmState(take.next(),arm.enabled));d.setDirty();return true;
        }
        if(s.medium()!=Medium.ITEM||!hand.isEmpty())return false;
        var result=item(s,Math.min(arm.ledger.buffer(),s.stackCap()));
        if(result.isEmpty())return false;
        int requested=result.getCount(); p.getInventory().add(result);int accepted=requested-result.getCount();if(accepted==0)return false;
        var take=arm.ledger.withdraw(arm.ledger.port(),OrbitProduction.Gate.READY,accepted,false);
        k.station.arms.put(k.arm,new ArmState(take.next(),arm.enabled));d.setDirty();return true;
    }
    static boolean retire(ServerLevel l,ServerPlayer p,BlockPos at,Direction face,ItemStack hand){
        var d=get(l);return retire(l,p,at,face,hand,d.ports.get(at));
    }
    private static boolean retire(ServerLevel l,ServerPlayer p,BlockPos at,Direction face,ItemStack hand,PortKey k){
        var d=get(l);
        if(k==null||face!=Direction.UP||!may(l,p,at)||!d.playerGate(l,k,p)
           ||k.station.program.enabled()&&k.station.program.armBusy(k.arm))return false;
        var arm=k.station.arms.get(k.arm);var s=arm.ledger.sample();
        if(s==null||arm.enabled||arm.ledger.buffer()!=0)return false;
        var release=arm.ledger.retireSample(arm.ledger.port(),OrbitProduction.Gate.READY);
        if(release.backing()==null)return false;
        if(s.medium()==Medium.FLUID){
            if(!hand.is(Items.BUCKET)||hand.getCount()!=1||hand.hasTag())return false;
            var f=fluid(s,1000); if(f.isEmpty())return false;
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(f.getFluid()==Fluids.WATER?Items.WATER_BUCKET:Items.LAVA_BUCKET));
        } else {
            var ret=item(s,1);if(ret.isEmpty()||!p.getInventory().add(ret)||!ret.isEmpty())return false;
        }
        k.station.arms.put(k.arm,new ArmState(release.next(),false));d.setDirty();return true;
    }
    private static class Base extends Block{
        Base(){super(Properties.of().strength(4,8).requiresCorrectToolForDrops().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).sound(SoundType.METAL));}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            return MachineBoundary.permits(c.getLevel(),c.getClickedPos())?defaultBlockState():null;
        }
    }
    private static class Lens extends Base{
        Lens(){registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACE);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            var state=super.getStateForPlacement(c);return state==null?null:state.setValue(FACE,c.getHorizontalDirection().getOpposite());
        }
    }
    private static boolean validSite(ServerLevel level,BlockPos pos,ServerPlayer player){
        if(get(level).stations.containsKey(pos))return true;
        int lo=level.getMinBuildHeight(),hi=level.getMaxBuildHeight()-33;
        if(Layout.COMPACT_V3.aligned(pt(pos))&&pos.getY()>=lo&&pos.getY()<=hi)return true;
        player.displayClientMessage(Component.translatable("orbit.va.site",OrbitShape.nearestAxis(pos.getX()),
            Math.max(lo,Math.min(hi,pos.getY())),OrbitShape.nearestAxis(pos.getZ())),false);
        return false;
    }
    private static class Core extends Base{
        @Override public void setPlacedBy(Level l,BlockPos p,BlockState state,net.minecraft.world.entity.LivingEntity actor,ItemStack item){
            if(l instanceof ServerLevel w&&actor instanceof ServerPlayer sp)validSite(w,p,sp);
            if(BuildPrinter.AVAILABLE && l instanceof ServerLevel w && actor instanceof ServerPlayer sp &&
                !sp.isCreative() && !(sp instanceof net.minecraftforge.common.util.FakePlayer)){
                var d=get(w);
                if(!d.stations.containsKey(p)&&d.constructionOwners.size()<1024)
                    d.constructionOwners.put(p.immutable(),sp.getUUID());
            }
        }
        @Override public void onRemove(BlockState state,Level l,BlockPos p,BlockState next,boolean moving){
            if(!next.is(this)&&l instanceof ServerLevel w){
                BuildPrinter.coreRemoved(w,p,BuildPrinter.Kind.ORBIT);
                var d=get(w);d.constructionPermits.remove(p);d.constructionOwners.remove(p);d.expansionAppearance.remove(p);
            }
            super.onRemove(state,l,p,next,moving);
        }
        @Override public InteractionResult use(BlockState state,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(l instanceof ServerLevel server && player instanceof ServerPlayer sp && may(server,sp,p) && validSite(server,p,sp))
                OrbitMenu.open(server,sp,p);
            return InteractionResult.sidedSuccess(l.isClientSide());
        }
    }
    private static class Beacon extends Lens implements EntityBlock{
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new Port(pos,state);}
        @Override public InteractionResult use(BlockState state,Level l,BlockPos p,Player pl,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(l instanceof ServerLevel server&&pl instanceof ServerPlayer sp){
                var side=hit.getDirection();var key=get(server).ports.get(p);
                if(key==null||!may(server,sp,p))return InteractionResult.FAIL;
                boolean top=side==Direction.UP;
                if(!top&&side!=OrbitForgeWorld.direction(key.arm)){
                    sp.displayClientMessage(Component.literal("顶部管理样本，外侧领取产物。"),true);return InteractionResult.CONSUME;
                }
                DeviceOptions.open(sp,p,"分臂信标",Component.literal(top?"主手提交样本。取回前请暂停并清空产物。":"空手领取物品，使用空桶领取流体。"),action->{
                    if(get(server).ports.get(p)!=key)return;
                    var held=sp.getMainHandItem();
                    boolean done=!top?withdrawManual(server,sp,p,side,held):
                        action==0?sample(server,sp,p,side,held):retire(server,sp,p,side,held);
                    sp.displayClientMessage(Component.translatable(done?"orbit.va.done":"orbit.va.reject"),true);
                },top?new String[]{"提交样本","取回样本"}:new String[]{"领取产物"});
            }
            return InteractionResult.sidedSuccess(l.isClientSide());
        }
    }
    static final class Port extends BlockEntity {
        private record Binding(PortKey key,Direction side,long epoch,long sampleVersion){}
        private Outputs outputs;
        private boolean outputsActive=true;
        Port(BlockPos p,BlockState s){super(PORT.get(),p,s);}
        PortKey key(Direction side){
            if(!outputsActive||isRemoved()||side==null||!(level instanceof ServerLevel l)||!l.getServer().isSameThread()||!loaded(l,worldPosition))return null;
            var d=get(l);var k=d.ports.get(worldPosition);
            return k!=null&&OrbitForgeWorld.direction(k.arm)==side&&d.gate(l,k)?k:null;
        }
        @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
            if(cap!=ForgeCapabilities.ITEM_HANDLER&&cap!=ForgeCapabilities.FLUID_HANDLER)return super.getCapability(cap,side);
            if(side==null||!getBlockState().hasProperty(FACE)||side!=getBlockState().getValue(FACE))return super.getCapability(cap,side);
            var binding=currentBinding(side);
            var old=outputs;
            if(binding==null){
                outputs=null;
                if(old!=null)old.invalidate();
                return super.getCapability(cap,side);
            }
            if(old==null||!old.binding.equals(binding)){
                outputs=new Outputs(binding,(ServerLevel)level);
                if(old!=null)old.invalidate();
            }
            var current=outputs;
            if(current==null)return LazyOptional.empty();
            return cap==ForgeCapabilities.ITEM_HANDLER?current.items.cast():current.fluids.cast();
        }
        private Binding currentBinding(Direction side){
            var k=key(side);
            return k==null?null:new Binding(k,side,k.station.epoch,k.station.arms.get(k.arm).ledger.port().version());
        }
        @Override public void invalidateCaps(){
            outputsActive=false;
            super.invalidateCaps();
            var old=outputs;
            outputs=null;
            if(old!=null)old.invalidate();
        }
        @Override public void reviveCaps(){
            super.reviveCaps();
            outputsActive=true;
        }
        private final class Outputs {
            private final Binding binding;
            private final LazyOptional<IItemHandler> items;
            private final LazyOptional<IFluidHandler> fluids;
            Outputs(Binding binding,ServerLevel world){
                this.binding=binding;
                items=LazyOptional.of(()->outputItems(this::liveKey,world));
                fluids=LazyOptional.of(()->outputFluids(this::liveKey,world));
            }
            private PortKey liveKey(){
                return outputs==this&&binding.equals(currentBinding(binding.side()))?binding.key():null;
            }
            private void invalidate(){
                items.invalidate();
                fluids.invalidate();
            }
        }
    }
    private static int exportable(PortKey k,ArmState a){
        return k.station.printed&&k.station.program.enabled()?k.station.program.exportable(k.arm,a.ledger.buffer()):a.ledger.buffer();
    }
    private static void exported(PortKey k,int units){
        if(k.station.printed&&k.station.program.enabled())k.station.program.exported(k.arm,units);
    }
    static IItemHandler outputItems(java.util.function.Supplier<PortKey> guarded,ServerLevel level){
        return new IItemHandler(){
                public int getSlots(){return 9;}
                public ItemStack getStackInSlot(int slot){var key=guarded.get();if(key==null||slot<0||slot>=9)return ItemStack.EMPTY;var a=key.station.arms.get(key.arm);var s=a.ledger.sample();return s==null?ItemStack.EMPTY:item(s,Math.max(0,Math.min(s.stackCap(),exportable(key,a)-slot*s.stackCap())));}
                public int getSlotLimit(int slot){return 64;}
                public boolean isItemValid(int slot,ItemStack item){return false;}
                public ItemStack insertItem(int slot,ItemStack item,boolean simulate){return item;}
                public ItemStack extractItem(int slot,int amount,boolean simulate){
                    var key=guarded.get();if(AutoOutput.busy()||key==null||amount<=0||slot<0||slot>=9)return ItemStack.EMPTY;
                    var a=key.station.arms.get(key.arm);var s=a.ledger.sample();if(s==null||s.medium()!=Medium.ITEM)return ItemStack.EMPTY;
                    var take=a.ledger.withdraw(a.ledger.port(),OrbitProduction.Gate.READY,Math.min(amount,Math.max(0,Math.min(s.stackCap(),exportable(key,a)-slot*s.stackCap()))),false);
                    var result=item(s,take.removed());
                    if(!simulate&&!result.isEmpty()){exported(key,take.removed());key.station.arms.put(key.arm,new ArmState(take.next(),a.enabled));get(level).setDirty();}
                    return result;
                }
            };
    }

    static IFluidHandler outputFluids(java.util.function.Supplier<PortKey> guarded,ServerLevel level){
        return new IFluidHandler(){
                public int getTanks(){return 1;}
                public FluidStack getFluidInTank(int tank){var key=guarded.get();if(key==null||tank!=0)return FluidStack.EMPTY;var a=key.station.arms.get(key.arm);return fluid(a.ledger.sample(),exportable(key,a));}
                public int getTankCapacity(int tank){return tank==0?4000:0;}
                public boolean isFluidValid(int tank,FluidStack s){return false;}
                public int fill(FluidStack s,FluidAction action){return 0;}
                public FluidStack drain(FluidStack stack,FluidAction action){if(stack.isEmpty()||stack.hasTag()||!getFluidInTank(0).isFluidEqual(stack))return FluidStack.EMPTY;return drain(stack.getAmount(),action);}
                public FluidStack drain(int amount,FluidAction action){
                    var key=guarded.get();if(AutoOutput.busy()||key==null||amount<=0)return FluidStack.EMPTY;var a=key.station.arms.get(key.arm);var s=a.ledger.sample();
                    if(s==null||s.medium()!=Medium.FLUID)return FluidStack.EMPTY;
                    var take=a.ledger.withdraw(a.ledger.port(),OrbitProduction.Gate.READY,Math.min(amount,exportable(key,a)),false);var result=fluid(s,take.removed());
                    if(action.execute()&&!result.isEmpty()){exported(key,take.removed());key.station.arms.put(key.arm,new ArmState(take.next(),a.enabled));get(level).setDirty();}
                    return result;
                }
            };
    }

}
