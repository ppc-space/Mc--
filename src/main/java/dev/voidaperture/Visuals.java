package dev.voidaperture;

import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

/** S2C-only decals: no owner, inventory, other endpoint or action parameters. */
final class Visuals {
    record Decal(Surface wall, int style) {}
    record Snapshot(ResourceLocation dimension, List<Decal> faces) {
        void encode(FriendlyByteBuf out) {
            out.writeResourceLocation(dimension);
            out.writeVarInt(faces.size());
            for (Decal d : faces) {
                out.writeBlockPos(d.wall.pos());
                out.writeEnum(d.wall.face());
                out.writeByte(d.style);
            }
        }
        static Snapshot decode(FriendlyByteBuf in) {
            ResourceLocation dimension = in.readResourceLocation();
            int count = in.readVarInt();
            if (count < 0 || count > MAX) throw new IllegalArgumentException("Snapshot size");
            List<Decal> faces = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Surface wall = new Surface(in.readBlockPos(), in.readEnum(net.minecraft.core.Direction.class));
                int style = in.readUnsignedByte();
                if (style > 8) throw new IllegalArgumentException("Snapshot style");
                faces.add(new Decal(wall, style));
            }
            return new Snapshot(dimension, faces);
        }
    }
    private static final int MAX = 512;
    private static final String VERSION = "v2.i1";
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

    private final Map<ServerPlayer, Snapshot> last = new WeakHashMap<>();
    void sync(ServerLevel level, ApertureManager data) {
        var players = level.players();
        if (players.isEmpty()) return;
        Map<Long, List<ServerPlayer>> watching = new HashMap<>();
        for (ServerPlayer p : players) {
            List<Decal> faces = new ArrayList<>();
            data.near(p.blockPosition(), 3, a -> {
                if (p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(a.wall.pos())) > 48 * 48 || !a.wall.loaded(level)) return;
                if (!watching.computeIfAbsent(a.wall.chunk(), k ->
                        level.getChunkSource().chunkMap.getPlayers(new ChunkPos(k), false)).contains(p)) return;
                int style = a.natural() ? 0 : switch (Controls.state(level, data, a)) {
                    case 0 -> 1;
                    case 1, 2 -> 2;
                    case 4 -> 4;
                    default -> 3;
                };
                faces.add(new Decal(a.wall, a.worm() ? style + 4 : style));
            });
            faces.sort(Comparator.comparingDouble(a -> p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(a.wall.pos()))));
            Snapshot snap = new Snapshot(level.dimension().location(), List.copyOf(faces.subList(0, Math.min(MAX, faces.size()))));
            if (!snap.equals(last.put(p, snap)) || level.getGameTime() % 100 == 0 && !faces.isEmpty())
                NET.send(PacketDistributor.PLAYER.with(() -> p), snap);
        }
    }
}
