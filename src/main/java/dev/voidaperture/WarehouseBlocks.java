package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

final class WarehouseBlocks {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty FORMED = BooleanProperty.create("formed");
    enum Role implements StringRepresentable {
        UNBOUND, INPUT, OUTPUT, RELAY_INPUT, RELAY_OUTPUT, FLUID_INPUT, FLUID_OUTPUT;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    static final EnumProperty<Role> ROLE = EnumProperty.create("role", Role.class);
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, VoidAperture.ID);
    static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, VoidAperture.ID);
    static final RegistryObject<Block> FRAME = BLOCKS.register("reality_frame", Part::new);
    static final RegistryObject<Block> PORT = BLOCKS.register("reality_port", Port::new);
    static final RegistryObject<Block> CONTROL = BLOCKS.register("warehouse_controller", Controller::new);
    static final RegistryObject<Block> RELAY = BLOCKS.register("relay_controller", () -> new Controller(true));
    static final RegistryObject<BlockEntityType<WarehousePort>> PORT_TYPE = TYPES.register("reality_port",
            () -> BlockEntityType.Builder.of(WarehousePort::new, PORT.get()).build(null));

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        for (var block : BLOCKS.getEntries())
            VoidAperture.ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    /** All three are rigid; a frame is a normal full-block host, not an anchor entity. */
    private static class Part extends Block {
        Part() {
            super(Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6F)
                    .requiresCorrectToolForDrops().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return MachineBoundary.permits(c.getLevel(),c.getClickedPos()) ? defaultBlockState() : null;
        }
        @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!state.is(next.getBlock()) && level instanceof ServerLevel server) {
                if(state.is(CONTROL.get()))BuildPrinter.coreRemoved(server,pos,BuildPrinter.Kind.WAREHOUSE);
                if(state.is(RELAY.get()))BuildPrinter.coreRemoved(server,pos,BuildPrinter.Kind.RELAY);
                var data = ApertureManager.get(server);
                Singularity.removed(server,pos);
                data.warehouse.removed(server, pos);
                data.relay.removed(server, pos);
                data.checkAt(server, pos);
            }
            super.onRemove(state, level, pos, next, moving);
        }
    }

    private static final class Port extends Part implements EntityBlock {
        Port() {
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ROLE, Role.UNBOUND));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING, ROLE);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return MachineBoundary.permits(c.getLevel(),c.getClickedPos()) ? defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()) : null;
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new WarehousePort(pos, state);
        }
        @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
                Level l,BlockState s,BlockEntityType<T> type){
            return l.isClientSide||type!=PORT_TYPE.get()?null:(world,pos,state,be)->((WarehousePort)be).pump((ServerLevel)world);
        }
    }

    private static final class Controller extends Part {
        private final boolean relay;
        @Override public void animateTick(BlockState state,net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos,net.minecraft.util.RandomSource random){
            if(state.getValue(FORMED))FormationFx.face(level,pos,state.getValue(FACING),relay?0xffb14e:0x3efed6);
        }
        Controller() { this(false); }
        Controller(boolean relay) {
            this.relay = relay;
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(FORMED, false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING, FORMED);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return MachineBoundary.permits(c.getLevel(),c.getClickedPos()) ? defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()) : null;
        }
        @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity who, ItemStack item) {
            super.setPlacedBy(level, pos, state, who, item);
            if (level instanceof ServerLevel server && who instanceof ServerPlayer player && !player.isSpectator()) {
                var data = ApertureManager.get(server);
                if (relay) data.relay.placed(server, pos, state.getValue(FACING), player.getUUID());
                else data.warehouse.placed(server, pos, state.getValue(FACING), player.getUUID());
            }
        }
        @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
            if (!p.getItemInHand(hand).isEmpty() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (p instanceof ServerPlayer player) {
                if(dev.voidaperture.orbitprint.WarpConstruction.interact(player,pos))return InteractionResult.CONSUME;
                if (relay) {
                    if (Relay.open(player,pos) == null) Gate.note(player,"请在控制器 5 格内操作");
                    else player.openMenu(new SimpleMenuProvider((id,inv,ignored) ->
                            new RelayMenu(id,inv,player.serverLevel(),pos.immutable()),Component.literal("界流中继阵")));
                } else if (Warehouse.open(player, pos) == null)
                    Gate.note(player, "请确认距离、建造权限和存档状态");
                else player.openMenu(new SimpleMenuProvider((id, inv, ignored) ->
                        new WarehouseMenu(id, inv, player.serverLevel(), pos.immutable()), Component.literal("折距货栈")));
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
