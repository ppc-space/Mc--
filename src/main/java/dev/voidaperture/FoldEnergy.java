package dev.voidaperture;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Server-owned balances. Remote delivery uses the same generator output budget as adjacent deposits. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class FoldEnergy {
    private FoldEnergy() {}
    private static final int CELL_CAP = FoldCellAccounts.CAP, CRANK = 100, CRANK_INTERVAL = 20;
    private static final String BANK_KEY = "FoldEnergyStored";
    private static final String CELL_HANDLE = "FoldRecoveryCell";
    private static final ThreadLocal<Boolean> COMMITTING = new ThreadLocal<>();
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, VoidAperture.ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, VoidAperture.ID);
    private static final RegistryObject<Block> PEDESTAL = BLOCKS.register("fold_energy_pedestal", () -> new Device(800, true));
    private static final RegistryObject<Block> BOX = BLOCKS.register("fold_energy_box", () -> new Device(6400, false));
    private static final RegistryObject<Block> TOWER = BLOCKS.register("fold_energy_tower", () -> new Device(51200, false));
    private static final RegistryObject<BlockEntityType<Bank>> PEDESTAL_TYPE = TYPES.register("fold_energy_pedestal",
            () -> BlockEntityType.Builder.of(Bank::new, PEDESTAL.get()).build(null));
    private static final RegistryObject<BlockEntityType<Bank>> BANK_TYPE = TYPES.register("fold_energy_network_node",
            () -> BlockEntityType.Builder.of(Bank::new, BOX.get(), TOWER.get()).build(null));
    private static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES=
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,VoidAperture.ID);
    static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZER=
            RECIPES.register("fold_shapeless",FoldCrafting.Serializer::new);
    static final RegistryObject<Item> CELL = VoidAperture.ITEMS.register("fold_energy_cell", CellItem::new);
    public static final RegistryObject<Item> SUBSTRATE = VoidAperture.ITEMS.register("conditioned_substrate",
            () -> new Item(new Item.Properties()));

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        for (var block : BLOCKS.getEntries())
            VoidAperture.ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
        RECIPES.register(bus);
        FoldProfileWire.register();
    }
    public static boolean enabled(ServerLevel level) { return FoldWorldProfile.active(level,FoldWorldProfile.ENERGY); }
    public static boolean processingEnabled(ServerLevel level) { return FoldWorldProfile.active(level,FoldWorldProfile.PROCESS); }
    static boolean hiddenInCreative(Item item) {
        return (!FoldProfileWire.client(FoldWorldProfile.ENERGY) && (item == CELL.get() || item == PEDESTAL.get().asItem())) ||
                (!FoldProfileWire.client(FoldWorldProfile.PROCESS) && (item == SUBSTRATE.get() || item == BOX.get().asItem() || item == TOWER.get().asItem()));
    }

    private static LevelChunk chunk(ServerLevel level, BlockPos p) {
        return level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
    }
    private static Bank bankAt(ServerLevel level, BlockPos pos) {
        var at = chunk(level, pos);
        if (at == null) return null;
        var entity = at.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        return entity instanceof Bank bank && !bank.isRemoved() && at.getBlockState(pos).is(bank.getBlockState().getBlock()) ? bank : null;
    }
    private static boolean validConsumer(ServerLevel level, BlockPos pos, UUID owner) {
        return enabled(level) && owner != null && level.getServer().isSameThread()
                && MachineBoundary.permits(level,pos) && level.getWorldBorder().isWithinBounds(pos) && chunk(level,pos) != null;
    }
    private static boolean validSupply(ServerLevel level, BlockPos pos, Bank bank, UUID owner) {
        return bank != null && !bank.frozen && bank.owner!=null && MachineBoundary.permits(level,pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && (bank.getBlockState().is(PEDESTAL.get()) || processingEnabled(level));
    }
    private static Bank source(ServerLevel level, BlockPos target, UUID owner, int cost) {
        if (!validConsumer(level,target,owner)) return null;
        Bank best = null;
        for (var side : Direction.values()) {
            var p = target.relative(side);
            var bank = bankAt(level,p);
            if (validSupply(level,p,bank,owner) && bank.balance.amount() >= cost
                    && (best == null || bank.balance.amount() > best.balance.amount())) best = bank;
        }
        return best;
    }
    static Bank linkBank(ServerLevel level,Anchor anchor){
        BlockPos p=anchor.wall.pos();
        if(!validConsumer(level,p,anchor.owner))return null;
        var bank=bankAt(level,p);
        return validSupply(level,p,bank,anchor.owner)?bank:null;
    }
    // Opt-in portable routes may also use the bank immediately behind the mounting block.
    static Bank routeBank(ServerLevel level,Anchor anchor){
        var direct=linkBank(level,anchor);
        if(direct!=null)return direct;
        var pos=anchor.wall.pos().relative(anchor.wall.face().getOpposite());
        if(!validConsumer(level,pos,anchor.owner))return null;
        var bank=bankAt(level,pos);
        return validSupply(level,pos,bank,anchor.owner)?bank:null;
    }
    public static int availableAt(ServerLevel level, BlockPos target, UUID owner) {
        var bank = source(level,target,owner,1);
        return bank == null ? 0 : bank.balance.amount();
    }

    /** Station-local fold units. A deployment may draw its shortfall from one adjacent bank. */
    public static final class StationBuffer {
        public static final int CAPACITY=4800;
        private final FoldEnergyBalance balance=new FoldEnergyBalance(CAPACITY);
        private final BlockEntity station;
        public StationBuffer(BlockEntity station){this.station=station;}
        public int amount(){return balance.amount();}
        public void load(CompoundTag tag){
            int stored=tag.getInt("StationFold");
            balance.restore(stored>=0&&stored<=CAPACITY?stored:0);
        }
        public void save(CompoundTag tag){tag.putInt("StationFold",amount());}
        int accept(int offered){
            if(station.isRemoved())return 0;
            int accepted=balance.accept(offered);
            if(accepted>0)station.setChanged();
            return accepted;
        }
        public boolean pay(ServerLevel w,UUID actor,int cost,BooleanSupplier build){
            if(station.isRemoved()||station.getLevel()!=w||cost<=0||!w.getServer().isSameThread())return false;
            boolean paid=commit(()->balance.payWithBackup(cost,(rest,work)->payBank(w,station.getBlockPos(),actor,rest,work),build));
            if(paid)station.setChanged();
            return paid;
        }
    }
    static int deposit(ServerLevel world,BlockPos generator,UUID owner,int offered,int faces){
        if(faces==0||offered<=0||!FoldWorldProfile.industry(world)||!validConsumer(world,generator,owner))return 0;
        int sent=0;
        var data=ApertureManager.get(world);
        // Rotate the first remote face so a persistently empty bank cannot starve another machine.
        var sides=Direction.values();
        if(!data.locked())for(int i=0;i<sides.length;i++){
            Direction side=sides[Math.floorMod(world.getGameTime()+i,sides.length)];
            if((faces&(1<<side.get3DDataValue()))==0)continue;
            sent+=MachineLink.emit(world,data,generator,side,owner,offered-sent);
            if(sent==offered)return sent;
        }
        for(Direction side:Direction.values()){
            if((faces&(1<<side.get3DDataValue()))==0)continue;
            BlockPos at=generator.relative(side);
            Bank bank=bankAt(world,at);
            if(!validSupply(world,at,bank,owner))continue;
            int n=bank.balance.accept(offered-sent);
            if(n>0){bank.setChanged();sent+=n;}
            if(sent==offered)break;
        }
        return sent;
    }
    /** Automatic long-distance service may draw only from the station owner's own bank. */
    static boolean tryRelay(ServerLevel level,BlockPos target,UUID owner,int cost){
        if(cost<=0||!validConsumer(level,target,owner))return false;
        return commit(()->{
            for(var side:Direction.values()){
                var at=target.relative(side);
                var bank=bankAt(level,at);
                if(!validSupply(level,at,bank,owner)||!owner.equals(bank.owner))continue;
                if(bank.balance.payFor(cost,()->true)){
                    bank.setChanged();
                    return true;
                }
            }
            return false;
        });
    }
    public static boolean tryWork(ServerLevel level, BlockPos target, UUID owner, int cost, BooleanSupplier work) {
        return cost>0&&commit(()->payBank(level,target,owner,cost,work));
    }
    private static boolean payBank(ServerLevel level,BlockPos target,UUID owner,int cost,BooleanSupplier work){
        var bank = source(level,target,owner,cost);
        if(bank==null||!bank.balance.payFor(cost,work))return false;
        bank.setChanged();
        return true;
    }
    private static boolean commit(BooleanSupplier payment){
        if(COMMITTING.get()!=null)return false;
        COMMITTING.set(true);
        try {
            return payment.getAsBoolean();
        } finally {
            COMMITTING.remove();
        }
    }
    private static boolean permitted(ServerLevel level, BlockPos pos, ServerPlayer p) {
        return p.serverLevel() == level && !(p instanceof FakePlayer) && p.isAlive() && !p.isSpectator()
                && p.mayBuild() && level.getServer().isSameThread() && MachineBoundary.permits(level,pos)
                && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(p,pos)
                && p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5) <= 36 && chunk(level,pos) != null;
    }
    private static void note(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.void_aperture.fold." + key, args), true);
    }

    private static boolean validCell(ItemStack stack) {
        var tag=stack.getTag();
        return stack.getCount()==1 && (tag==null || (!tag.contains("FoldCell") && !tag.contains(BANK_KEY)
                && (!tag.contains(CELL_HANDLE) || tag.hasUUID(CELL_HANDLE))));
    }
    private static UUID cellID(ItemStack stack) {
        var tag=stack.getTag();
        return tag!=null && tag.hasUUID(CELL_HANDLE)?tag.getUUID(CELL_HANDLE):null;
    }
    private static void setCellID(ItemStack stack, UUID handle) {
        if(handle!=null)stack.getOrCreateTag().putUUID(CELL_HANDLE,handle);
        else if(stack.hasTag()){
            stack.removeTagKey(CELL_HANDLE);
            if(stack.getTag()!=null&&stack.getTag().isEmpty())stack.setTag(null);
        }
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent e) {
        if(e.getItemStack().is(CELL.get()))e.getToolTip().add(Component.translatable(
                "message.void_aperture.fold."+(validCell(e.getItemStack())?"cell_private":"invalid")));
    }
    @SubscribeEvent public static void preventNonemptyBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        if(e.getState().getBlock() instanceof Workshop.Device&&level.getBlockEntity(e.getPos()) instanceof Workshop machine
                &&machine.received.amount()>0&&!e.getPlayer().isShiftKeyDown()){
            e.setCanceled(true);
            e.getPlayer().displayClientMessage(Component.literal("机器还有 "+machine.received.amount()
                +" 点折能 · 暂停后用能匣取回，或潜行拆除并放弃余量"),true);
            return;
        }
        if (!(e.getState().getBlock() instanceof Device)) return;
        var node = bankAt(level,e.getPos());
        if (node != null && (node.frozen || node.owner == null ||
                node.balance.amount() != 0)) {
            e.setCanceled(true);
            if (e.getPlayer() instanceof ServerPlayer p) note(p,"break_lock");
        }
    }
    static boolean drainMachine(ServerLevel level,ServerPlayer p,Workshop machine,ItemStack stack){
        if(!stack.is(CELL.get())||machine.generator())return false;
        if(!permitted(level,machine.getBlockPos(),p)||!machine.canUse(p)||!validCell(stack)){
            note(p,"denied");return true;
        }
        var result=FoldCellLedger.get(level).move(p.getUUID(),cellID(stack),machine.received,false);
        if(result.denied()){note(p,"denied");return true;}
        if(result.moved()>0){setCellID(stack,result.handle());machine.setChanged();}
        note(p,"cell_and_bank",result.units(),CELL_CAP,machine.received.amount(),SupplyMode.CAPACITY);
        return true;
    }
    private static final class CellItem extends Item {
        CellItem(){super(new Item.Properties().stacksTo(1));}
        /** Vanilla may route crouch-use with a held item past Block.use. Both routes share the same owner check. */
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            var at=ctx.getClickedPos();
            var level=ctx.getLevel();
            if(p==null || !p.isShiftKeyDown() || ctx.getHand()!=InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if(level instanceof ServerLevel server && chunk(server,at)==null) return InteractionResult.FAIL;
            var state=level.getBlockState(at);
            if(!(state.getBlock() instanceof Device bank))return InteractionResult.PASS;
            return bank.use(state,level,at,p,ctx.getHand(),new BlockHitResult(ctx.getClickLocation(),
                    ctx.getClickedFace(),at,ctx.isInside()));
        }
    }

    private static final class Device extends BaseEntityBlock {
        private final int cap;
        private final boolean manual;
        Device(int cap, boolean manual) {
            super(Properties.of().strength(3.5F, 3600000F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
            this.cap=cap; this.manual=manual;
        }
        @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Bank(p,s); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            var level=ctx.getLevel();
            boolean allowed=level instanceof ServerLevel server?(manual?enabled(server):processingEnabled(server))
                    : FoldProfileWire.client(manual?FoldWorldProfile.ENERGY:FoldWorldProfile.PROCESS);
            return allowed &&
                    ctx.getItemInHand().getTagElement("BlockEntityTag") == null &&
                    MachineBoundary.permits(ctx.getLevel(),ctx.getClickedPos()) ? defaultBlockState() : null;
        }
        @Override public void setPlacedBy(Level level, BlockPos p, BlockState s, LivingEntity e, ItemStack stack) {
            if (!(level instanceof ServerLevel l) || !(e instanceof ServerPlayer player) || !permitted(l,p,player)) return;
            var bank = bankAt(l,p);
            if (bank == null || bank.owner != null || bank.frozen) return;
            bank.owner = player.getUUID();
            bank.setChanged();
        }
        @Override public InteractionResult use(BlockState s, Level level, BlockPos p, Player actor, InteractionHand hand, BlockHitResult hit) {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            var stack = actor.getMainHandItem();
            if (!stack.isEmpty() && !stack.is(CELL.get())) return InteractionResult.PASS;
            if (level instanceof ServerLevel l && actor instanceof ServerPlayer player) {
                if (!permitted(l,p,player)) return InteractionResult.FAIL;
                var bank = bankAt(l,p);
                if (bank == null || bank.frozen ) note(player,"denied");
                else if (!(manual ? enabled(l) : processingEnabled(l))) note(player,"disabled");
                else {
                    boolean cell=stack.is(CELL.get());
                    String[] labels=cell?new String[]{"给折能电池充能","向设备放能"}:
                        manual?new String[]{"手动供能","查看储量"}:new String[]{"查看储量"};
                    DeviceOptions.open(player,p,manual?"折向导能座":cap==6400?"折向蓄能箱":"高密折向蓄能塔",
                        Component.literal("储量  "+bank.balance.amount()+" / "+cap+" 折能\n"+
                            (cell?"选择折能传输方向":"手持折能电池可选择充能或放能。")),id->{
                        if(!permitted(l,p,player)||bankAt(l,p)!=bank||bank.frozen
                            ||!(manual?enabled(l):processingEnabled(l)))return;
                        var held=player.getMainHandItem();
                        if(cell){
                            if(!held.is(CELL.get())||!validCell(held)){note(player,"invalid");return;}
                            var transfer=FoldCellLedger.get(l).move(player.getUUID(),cellID(held),bank.balance,id==1);
                            if(transfer.denied()){note(player,"denied");return;}
                            if(transfer.moved()>0){
                                setCellID(held,transfer.handle());player.getInventory().setChanged();bank.setChanged();
                            }
                            note(player,"cell_and_bank",transfer.units(),CELL_CAP,bank.balance.amount(),cap);
                        }else{
                            long now=l.getGameTime();
                            if(manual&&id==0&&held.isEmpty()&&now>=bank.lastCrank&&now-bank.lastCrank>=CRANK_INTERVAL
                                &&bank.balance.accept(CRANK)!=0){
                                bank.lastCrank=now;bank.setChanged();
                            }
                            note(player,"bank",bank.balance.amount(),cap);
                        }
                    },labels);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Bank extends BlockEntity {
        final FoldEnergyBalance balance;
        UUID owner;
        long lastCrank = -CRANK_INTERVAL;
        boolean frozen;
        private CompoundTag raw;
        Bank(BlockPos p, BlockState s) {
            super(((Device)s.getBlock()).manual ? PEDESTAL_TYPE.get() : BANK_TYPE.get(),p,s);
            balance = new FoldEnergyBalance(((Device)s.getBlock()).cap);
        }
        @Override protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
            if (frozen) { if (raw != null) tag.merge(raw); return; }
            tag.putInt("RecoveryFoldVersion",1);
            if (owner != null) tag.putUUID("Owner",owner);
            tag.putInt(BANK_KEY,balance.amount());
            tag.putLong("FoldEnergyLastCrank",lastCrank);
        }
        @Override public void load(CompoundTag tag) {
            super.load(tag);
            frozen = false;
            owner = null;
            balance.restore(0);
            lastCrank = -CRANK_INTERVAL;
            raw = null;
            // Unsafe legacy experimental and invalid balances stay inert. Never silently refund or convert them here.
            if (tag.getInt("RecoveryFoldVersion") != 1 || !tag.contains(BANK_KEY,Tag.TAG_INT) ||
                    !tag.contains("FoldEnergyLastCrank",Tag.TAG_LONG) || !balance.restore(tag.getInt(BANK_KEY)) ||
                    (tag.contains("Owner") && !tag.hasUUID("Owner")) ||
                    (!tag.hasUUID("Owner") && balance.amount() != 0) ||
                    tag.getLong("FoldEnergyLastCrank") < -CRANK_INTERVAL) {
                frozen = true;
                raw = tag.copy();
                return;
            }
            if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
            lastCrank = tag.getLong("FoldEnergyLastCrank");
        }
    }
}
