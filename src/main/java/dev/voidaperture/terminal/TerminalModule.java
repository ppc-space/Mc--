package dev.voidaperture.terminal;

import dev.voidaperture.*;
import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;
import java.nio.file.Files;
import java.util.*;
import static dev.voidaperture.terminal.TerminalPlan.*;

@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class TerminalModule {
    private TerminalModule(){}
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,s);}
    private static final RegistryObject<Block> MACHINE=RegistryObject.create(id("terminal_projector"),ForgeRegistries.BLOCKS);
    private static final RegistryObject<Block> MARKER=RegistryObject.create(id("terminal_image"),ForgeRegistries.BLOCKS);
    private static final RegistryObject<Item> KIT=RegistryObject.create(id("terminal_projector"),ForgeRegistries.ITEMS);
    static final RegistryObject<MenuType<TerminalMenu>> MENU=RegistryObject.create(id("terminal_projector"),ForgeRegistries.MENU_TYPES);
    private static final IntegerProperty STYLE=IntegerProperty.create("style",0,Material.values().length-1);
    private static final BooleanProperty LIT=BlockStateProperties.LIT;
    private static final String SERIAL="TerminalOrder";
    private static final int SAFE_FLAGS=2|16|32;

    @Mod.EventBusSubscriber(modid=VoidAperture.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration(){}
        @SubscribeEvent public static void register(RegisterEvent e){
            e.register(Registries.BLOCK,MACHINE.getId(),Machine::new);
            e.register(Registries.BLOCK,MARKER.getId(),Marker::new);
            e.register(Registries.ITEM,KIT.getId(),()->new Kit(MACHINE.get(),new Item.Properties().stacksTo(1)));
            e.register(Registries.MENU,MENU.getId(),()->new MenuType<>(TerminalMenu::new,FeatureFlags.DEFAULT_FLAGS));
        }
    }

    private static final class Kit extends BlockItem {
        Kit(Block block,Properties props){super(block,props);}
        @Override protected BlockState getPlacementState(BlockPlaceContext c){
            if(c.getLevel() instanceof ServerLevel l){
                if(!(c.getPlayer() instanceof ServerPlayer p)||!eligible(p,c.getClickedPos())||!MachineBoundary.permits(l,c.getClickedPos()))return null;
                var book=Ledger.get(l);var order=order(c.getItemInHand());
                if(book.frozen || order==null || !book.issued.contains(order) || book.installed(order) || book.at(l,c.getClickedPos())!=null)return null;
            }
            return super.getPlacementState(c);
        }
    }
    private static final class Machine extends HorizontalDirectionalBlock {
        Machine(){super(Properties.of().strength(-1,3_600_000F).noLootTable().pushReaction(PushReaction.BLOCK).noOcclusion().sound(SoundType.METAL));
            registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
        @Override public void setPlacedBy(Level w,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack){
            if(w instanceof ServerLevel l && placer instanceof ServerPlayer p){
                var order=order(stack);
                if(order!=null)Ledger.get(l).install(l,pos,p.getUUID(),order);
            }
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(w instanceof ServerLevel && actor instanceof ServerPlayer p)useMachine(p,pos);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
    private static final class Marker extends Block{
        Marker(){super(Properties.of().strength(-1,3_600_000F).noLootTable().noCollission().noOcclusion().pushReaction(PushReaction.BLOCK)
                    .lightLevel(s->lamp(s)&&s.getValue(LIT)?15:0));
            registerDefaultState(defaultBlockState().setValue(STYLE,0).setValue(LIT,false));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(STYLE,LIT);}
        @Override public InteractionResult use(BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND||!player.getMainHandItem().isEmpty()||!lamp(s))return InteractionResult.PASS;
            if(w instanceof ServerLevel l&&player instanceof ServerPlayer owner){
                var ledger=Ledger.get(l);
                if(!ledger.frozen&&eligible(owner,p)&&MachineBoundary.permits(l,p)
                        &&ledger.lampOwner(l,p,owner.getUUID()))
                    l.setBlock(p,s.cycle(LIT),SAFE_FLAGS);
                else note(owner,"permission");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
    private static UUID order(ItemStack s){var t=s.getTag();return t!=null&&t.size()==1&&t.hasUUID(SERIAL)?t.getUUID(SERIAL):null;}
    private static ItemStack packed(UUID order){var s=new ItemStack(KIT.get());s.getOrCreateTag().putUUID(SERIAL,order);return s;}
    private static boolean eligible(ServerPlayer p,BlockPos pos){
        return p.getServer().isSameThread()&&p.isAlive()&&!p.isSpectator()&&!p.isRemoved()&&p.mayBuild()&&!(p instanceof FakePlayer)
            &&new AABB(pos).distanceToSqr(p.getEyePosition())<=25&&p.serverLevel().mayInteract(p,pos);
    }
    private static void note(ServerPlayer p,String key,Object... parts){
        if(p.containerMenu instanceof TerminalMenu menu)menu.report(p,key,parts);
        var display=Arrays.stream(parts).map(v->v instanceof BlockPos pos?pos.toShortString():v).toArray();
        p.displayClientMessage(Component.translatable("terminal.void_aperture."+key,display),true);
    }
    private static Item registered(String s){return ForgeRegistries.ITEMS.getValue(id(s));}
    static Item material(Material m){return switch(m){
        case STONE->Items.STONE; case GLASS->Items.GLASS; case AMETHYST_BLOCK->Items.AMETHYST_BLOCK; case COPPER_BLOCK->Items.COPPER_BLOCK;
        case POLISHED_DEEPSLATE->Items.POLISHED_DEEPSLATE; case POLISHED_BLACKSTONE->Items.POLISHED_BLACKSTONE;
        case BASALT->Items.BASALT; case QUARTZ_BLOCK->Items.QUARTZ_BLOCK; case IRON_BLOCK->Items.IRON_BLOCK;
        case GOLD_BLOCK->Items.GOLD_BLOCK; case DARK_PRISMARINE->Items.DARK_PRISMARINE; case REDSTONE_LAMP->Items.REDSTONE_LAMP;
    };}
    private static Map<Item,Integer> demand(Collection<Material> nn){
        var result=new LinkedHashMap<Item,Integer>();for(Material m:nn)result.merge(material(m),1,Integer::sum);return result;
    }

    /** Shift + use the genuine material on a workbench; no vanilla recipe preview/shift-craft side effects. */
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void assemble(PlayerInteractEvent.RightClickBlock e){
        if(e.getUseBlock()==Event.Result.DENY||e.getUseItem()==Event.Result.DENY)return;
        if(!(e.getEntity() instanceof ServerPlayer p)||e.getHand()!=InteractionHand.MAIN_HAND||!p.isShiftKeyDown()
                ||!p.getItemInHand(e.getHand()).is(registered("terminal_spatial_matter"))
                ||!p.serverLevel().getBlockState(e.getPos()).is(Blocks.CRAFTING_TABLE))return;
        e.setCanceled(true); e.setCancellationResult(InteractionResult.SUCCESS);
        var level=p.serverLevel();var book=Ledger.get(level);var hand=p.getMainHandItem();
        Item component=registered("assimilation_component"), base=registered("basic_projector");
        if(book.frozen||!eligible(p,e.getPos())||!MachineBoundary.permits(level,e.getPos())||component==null||component==Items.AIR||base==null||base==Items.AIR){note(p,"precursor");return;}
        var remaining=copy(p.getInventory());
        var costs=dev.voidaperture.FoldWorldProfile.industry(level)?
                Map.of(base,1,component,2,Items.ENDER_EYE,4,registered("refraction_wafer"),4,registered("spatial_board"),2):
                Map.of(base,1,component,2,Items.ENDER_EYE,4);
        if(!take(remaining,costs)||!HollowGate.isAuthentic(level,hand)){note(p,"precursor");return;}
        UUID o=UUID.randomUUID();
        // Authenticity check enforces count == 1. Max stack one, so the source slot is the output slot.
        if(!HollowGate.consume(level,hand,o,HollowGate.Use.TERMINAL_PROJECTOR)){note(p,"precursor");return;}
        remaining.set(p.getInventory().selected,packed(o));
        book.issued.add(o);book.setDirty();
        replace(p.getInventory(),remaining);note(p,"assembled");
    }

    /** Creative mining also cannot overwrite the invoice or remove the only way to recover it. */
    @SubscribeEvent public static void protect(BlockEvent.BreakEvent e){
        if(e.getState().is(MACHINE.get())||e.getState().is(MARKER.get()))e.setCanceled(true);
    }

    private static void useMachine(ServerPlayer p,BlockPos pos){
        var level=p.serverLevel();var book=Ledger.get(level);var machine=book.at(level,pos);
        if(book.frozen||machine==null||!machine.owner.equals(p.getUUID())||!eligible(p,pos)||!MachineBoundary.permits(level,pos)){
            note(p,"permission");return;
        }
        ItemStack hand=p.getMainHandItem();
        if(hand.is(Items.WRITABLE_BOOK)&&!machine.running()){
            var t=hand.getTag();
            try{
                if(t==null||!t.contains("pages",Tag.TAG_LIST))throw new IllegalArgumentException();
                var pages=t.getList("pages",Tag.TAG_STRING);
                if(pages.size()>8)throw new IllegalArgumentException();
                var raw=new ArrayList<String>();for(int i=0;i<pages.size();i++)raw.add(pages.getString(i));
                machine.blueprint=parse(raw);book.setDirty();note(p,"edited",machine.blueprint.size());
            }catch(IllegalArgumentException ex){note(p,"bad_blueprint");}
        }else if(hand.is(Items.COMPASS)&&!machine.running()){
            if(p.isShiftKeyDown()){machine.route=null;book.setDirty();note(p,"local");return;}
            var target=TerminalRoutes.authorized(p,pos,null);
            if(target==null){note(p,"no_route");return;}
            machine.route=target.route();book.setDirty();note(p,"remote",target.level().location().toString());
        }else if(hand.is(Items.SHEARS)&&!machine.running()&&p.isShiftKeyDown()){
            var next=copy(p.getInventory());
            if(!give(next,packed(machine.order))){note(p,"full");return;}
            if(!level.setBlock(pos,Blocks.AIR.defaultBlockState(),SAFE_FLAGS)){note(p,"blocked",pos);return;}
            book.machines.remove(new Place(level.dimension(),pos));book.setDirty();replace(p.getInventory(),next);note(p,"packed");
        }else if(hand.isEmpty()&&p.isShiftKeyDown()){
            if(machine.running())recall(p,book,machine);else deploy(p,pos,book,machine);
        }else if(hand.isEmpty()){
            p.openMenu(new SimpleMenuProvider((i,inv,ignored)->new TerminalMenu(i,inv,pos),Component.translatable("block.void_aperture.terminal_projector")));
        } else note(p,machine.running()?"active":"ready",machine.blueprint.size());
    }

    private static Unit owned(ServerPlayer p,BlockPos at){
        if(!eligible(p,at)||!MachineBoundary.permits(p.serverLevel(),at)||!p.serverLevel().getBlockState(at).is(MACHINE.get()))return null;
        var l=Ledger.get(p.serverLevel());var unit=l.at(p.serverLevel(),at);
        return !l.frozen&&unit!=null&&unit.owner.equals(p.getUUID())?unit:null;
    }
    record Session(boolean active,boolean cross,boolean routeReady,int count,Cell cursor,int supplies){}
    static Session view(ServerPlayer p,BlockPos at,int x,int y,int z,Material current){
        var u=owned(p,at);if(u==null)return null;
        var slot=u.blueprint.stream().filter(c->c.x()==x&&c.y()==y&&c.z()==z).findFirst().orElse(null);
        int supply=p.getInventory().items.stream().filter(s->s.is(material(current))&&!s.hasTag()).mapToInt(ItemStack::getCount).sum();
        return new Session(u.running(),u.route!=null,u.route==null||TerminalRoutes.authorized(p,at,u.route)!=null,u.blueprint.size(),slot,supply);
    }
    static boolean valid(ServerPlayer p,BlockPos at){return owned(p,at)!=null;}
    static boolean edit(ServerPlayer p,BlockPos at,int x,int y,int z,Material m){
        var u=owned(p,at);
        if(u==null||u.running()||!inPlane(x,y,z))return false;
        var plan=new ArrayList<Cell>(u.blueprint);
        boolean changed=plan.removeIf(c->c.x()==x&&c.y()==y&&c.z()==z);
        if(m!=null){
            if(plan.size()>=32){note(p,"limit");return false;}
            changed=plan.add(new Cell(x,y,z,m));
        }
        if(changed){u.blueprint=List.copyOf(plan);Ledger.get(p.serverLevel()).setDirty();}
        return changed;
    }
    static boolean transmission(ServerPlayer p,BlockPos at,boolean remote){
        var u=owned(p,at);if(u==null||u.running())return false;
        var target=remote?TerminalRoutes.authorized(p,at,null):null;
        if(remote&&target==null){note(p,"no_route");return false;}
        u.route=target==null?null:target.route();Ledger.get(p.serverLevel()).setDirty();return true;
    }
    static boolean run(ServerPlayer p,BlockPos at,boolean recover){
        var u=owned(p,at);if(u==null||u.running()!=recover)return false;
        var l=Ledger.get(p.serverLevel());
        if(recover)recall(p,l,u);else deploy(p,at,l,u);
        return u.running()!=recover;
    }

    private static void deploy(ServerPlayer p,BlockPos pos,Ledger book,Unit m){
        if(m.blueprint.isEmpty()){note(p,"bad_blueprint");return;}
        var level=p.serverLevel(); var dest=level; var host=pos;
        if(m.route!=null){
            var target=TerminalRoutes.authorized(p,pos,m.route);
            if(target==null){note(p,"no_route");return;}
            dest=p.getServer().getLevel(target.level());host=target.host();
            if(dest==null){note(p,"no_route");return;}
        }
        var targetCells=new LinkedHashMap<BlockPos,Material>();
        for(var c:m.blueprint){
            var to=new BlockPos(coordinate(host.getX(),c.x()),c.y(),coordinate(host.getZ(),c.z()));
            if(!accessible(p,dest,to)||!dest.getBlockState(to).is(Blocks.AIR)||ProjectionClaims.blocked(dest,to)
                    ||!dest.getEntitiesOfClass(LivingEntity.class,new AABB(to),e->!e.isSpectator()).isEmpty()
                    ||book.claimed(dest,to)){note(p,"blocked",to);return;}
            targetCells.put(to,c.material());
        }
        var expected=copy(p.getInventory());
        if(!take(expected,demand(targetCells.values()))){note(p,"supplies");return;}
        if(!apply(dest,targetCells,false)){note(p,"transaction");return;}
        replace(p.getInventory(),expected);m.dimension=dest.dimension();m.deployed=targetCells;book.setDirty();note(p,"deployed",targetCells.size());
    }
    private static void recall(ServerPlayer p,Ledger book,Unit m){
        var dest=p.getServer().getLevel(m.dimension);
        if(dest==null){note(p,"no_route");return;}
        for(var en:m.deployed.entrySet()){
            var to=en.getKey();var own=en.getValue();
            if(!accessible(p,dest,to)||!matches(dest.getBlockState(to),own)){note(p,"blocked",to);return;}
        }
        var next=copy(p.getInventory());
        for(var entry:demand(m.deployed.values()).entrySet())if(!give(next,new ItemStack(entry.getKey(),entry.getValue()))){note(p,"full");return;}
        if(!apply(dest,m.deployed,true)){note(p,"transaction");return;}
        var total=m.deployed.size();m.dimension=null;m.deployed=Map.of();book.setDirty();replace(p.getInventory(),next);note(p,"recalled",total);
    }
    private static boolean accessible(ServerPlayer p,ServerLevel l,BlockPos pos){
        return !l.isOutsideBuildHeight(pos)&&l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null
            &&l.getWorldBorder().isWithinBounds(pos)&&l.mayInteract(p,pos)&&MachineBoundary.permits(l,pos);
    }
    private static boolean lamp(BlockState s){return s.getValue(STYLE)==Material.REDSTONE_LAMP.ordinal();}
    private static BlockState marker(Material m){return MARKER.get().defaultBlockState().setValue(STYLE,m.ordinal());}
    private static boolean matches(BlockState s,Material m){
        return s.is(MARKER.get())&&s.getValue(STYLE)==m.ordinal()&&(!s.getValue(LIT)||m==Material.REDSTONE_LAMP);
    }
    private static boolean apply(ServerLevel l,Map<BlockPos,Material> cells,boolean remove){
        var rollback=new ArrayList<Map.Entry<BlockPos,BlockState>>();
        for(var e:cells.entrySet()){
            var pos=e.getKey();var before=l.getBlockState(pos);
            var after=remove?Blocks.AIR.defaultBlockState():marker(e.getValue());
            if(!(remove?matches(before,e.getValue()):before.is(Blocks.AIR))||!l.setBlock(pos,after,SAFE_FLAGS)){
                for(int i=rollback.size()-1;i>=0;i--){var old=rollback.get(i);l.setBlock(old.getKey(),old.getValue(),SAFE_FLAGS);}
                return false;
            }
            rollback.add(Map.entry(pos,before));
        }
        return true;
    }
    private static List<ItemStack> copy(Inventory v){return v.items.stream().map(ItemStack::copy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));}
    private static void replace(Inventory v,List<ItemStack> next){for(int i=0;i<next.size();i++)v.setItem(i,next.get(i));v.setChanged();}
    private static boolean take(List<ItemStack> buffer,Map<Item,Integer> needs){
        for(var e:needs.entrySet()){
            int left=e.getValue();
            for(var s:buffer)if(left>0&&s.is(e.getKey())&&!s.hasTag()){int used=Math.min(s.getCount(),left);s.shrink(used);left-=used;}
            if(left!=0)return false;
        }
        return true;
    }
    private static boolean give(List<ItemStack> buffer,ItemStack copy){
        for(ItemStack there:buffer)if(!copy.isEmpty()&&!there.isEmpty()&&ItemStack.isSameItemSameTags(copy,there)){
            int transfer=Math.min(copy.getCount(),Math.max(0,there.getMaxStackSize()-there.getCount()));
            there.grow(transfer);copy.shrink(transfer);
        }
        for(int i=0;i<buffer.size()&&!copy.isEmpty();i++)if(buffer.get(i).isEmpty()){
            int transfer=Math.min(copy.getCount(),copy.getMaxStackSize());
            buffer.set(i,copy.copyWithCount(transfer));copy.shrink(transfer);
        }
        return copy.isEmpty();
    }

    private record Place(ResourceKey<Level> dimension,BlockPos pos){}
    private static final class Unit {
        final UUID order, owner;
        UUID route;
        List<Cell> blueprint=List.of();
        ResourceKey<Level> dimension;
        Map<BlockPos,Material> deployed=Map.of();
        Unit(UUID o,UUID p){order=o;owner=p;}
        boolean running(){return dimension!=null;}
    }
    private static final class Ledger extends SavedData {
        static final String FILE="void_aperture_terminal";
        final Set<UUID> issued=new HashSet<>();
        final Map<Place,Unit> machines=new LinkedHashMap<>();
        boolean frozen;
        static Ledger get(ServerLevel l){
            var s=l.getServer();
            return s.overworld().getDataStorage().computeIfAbsent(Ledger::load,()->{
                var book=new Ledger();
                if(!Files.notExists(s.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE+".dat")))book.frozen=true;
                return book;
            },FILE);
        }
        Unit at(ServerLevel l,BlockPos p){return machines.get(new Place(l.dimension(),p));}
        boolean installed(UUID order){return machines.values().stream().anyMatch(m->m.order.equals(order));}
        void install(ServerLevel l,BlockPos p,UUID owner,UUID order){
            if(frozen||!issued.contains(order)||installed(order)||at(l,p)!=null)throw new IllegalStateException("Terminal installation not authorized");
            machines.put(new Place(l.dimension(),p.immutable()),new Unit(order,owner));setDirty();
        }
        boolean lampOwner(ServerLevel l,BlockPos pos,UUID owner){
            return machines.values().stream().anyMatch(m->m.running()&&m.owner.equals(owner)
                    &&m.dimension.equals(l.dimension())&&m.deployed.get(pos)==Material.REDSTONE_LAMP);
        }
        boolean claimed(ServerLevel l,BlockPos pos){
            return machines.values().stream().anyMatch(m->m.running()&&m.dimension.equals(l.dimension())&&m.deployed.containsKey(pos));
        }
        @Override public CompoundTag save(CompoundTag root){
            if(frozen)throw new IllegalStateException("Terminal ledger frozen");
            root.putInt("Version",1);
            var i=new ListTag();issued.forEach(o->{var tag=new CompoundTag();tag.putUUID("Order",o);i.add(tag);}); root.put("Issued",i);
            var a=new ListTag();
            machines.forEach((place,u)->{
                var c=new CompoundTag();c.putUUID("Order",u.order);c.putUUID("Owner",u.owner);c.putString("Source",place.dimension.location().toString());c.putLong("Position",place.pos.asLong());
                if(u.route!=null)c.putUUID("Route",u.route);
                var blue=new ListTag();for(var cell:u.blueprint){
                    var t=new CompoundTag();t.putInt("X",cell.x());t.putInt("Y",cell.y());t.putInt("Z",cell.z());t.putString("Material",cell.material().name());blue.add(t);
                }c.put("Layout",blue);
                if(u.running()){
                    c.putString("Target",u.dimension.location().toString());
                    var active=new ListTag();u.deployed.forEach((pos,m)->{
                        var t=new CompoundTag();t.putLong("Position",pos.asLong());t.putString("Material",m.name());active.add(t);
                    });c.put("Active",active);
                }a.add(c);
            });root.put("Machines",a);return root;
        }
        static Ledger load(CompoundTag root){
            var book=new Ledger();
            var claims=new HashSet<Place>();
            try{
                if(root.getInt("Version")!=1||!root.contains("Issued",Tag.TAG_LIST)||!root.contains("Machines",Tag.TAG_LIST))throw new IllegalStateException();
                for(var tag:root.getList("Issued",Tag.TAG_COMPOUND))if(!book.issued.add(((CompoundTag)tag).getUUID("Order")))throw new IllegalStateException();
                for(var tag:root.getList("Machines",Tag.TAG_COMPOUND)){
                    var c=(CompoundTag)tag;var o=c.getUUID("Order");var m=new Unit(o,c.getUUID("Owner"));
                    if(!book.issued.contains(o)||book.installed(o))throw new IllegalStateException();
                    var place=new Place(key(c.getString("Source")),BlockPos.of(c.getLong("Position")));
                    if(c.hasUUID("Route"))m.route=c.getUUID("Route");
                    var rows=new ArrayList<String>();for(var bt:c.getList("Layout",Tag.TAG_COMPOUND)){
                        var b=(CompoundTag)bt;rows.add(b.getInt("X")+" "+b.getInt("Y")+" "+b.getInt("Z")+" "+b.getString("Material"));
                    }
                    if(!rows.isEmpty())m.blueprint=parse(List.of(String.join("\n",rows)));
                    if(c.contains("Target",Tag.TAG_STRING)){
                        m.dimension=key(c.getString("Target"));m.deployed=new LinkedHashMap<>();
                        for(var rt:c.getList("Active",Tag.TAG_COMPOUND)){
                            var r=(CompoundTag)rt;var p=BlockPos.of(r.getLong("Position"));
                            if(!claims.add(new Place(m.dimension,p)))throw new IllegalStateException();
                            m.deployed.put(p,Material.valueOf(r.getString("Material")));
                        }
                        if(m.deployed.isEmpty()||m.deployed.size()!=m.blueprint.size()
                            ||!demand(m.deployed.values()).equals(demand(m.blueprint.stream().map(Cell::material).toList())))throw new IllegalStateException();
                    }else if(c.contains("Active"))throw new IllegalStateException();
                    if(book.machines.putIfAbsent(place,m)!=null)throw new IllegalStateException();
                }
            }catch(RuntimeException e){book.frozen=true;}
            return book;
        }
        static ResourceKey<Level> key(String s){return ResourceKey.create(Registries.DIMENSION,Objects.requireNonNull(ResourceLocation.tryParse(s)));}
    }
}
