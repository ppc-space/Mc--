package dev.voidaperture;

import dev.voidaperture.projection.ProjectionModule;
import dev.voidaperture.projection.RingAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;
import java.nio.file.Files;
import java.util.*;
import static dev.voidaperture.VoidAperture.ID;

/**
 * Optional 5x2x5 observer. Its only authority is the structural claim on 21 real cells.
 * The projector owns the timer, isolation, real stock and receipt even if this controller vanishes.
 */
@Mod.EventBusSubscriber(modid=ID)
public final class CriticalRing extends SavedData {
    private static final String NAME = ID + "_critical_rings";
    private static final DirectionProperty FRONT = BlockStateProperties.HORIZONTAL_FACING;
    private static final IntegerProperty SIGNAL = IntegerProperty.create("signal",0,2);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    public static final RegistryObject<Block> CONTROL = BLOCKS.register("critical_ring_controller",Controller::new);
    static final RegistryObject<MenuType<RingMenu>> MENU = VoidAperture.MENUS.register("critical_ring",
            () -> new MenuType<>(RingMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        VoidAperture.ITEMS.register("critical_ring_controller",()->new BlockItem(CONTROL.get(), new Item.Properties()));
    }

    private final Map<BlockPos,Station> stations = new HashMap<>(), claims = new HashMap<>();
    private boolean locked;
    private CriticalRing() {}

    enum Role { CONTROL, FRAME, PROJECTOR, QUARTZ_PROBE }
    enum Fault { NONE, UNLOADED, CONFLICT, MISSING, OWNER, PERMISSION, STALE }
    record Check(Fault fault, BlockPos pos, Role role, RingAccess.Reading reading) {
        boolean ok(){return fault==Fault.NONE;}
    }
    static final class Station {
        final BlockPos pos,center;
        final Direction front;
        final UUID owner;
        final Map<BlockPos,Role> footprint = new LinkedHashMap<>();
        UUID projector;
        boolean observationPaused;
        long epoch, generation;
        Station(BlockPos pos,Direction front,UUID owner) {
            if (!front.getAxis().isHorizontal()) throw new IllegalArgumentException("Invalid ring axis");
            this.pos=pos.immutable(); this.front=front; this.owner=owner;
            center=pos.relative(front.getOpposite(),2).immutable();
            for(int depth=0;depth<5;depth++) for(int dx=-2;dx<=2;dx++) {
                int edge=Math.abs(dx);
                if(edge!=2 && depth!=0 && depth!=4)continue;
                BlockPos p=this.pos.relative(front.getOpposite(),depth).relative(front.getClockWise(),dx);
                footprint.put(p,p.equals(pos)?Role.CONTROL:Role.FRAME);
                if(edge==2 && (depth==0 || depth==4)) footprint.put(p.above(),Role.QUARTZ_PROBE);
            }
            footprint.put(center,Role.PROJECTOR);
            if (footprint.size()!=21) throw new IllegalStateException("Bad ring geometry");
        }
        boolean bound(){return projector!=null;}
        boolean current(RingAccess.Reading r){return bound() && r!=null && projector.equals(r.id()) && epoch==r.epoch();}
        CompoundTag save(){
            CompoundTag tag=new CompoundTag();
            tag.putLong("Controller",pos.asLong());tag.putString("Facing",front.getName());tag.putUUID("Owner",owner);
            if (observationPaused) tag.putBoolean("ObservationPaused",true);
            if (bound()){tag.putUUID("Projector",projector);tag.putLong("Round",epoch);}
            return tag;
        }
    }
    static CriticalRing get(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(CriticalRing::read,()->{
            var data=new CriticalRing();
            var dir=DimensionType.getStorageFolder(l.dimension(),l.getServer().getWorldPath(LevelResource.ROOT));
            if(!Files.notExists(dir.resolve("data").resolve(NAME+".dat"))){
                data.locked=true;
                VoidAperture.LOG.error("Unreadable critical ring registry; refusing to overwrite");
            }
            return data;
        },NAME);
    }
    @Override public boolean isDirty(){return !locked && super.isDirty();}
    @Override public CompoundTag save(CompoundTag tag) {
        if(locked)throw new IllegalStateException("Critical ring registry locked");
        tag.putInt("Version",1);
        ListTag all=new ListTag();
        stations.values().stream().sorted(Comparator.comparing(s->s.pos)).forEach(s->all.add(s.save()));
        tag.put("Stations",all);return tag;
    }
    private static CriticalRing read(CompoundTag tag) {
        var data=new CriticalRing();
        try {
            if(tag.getInt("Version")!=1)throw new IllegalArgumentException("Version");
            for(var t:tag.getList("Stations",Tag.TAG_COMPOUND)) {
                CompoundTag n=(CompoundTag)t;
                Station s=new Station(BlockPos.of(n.getLong("Controller")),
                        Objects.requireNonNull(Direction.byName(n.getString("Facing"))),n.getUUID("Owner"));
                if(data.stations.put(s.pos,s)!=null)throw new IllegalArgumentException("Duplicate station");
                s.observationPaused=n.getBoolean("ObservationPaused");
                if(n.hasUUID("Projector")){
                    s.projector=n.getUUID("Projector");s.epoch=n.getLong("Round");
                    if(s.epoch<1)throw new IllegalArgumentException("Bad round");
                    for(BlockPos p:s.footprint.keySet())
                        if(data.claims.put(p,s)!=null)throw new IllegalArgumentException("Duplicate ring claim");
                }
            }
            if(!data.save(new CompoundTag()).equals(tag))throw new IllegalArgumentException("Lossy decode");
        }catch(RuntimeException ex){
            data.locked=true;VoidAperture.LOG.error("Invalid critical ring registry; restore known backup",ex);
        }
        return data;
    }

    public static boolean claimed(ServerLevel l,BlockPos p) {
        CriticalRing r=get(l);
        return r.locked || r.claims.containsKey(p);
    }
    /** Read other machine claim tables without walking their validation paths. */
    public static boolean otherClaim(ServerLevel l,BlockPos p) {
        var manager=ApertureManager.get(l);
        return manager.locked() || MachineBoundary.logisticsClaim(l,p) || Singularity.claimed(l,p) || OrbitMachine.claimed(l,p);
    }
    private static boolean loaded(ServerLevel l,BlockPos p){
        return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;
    }
    private static boolean matches(BlockState state,Role role,Direction d){
        return switch(role){
            case CONTROL -> state.is(CONTROL.get()) && state.getValue(FRONT)==d;
            case PROJECTOR -> state.is(ProjectionModule.MACHINE.get());
            case QUARTZ_PROBE -> state.is(Blocks.AMETHYST_BLOCK);
            case FRAME -> state.is(WarehouseBlocks.FRAME.get());
        };
    }
    private Check verify(ServerLevel l,Station s,ServerPlayer actor){
        // No forced loads, not even for validation; an unknown footprint is never treated as missing.
        for(var c:s.footprint.entrySet())if(!loaded(l,c.getKey()))
            return new Check(Fault.UNLOADED,c.getKey(),c.getValue(),null);
        for(var c:s.footprint.entrySet()){
            BlockPos p=c.getKey();Role role=c.getValue();
            Station prior=claims.get(p);
            if((prior!=null && prior!=s) || otherClaim(l,p))return new Check(Fault.CONFLICT,p,role,null);
            if(!l.getWorldBorder().isWithinBounds(p) || !matches(l.getBlockState(p),role,s.front))
                return new Check(Fault.MISSING,p,role,null);
            if(actor!=null && !l.mayInteract(actor,p))return new Check(Fault.PERMISSION,p,role,null);
        }
        var read=RingAccess.read(l,s.center,s.owner);
        if(read==null)return new Check(Fault.OWNER,s.center,Role.PROJECTOR,null);
        if(s.bound() && !s.current(read))return new Check(Fault.STALE,s.center,Role.PROJECTOR,null);
        return new Check(Fault.NONE,s.center,Role.PROJECTOR,read);
    }
    private void detach(Station s){
        if(!s.bound())return;
        for(var p:s.footprint.keySet())claims.remove(p,s);
        s.projector=null;s.epoch=0;s.generation++;
        setDirty();
    }
    boolean warpVacant(BlockPos core){return !locked&&!stations.containsKey(core);}
    boolean warpForm(ServerLevel l,BlockPos core,ServerPlayer p){
        Station s=stations.get(core);
        return !locked&&s!=null&&bind(l,s,p).ok()&&s.bound();
    }
    boolean warpIdle(ServerLevel l,BlockPos core,UUID owner){
        Station s=stations.get(core);
        return !locked&&s!=null&&s.owner.equals(owner)&&RingAccess.removable(l,s.center,owner);
    }
    private void removed(ServerLevel l,BlockPos p) {
        if(locked)return;
        Station s=stations.remove(p);
        if(s!=null){detach(s);setDirty();}
    }
    private void signal(ServerLevel l,Station s,Check check) {
        if(!loaded(l,s.pos))return;
        var old=l.getBlockState(s.pos);
        if(!matches(old,Role.CONTROL,s.front))return;
        var t=check.reading;
        int mode=s.observationPaused || !s.current(t)?0:t.load()>=128 || t.isolated() || t.settling()?2:1;
        if(old.getValue(SIGNAL)!=mode)l.setBlock(s.pos,old.setValue(SIGNAL,mode),Block.UPDATE_CLIENTS);
        if(mode==2 && (t.load()>=128 || t.isolated()) && l.getGameTime()%(t.load()>=192?5:20)==0)
            s.footprint.forEach((p,r)->{
                if(r==Role.QUARTZ_PROBE)l.sendParticles(ParticleTypes.END_ROD,p.getX()+.5,p.getY()+1.08,p.getZ()+.5,1,.06,.02,.06,0);
            });
    }
    private Check check(ServerLevel l, Station s, ServerPlayer who){
        var result=verify(l,s,who);
        if(s.bound() && !result.ok() && result.fault!=Fault.UNLOADED && result.fault!=Fault.PERMISSION)
            detach(s);
        return result;
    }
    private Check bind(ServerLevel l, Station s, ServerPlayer who){
        Check c=check(l,s,who);
        if(c.ok() && !s.bound() && !s.observationPaused){
            FormationFx.flash(l,s.center,0xbf94ff);
            s.projector=c.reading.id();s.epoch=c.reading.epoch();s.generation++;
            for(BlockPos p:s.footprint.keySet())claims.put(p,s);
            setDirty();
        }
        signal(l,s,c);return c;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tick(TickEvent.LevelTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !(e.level instanceof ServerLevel l))return;
        CriticalRing r=get(l);
        if(r.locked)return;
        for(var s:List.copyOf(r.stations.values())){
            if(!loaded(l,s.pos))continue;
            if(!matches(l.getBlockState(s.pos),Role.CONTROL,s.front)){r.removed(l,s.pos);continue;}
            if(!s.bound()){
                if(l.getBlockState(s.pos).getValue(SIGNAL)!=0)r.signal(l,s,new Check(Fault.STALE,s.pos,Role.CONTROL,null));
                continue;
            }
            if(l.getGameTime()%5==0)r.signal(l,s,r.check(l,s,null));
        }
    }
    @SubscribeEvent public static void changed(BlockEvent.NeighborNotifyEvent e){
        if(!(e.getLevel() instanceof ServerLevel l) || !l.getServer().isSameThread())return;
        var r=get(l);if(r.locked)return;
        var s=r.claims.get(e.getPos());if(s==null || !loaded(l,e.getPos()))return;
        if(!matches(l.getBlockState(e.getPos()),s.footprint.get(e.getPos()),s.front))r.detach(s);
    }
    @SubscribeEvent public static void onBreak(BlockEvent.BreakEvent e) {
        if(!(e.getLevel() instanceof ServerLevel l) || !e.getState().is(ProjectionModule.MACHINE.get()))return;
        if(dev.voidaperture.orbitprint.WarpSurvival.checkingRemoval(l,e.getPos()))return;
        var r=get(l);var s=r.claims.get(e.getPos());
        if(s==null || r.locked || !r.check(l,s,null).ok() && !s.bound())return;
        e.setCanceled(true);
        if(e.getPlayer() instanceof ServerPlayer p)p.displayClientMessage(Component.literal("请先拆下试验环探头，解除结构绑定"),true);
    }

    static boolean accessible(ServerPlayer p,ServerLevel l,Station s){
        return s!=null && p.serverLevel()==l && l.getServer().isSameThread() && p.isAlive() && p.mayBuild()
                && !p.isSpectator()  && l.mayInteract(p,s.pos)
                && l.getWorldBorder().isWithinBounds(s.pos) && loaded(l,s.pos)
                && matches(l.getBlockState(s.pos),Role.CONTROL,s.front) && new AABB(s.pos).distanceToSqr(p.getEyePosition())<=25;
    }
    static final class Session {
        final ServerLevel level;
        final CriticalRing registry;
        final Station station;
        final ServerPlayer viewer;
        final long generation, revision;
        Session(ServerPlayer p,CriticalRing r,Station s,Check check){
            viewer=p;level=p.serverLevel();registry=r;station=s;
            generation=s.generation;revision=check.ok()?check.reading.revision():-1;
        }
        boolean valid(ServerPlayer p){
            return viewer==p && !registry.locked && registry.stations.get(station.pos)==station
                    && station.generation==generation && accessible(p,level,station);
        }
        Check read(){return registry.check(level,station,viewer);}
        BuildPrinter.Blueprint printerPlan(){
            List<BuildPrinter.Cell> cells=new ArrayList<>();
            station.footprint.forEach((at, role) -> cells.add(switch(role){
                case CONTROL -> BuildPrinter.Cell.existing(at, state -> matches(state, role, station.front));
                case PROJECTOR -> BuildPrinter.Cell.existing(at, state -> {
                    if (!matches(state, role, station.front) || registry.claims.get(at)!=null
                            && registry.claims.get(at)!=station || otherClaim(level,at)) return false;
                    var instrument=RingAccess.read(level,at,station.owner);
                    return instrument!=null && (!station.bound() || station.current(instrument));
                });
                case FRAME -> BuildPrinter.Cell.place(at, WarehouseBlocks.FRAME.get().defaultBlockState());
                case QUARTZ_PROBE -> BuildPrinter.Cell.place(at, Blocks.AMETHYST_BLOCK.defaultBlockState());
            }));
            return new BuildPrinter.Blueprint(BuildPrinter.Kind.RING,1,level,station.pos,station.owner,(p,at)->{
                if (registry.locked || registry.stations.get(station.pos)!=station || !accessible(p,level,station)
                        || otherClaim(level,at)) return false;
                Station existing=registry.claims.get(at);
                if (existing!=null && existing!=station) return false;
                // Face-keyed anchors are not ring structure parts, including a neighbor's exit space.
                var manager=ApertureManager.get(level);
                for(Direction face:Direction.values())
                    if(manager.at(new Surface(at,face))!=null
                            || manager.at(new Surface(at.relative(face),face.getOpposite()))!=null) return false;
                return true;
            },cells);
        }
        boolean power(){
            if(!valid(viewer))return false;
            if(station.observationPaused){
                Check check=read();
                if(!check.ok() || !valid(viewer))return false;
                station.observationPaused=false;
                registry.bind(level,station,viewer);
            }else{
                // This is only the observer's power; never release a projector's persistent isolation.
                station.observationPaused=true;
                registry.signal(level,station,new Check(Fault.STALE,station.pos,Role.CONTROL,null));
            }
            registry.setDirty();
            return true;
        }
        boolean action(int action){
            if(!valid(viewer) || station.observationPaused)return false;
            Check check=read();var t=check.reading;
            if(!check.ok() || !station.current(t) || t.revision()!=revision || !valid(viewer))return false;
            return switch (action) {
                case 0 -> RingAccess.isolate(viewer,station.center,t.id(),t.epoch(),revision);
                case 1 -> RingAccess.inspect(viewer,station.center,t.id(),t.epoch());
                default -> false;
            };
        }
    }
    static Session open(ServerPlayer p,BlockPos pos) {
        ServerLevel l=p.serverLevel();CriticalRing r=get(l);Station s=r.stations.get(pos);
        if(r.locked || !accessible(p,l,s))return null;
        return new Session(p,r,s,r.bind(l,s,p));
    }

    private static final class Controller extends Block {
        @Override public void animateTick(net.minecraft.world.level.block.state.BlockState state,net.minecraft.world.level.Level level,BlockPos pos,net.minecraft.util.RandomSource random){
            if(state.getValue(SIGNAL)!=0)FormationFx.face(level,pos,state.getValue(FRONT),0xbf94ff);
        }
        Controller(){
            super(Properties.of().strength(3.5F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK));
            registerDefaultState(defaultBlockState().setValue(FRONT,Direction.NORTH).setValue(SIGNAL,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FRONT,SIGNAL);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            return defaultBlockState().setValue(FRONT,c.getHorizontalDirection().getOpposite());
        }
        @Override public void setPlacedBy(Level world, BlockPos pos,BlockState state,LivingEntity who,ItemStack stack){
            if(world instanceof ServerLevel l && who instanceof ServerPlayer p && p.mayBuild() && !p.isSpectator()){
                var data=get(l); if(data.locked)return;
                data.removed(l,pos);
                data.stations.put(pos.immutable(),new Station(pos,state.getValue(FRONT),p.getUUID()));
                data.setDirty();
            }
        }
        @Override public void onRemove(BlockState old,Level world,BlockPos pos,BlockState next,boolean moving){
            if(!next.is(this) && world instanceof ServerLevel l){BuildPrinter.coreRemoved(l,pos,BuildPrinter.Kind.RING);get(l).removed(l,pos);}
            super.onRemove(old,world,pos,next,moving);
        }
        @Override public InteractionResult use(BlockState state,Level l,BlockPos pos,Player who,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND || !who.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(who instanceof ServerPlayer p){
                if(dev.voidaperture.orbitprint.WarpConstruction.interact(p,pos))return InteractionResult.CONSUME;
                var session=open(p,pos);
                if(session==null)p.displayClientMessage(Component.literal("请确认建造权限和距离"),true);
                else p.openMenu(new SimpleMenuProvider((n,inv,actor)->new RingMenu(n,inv,session),Component.literal("临界试验环")));
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
    }
}
