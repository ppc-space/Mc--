package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.*;
import org.joml.Vector3f;

/** Server-owned guidance, not a locator API. No target coordinates leave the server. */
final class BlackHoleCompass {
    private BlackHoleCompass(){}
    static final String NAME="black_hole_compass";
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,VoidAperture.ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,VoidAperture.ID);
    static final RegistryObject<Block> BLOCK=BLOCKS.register(NAME,Dial::new);
    static final RegistryObject<Item> ITEM=VoidAperture.ITEMS.register(NAME,()->new BlockItem(BLOCK.get(),new Item.Properties()){
        @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack,Level level,
                java.util.List<Component> lines,net.minecraft.world.item.TooltipFlag flag){
            super.appendHoverText(stack,level,lines,flag);
            for(int i=1;i<=3;i++)lines.add(Component.translatable("black_hole_compass.void_aperture.help"+i)
                .withStyle(i==1?net.minecraft.ChatFormatting.AQUA:net.minecraft.ChatFormatting.GRAY));
        }
        @Override public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(
                Level level,Player p,InteractionHand hand){
            if(p instanceof ServerPlayer sp)report(sp,p.position());
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),level.isClientSide);
        }
    });
    static final RegistryObject<BlockEntityType<Marker>> MARKER=TYPES.register(NAME,
            ()->BlockEntityType.Builder.of(Marker::new,BLOCK.get()).build(null));
    private static final String PROTOCOL="1";
    private static final SimpleChannel NET=NetworkRegistry.ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"compass"))
            .networkProtocolVersion(()->PROTOCOL).clientAcceptedVersions(PROTOCOL::equals)
            .serverAcceptedVersions(PROTOCOL::equals).simpleChannel();

    record Bearing(ResourceLocation dimension,int angle){
        void write(FriendlyByteBuf b){b.writeResourceLocation(dimension);b.writeByte(angle);}
        static Bearing read(FriendlyByteBuf b){
            var dimension=b.readResourceLocation();int angle=b.readByte();
            if(angle<CompassMath.NONE||angle>CompassMath.VERTICAL)throw new IllegalArgumentException("compass angle");
            return new Bearing(dimension,angle);
        }
    }
    static void register(IEventBus bus){
        BLOCKS.register(bus);TYPES.register(bus);
        NET.messageBuilder(Bearing.class,0,NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Bearing::write).decoder(Bearing::read)
                .consumerMainThread((msg,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->CompassClient.receive(msg)))
                .add();
        MinecraftForge.EVENT_BUS.addListener(BlackHoleCompass::hands);
    }
    private static void hands(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !p.isAlive()
                ||p.isSpectator() || p.connection==null || p instanceof net.minecraftforge.common.util.FakePlayer
                || (!p.getMainHandItem().is(ITEM.get())&&!p.getOffhandItem().is(ITEM.get())))return;
        ServerLevel w=p.serverLevel();
        if((w.getGameTime()+p.getId())%10!=0)return;
        var a=bearing(p,p.position());
        // The channel has no C2S message and no dimension positions on the wire.
        NET.send(PacketDistributor.PLAYER.with(()->p),new Bearing(w.dimension().location(),a));
    }

    private static int bearing(ServerPlayer p,Vec3 origin){
        Vec3 target=Singularity.compassTarget(p,origin);
        return target==null ? CompassMath.NONE : CompassMath.angle(target.x-origin.x,target.z-origin.z);
    }
    private static final DustParticleOptions NEEDLE = new DustParticleOptions(new Vector3f(.91f,.37f,1f),.78f);
    private static final DustParticleOptions EMPTY = new DustParticleOptions(new Vector3f(.42f,.50f,.60f),.67f);
    private static final DustParticleOptions CENTER = new DustParticleOptions(new Vector3f(.60f,.92f,1f),.77f);
    private static final double SIGHT_SQUARED=64;
    private static void dot(ServerLevel w,ServerPlayer p,DustParticleOptions dust,double x,double y,double z){
        w.sendParticles(p,dust,false,x,y,z,1,0,0,0,0);
    }
    private static void display(ServerLevel w,BlockPos pos){
        // Stagger block entities; only send nearby users their own bearings. No public blockstate
        // can expose whether someone else's private gate exists or where it is.
        if(Math.floorMod(w.getGameTime()+pos.asLong(),10)!=0)return;
        Vec3 origin=Vec3.atCenterOf(pos);
        for(var p:w.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos),false)){
            if(!p.isAlive()||p.isSpectator()||p.distanceToSqr(origin)>SIGHT_SQUARED)continue;
            int a=bearing(p,origin);
            double x=origin.x,z=origin.z,y=pos.getY()+1.025;
            if(a==CompassMath.NONE){dot(w,p,EMPTY,x,y,z);continue;}
            if(a==CompassMath.VERTICAL){
                dot(w,p,CENTER,x,y,z);dot(w,p,NEEDLE,x,y+.115,z);continue;
            }
            double theta=CompassMath.radians(a),dx=-Math.sin(theta),dz=Math.cos(theta);
            for(int i=-1;i<=2;i++)dot(w,p,NEEDLE,x+i*.16*dx,y,z+i*.16*dz);
            for(int sign:new int[]{-1,1})
                dot(w,p,NEEDLE,x+.17*dx+sign*.13*dz,y,z+.17*dz-sign*.13*dx);
            dot(w,p,CENTER,x,y,z);
        }
    }
    private static void report(ServerPlayer sp,Vec3 origin){
        var a=sp.isSpectator()?CompassMath.NONE:bearing(sp,origin);
        String key="black_hole_compass.void_aperture.";
        Component tip=a==CompassMath.NONE ? Component.translatable(key+"none")
                : a==CompassMath.VERTICAL ? Component.translatable(key+"vertical")
                : Component.translatable(key+"direction",Component.translatable(key+"bearing_"+a));
        sp.displayClientMessage(tip,true);
    }

    private static final class Dial extends Block implements EntityBlock {
        Dial(){super(Properties.of().strength(1.8f,5).sound(SoundType.COPPER));}
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
            var level=ctx.getLevel(); var pos=ctx.getClickedPos();
            if(!MachineBoundary.permits(level,pos) || level instanceof ServerLevel server
                    && (!Singularity.loaded(server,pos) || ProjectionClaims.blocked(server,pos)))return null;
            return defaultBlockState();
        }
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Marker(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
            return level instanceof ServerLevel w&&type==MARKER.get() ? (l,p,s,be)->display(w,p) : null;
        }
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
            if(hand!=InteractionHand.MAIN_HAND||!p.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(p instanceof ServerPlayer sp){
                int a=bearing(sp,Vec3.atCenterOf(pos));
                String key="black_hole_compass.void_aperture.";
                Component tip=a==CompassMath.NONE?Component.translatable(key+"none"):a==CompassMath.VERTICAL?
                    Component.translatable(key+"vertical"):Component.translatable(key+"direction",Component.translatable(key+"bearing_"+a));
                DeviceOptions.open(sp,pos,"黑洞指南针",tip,id->report(sp,Vec3.atCenterOf(pos)),"刷新方位");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
    private static final class Marker extends BlockEntity {
        Marker(BlockPos p,BlockState s){super(MARKER.get(),p,s);}
    }
}
