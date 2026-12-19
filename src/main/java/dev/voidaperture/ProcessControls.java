package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Experimental observer and explicit one-way stop. No tickers, duplicate stores or remote scans. */
final class ProcessControls {
    private static final boolean ENABLED = Boolean.getBoolean("va.experimentalProcess");
    private static final String TEXT = "message.void_aperture.process.";
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, VoidAperture.ID);
    static final RegistryObject<Block> OBSERVER = BLOCKS.register("route_observation_port", () -> new Device(false));
    static final RegistryObject<Block> STOP = BLOCKS.register("route_stop_interlock", () -> new Device(true));

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        for (var block : BLOCKS.getEntries())
            VoidAperture.ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    static boolean hiddenInCreative(Item item) {
        return !ENABLED && !FoldProfileWire.client(FoldProfileWire.INDUSTRIAL) && (item == OBSERVER.get().asItem() || item == STOP.get().asItem());
    }

    enum State { NO_ENDPOINT, UNPAIRED, PENDING, PAUSED, UNLOADED, UNAVAILABLE, NO_STOCK, INELIGIBLE,
        RELAY_BLOCKED, BUFFER_BLOCKED, READY }

    record Link(Wormholes net, Anchor local, WormRoute route) {}
    private static boolean nearby(ServerLevel level, BlockPos pos, ServerPlayer player) {
        return player.serverLevel() == level && level.getServer().isSameThread() && player.isAlive()
                && !player.isSpectator() && player.mayBuild() && player.distanceToSqr(
                pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 25
                && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos);
    }
    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }
    static Link resolve(ServerLevel level, BlockPos button, Direction facing, ServerPlayer player) {
        BlockPos wall = button.relative(facing.getOpposite());
        if (!nearby(level,button,player) || !loaded(level,wall) || !nearby(level,wall,player)) return null;
        var manager = ApertureManager.get(level);
        if (manager.locked()) return null;
        Anchor target = null;
        for (Direction direction : Direction.values()) {
            if (direction == facing) continue;
            Anchor possible = manager.at(new Surface(wall,direction));
            if (possible == null || !possible.worm() || !manager.live(possible) || !possible.valid(level)) continue;
            // An observer never reveals whether a different owner has a private endpoint here.
            if (!player.getUUID().equals(possible.owner)) continue;
            if (target != null) return null;
            target = possible;
        }
        if (target == null) return null;
        var net = Wormholes.get(level.getServer());
        return net.frozen() || net.level(level.getServer(),target) != level ? null : new Link(net,target,net.route(target));
    }

    static State state(ServerLevel level, Link link, ServerPlayer player) {
        if (link == null) return State.NO_ENDPOINT;
        WormRoute r = link.route();
        if (r == null) return State.UNPAIRED;
        if (r.pending) return State.PENDING;
        if (r.items.paused) return State.PAUSED;
        var server = level.getServer();
        Anchor src = r.items.forward ? r.first : r.second;
        Anchor dst = r.items.forward ? r.second : r.first;
        ServerLevel from = link.net().level(server,src), to = link.net().level(server,dst);
        if (from == null || to == null || !src.wall.loaded(from) || !dst.wall.loaded(to)) return State.UNLOADED;
        if (!from.mayInteract(player,src.wall.pos()) || !to.mayInteract(player,dst.wall.pos())
                || !src.valid(from) || !dst.valid(to)
                || !from.shouldTickBlocksAt(src.wall.chunk()) || !to.shouldTickBlocksAt(dst.wall.chunk()))
            return State.UNAVAILABLE;
        if (src.buffer.isEmpty()) return State.NO_STOCK;
        Relay.Flow flow = Relay.observeFlow(server,link.net(),r,player);
        if (flow != null && !flow.permits(false)) return State.RELAY_BLOCKED;
        boolean eligible = false, accepted = false;
        for (int i=0; i<src.buffer.getContainerSize(); i++) {
            var stack = src.buffer.getItem(i);
            if (!MachineBoundary.mayHaul(stack)) continue;
            eligible = true;
            if (flow != null && !flow.accept(stack)) continue;
            accepted = true;
            if (room(dst.buffer,stack)) return State.READY;
        }
        return !eligible ? State.INELIGIBLE : !accepted ? State.RELAY_BLOCKED : State.BUFFER_BLOCKED;
    }
    private static boolean room(SimpleContainer inventory, ItemStack incoming) {
        for (int i=0; i<inventory.getContainerSize(); i++) {
            var slot = inventory.getItem(i);
            if (slot.isEmpty() || ItemStack.isSameItemSameTags(incoming,slot)
                    && slot.getCount() < Math.min(incoming.getMaxStackSize(),inventory.getMaxStackSize()))
                return true;
        }
        return false;
    }

    /** Reuses the authoritative route pause; existing wormhole UI is the only resume path. */
    static String stop(ServerLevel level, Link link, ServerPlayer player) {
        if (link == null) return "no_endpoint";
        var r = link.route();
        if (r == null) return "unpaired";
        if (r.pending || !Wormholes.valid(player,level,link.local(),link.local().revision)
                || link.net().route(link.local()) != r || !player.getUUID().equals(r.first.owner)
                || !player.getUUID().equals(r.second.owner)) return "unavailable";
        if (r.items.paused) return "already";
        r.items.paused = true;
        r.changed();
        link.net().setDirty();
        return "stopped";
    }
    private static void note(ServerPlayer player, String message, Object... values) {
        player.sendSystemMessage(Component.translatable(TEXT + message,values));
    }

    private static final class Device extends Block {
        private final boolean stop;
        Device(boolean stop) {
            super(Properties.of().strength(2.5F,5).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
            this.stop = stop;
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.FACING,Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            b.add(BlockStateProperties.FACING);
        }
        @Override public BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(BlockStateProperties.FACING,rotation.rotate(state.getValue(BlockStateProperties.FACING)));
        }
        @Override public BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state,mirror.getRotation(state.getValue(BlockStateProperties.FACING)));
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            if ((!ENABLED && !Industry.active(c.getLevel())) || c.getLevel() instanceof ServerLevel level && ProjectionClaims.blocked(level,c.getClickedPos()))
                return null;
            return defaultBlockState().setValue(BlockStateProperties.FACING,c.getClickedFace());
        }
        @Override public InteractionResult use(BlockState s, Level level, BlockPos pos, Player who,
                                               InteractionHand hand, BlockHitResult hit) {
            if (hand != InteractionHand.MAIN_HAND || !who.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
            if (who instanceof ServerPlayer player && level instanceof ServerLevel server && nearby(server,pos,player)) {
                if (!ENABLED && !Industry.active(server)) note(player,"disabled");
                else {
                    Link link = resolve(server,pos,s.getValue(BlockStateProperties.FACING),player);
                    var direction=s.getValue(BlockStateProperties.FACING);
                    var info=Component.translatable(TEXT+state(server,link,player).name().toLowerCase(java.util.Locale.ROOT));
                    if(link!=null&&link.route()!=null&&!link.route().pending){
                        var r=link.route();
                        info.append("\n").append(Component.translatable(TEXT+"direction",
                            Component.translatable(TEXT+((r.first==link.local())==r.items.forward?"out":"in")),r.items.last,r.items.job));
                    }
                    String[] buttons=stop?new String[]{"刷新线路状态","暂停物品线路"}:new String[]{"刷新线路状态"};
                    DeviceOptions.open(player,pos,stop?"停机联锁器":"线路观察端",info,action->{
                        if((!ENABLED&&!Industry.active(server))||server.getBlockState(pos)!=s)return;
                        var current=resolve(server,pos,direction,player);
                        if(action==1&&stop){
                            if(link==null||current==null||current.local()!=link.local()||current.route()!=link.route()){
                                note(player,"unavailable");return;
                            }
                            note(player,stop(server,current,player));
                        }else note(player,state(server,current,player).name().toLowerCase(java.util.Locale.ROOT));
                    },buttons);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
