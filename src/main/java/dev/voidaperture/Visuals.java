package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

/** S2C-only visible geometry: no owner, inventory, other endpoint or action parameters. */
final class Visuals {
    // Four visual states per family: ordinary, upgraded, feed, power. Natural remains zero.
    record Decal(Surface wall, int style) {
        boolean worm(){return style>=5&&style<=8;}
        int base(){return style==0?0:1+(style-1)%4;}
    }
    record Snapshot(ResourceLocation dimension, List<Decal> faces, List<BlockPos> gates) {
        void encode(FriendlyByteBuf out) {
            out.writeResourceLocation(dimension);
            out.writeVarInt(faces.size());
            for (Decal d : faces) {
                out.writeBlockPos(d.wall.pos());
                out.writeEnum(d.wall.face());
                out.writeByte(d.style);
            }
            out.writeVarInt(gates.size());
            for(var gate:gates)out.writeBlockPos(gate);
        }
        static Snapshot decode(FriendlyByteBuf in) {
            ResourceLocation dimension = in.readResourceLocation();
            int count = in.readVarInt();
            if (count < 0 || count > MAX) throw new IllegalArgumentException("Snapshot size");
            List<Decal> faces = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Surface wall = new Surface(in.readBlockPos(), in.readEnum(net.minecraft.core.Direction.class));
                int style = in.readUnsignedByte();
                if (style > 16) throw new IllegalArgumentException("Snapshot style");
                faces.add(new Decal(wall, style));
            }
            int size=in.readVarInt();
            if(size<0||size>MAX_GATES)throw new IllegalArgumentException("Gate snapshot size");
            List<BlockPos> gates=new ArrayList<>(size);
            for(int i=0;i<size;i++)gates.add(in.readBlockPos());
            return new Snapshot(dimension, faces, gates);
        }
    }
    private static final int MAX = 512;
    private static final int MAX_GATES = 32;
    private static final String VERSION = "v2.i3";
    private static final SimpleChannel NET = NetworkRegistry.ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID, "decals"))
            .networkProtocolVersion(() -> VERSION).clientAcceptedVersions(VERSION::equals)
            .serverAcceptedVersions(VERSION::equals).simpleChannel();
    static void register() {
        NET.messageBuilder(Snapshot.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode).decoder(Snapshot::decode)
                .consumerMainThread((msg, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Overlay.receive(msg)))
                .add();
    }

    // Industrial routes keep their peer in remote, outside the ordinary pairing table.
    static int visualState(ServerLevel level,ApertureManager data,Anchor a) {
        if(a.channel==0)return Controls.state(level,data,a);
        if(a.broken)return 4;
        if(a.paused)return 3;
        var other=FactoryLink.lookup(level,a);
        if(other==null)return 4;
        if(other.anchor().paused || !other.anchor().wall.loaded(other.world()))return 5;
        return a.source?1:2;
    }

    // Rows of shell.png hold the four families. Zero is reserved for natural openings.
    static int style(boolean worm, SupplyMode mode, int state) {
        int family=worm?4:mode==SupplyMode.FEED?8:mode==SupplyMode.POWER?12:0;
        return family + switch (state) {
            case 0 -> 1;
            case 1, 2 -> 2;
            case 4 -> 4;
            default -> 3;
        };
    }

    private final Map<ServerPlayer, Snapshot> last = new WeakHashMap<>();
    void sync(ServerLevel level, ApertureManager data) {
        var players = level.players();
        if (players.isEmpty()) return;
        Map<Long, List<ServerPlayer>> watching = new HashMap<>();
        var machines=Singularity.get(level);
        var open=new ArrayList<Singularity.Station>();
        if(!machines.locked&&SingularityBlocks.ENTRY.get()){
            for(var s:machines.cores.values()){
                if(s.live&&s.formed&&s.phase==SingularityBlocks.Phase.GATE&&s.stable()
                    &&Singularity.loaded(level,s.pos)&&Singularity.loaded(level,s.mouth))open.add(s);
            }
        }
        for (ServerPlayer p : players) {
            List<Decal> faces = new ArrayList<>();
            data.near(p.blockPosition(), 3, a -> {
                if (p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(a.wall.pos())) > 48 * 48 || !a.wall.loaded(level)) return;
                if (!watching.computeIfAbsent(a.wall.chunk(), k ->
                        level.getChunkSource().chunkMap.getPlayers(new ChunkPos(k), false)).contains(p)) return;
                int style=a.natural()?0:style(a.worm(),a.mode,visualState(level,data,a));
                faces.add(new Decal(a.wall,style));
            });
            faces.sort(Comparator.comparingDouble(a -> p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(a.wall.pos()))));
            var gates=new ArrayList<BlockPos>();
            for(var s:open){
                if(s.mouth.distToCenterSqr(p.position())>HorizonAnimation.RANGE*HorizonAnimation.RANGE)continue;
                if(watching.computeIfAbsent(ChunkPos.asLong(s.pos), k->level.getChunkSource().chunkMap.getPlayers(new ChunkPos(k),false)).contains(p)
                    &&watching.computeIfAbsent(ChunkPos.asLong(s.mouth), k->level.getChunkSource().chunkMap.getPlayers(new ChunkPos(k),false)).contains(p))
                    gates.add(s.pos);
            }
            gates.sort(Comparator.comparingDouble(pos->machines.cores.get(pos).mouth.distToCenterSqr(p.position())));
            if(gates.size()>MAX_GATES)gates.subList(MAX_GATES,gates.size()).clear();
            Collections.reverse(gates);
            Snapshot snap = new Snapshot(level.dimension().location(), List.copyOf(faces.subList(0, Math.min(MAX, faces.size()))),List.copyOf(gates));
            if (!snap.equals(last.put(p, snap)) || level.getGameTime() % 100 == 0 && (!faces.isEmpty()||!gates.isEmpty()))
                NET.send(PacketDistributor.PLAYER.with(() -> p), snap);
        }
    }
}
