package dev.voidaperture.orbitprint;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;

/** Cosmetic only. Sent after removal so the original field station may already be gone. */
public record WarpReturn(ResourceLocation dimension,BlockPos center,int turns,WarpKind kind) {
    private static final String VERSION="3";
    private static final net.minecraftforge.network.simple.SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(OrbitPrint.id("warp_return")).networkProtocolVersion(()->VERSION)
        .clientAcceptedVersions(VERSION::equals).serverAcceptedVersions(VERSION::equals).simpleChannel();
    record Lock(BlockPos station,BlockPos center,boolean cancel){}
    static void lock(BlockPos at,BlockPos center,boolean cancel){NET.sendToServer(new Lock(at,center,cancel));}
    private static void apply(Lock msg,net.minecraft.server.level.ServerPlayer p){
        if(p==null||!p.isAlive()||!p.isCreative()&&!WarpSurvival.survival(p))return;
        var w=p.serverLevel();
        if(!w.hasChunkAt(msg.station)||msg.station.distToCenterSqr(p.position())>96*96
            ||!(w.getBlockEntity(msg.station) instanceof WarpPreview.Node n)||!n.allowed(p)
            ||!n.getBlockState().is(WarpPreview.DEVICES[0])||!p.getUUID().equals(n.operator)||n.stage!=WarpPreview.Stage.AIM)return;
        if(msg.cancel||n.follow()){n.clearTarget();n.sync();WarpPreview.say(p,"已取消选址。");return;}
        var c=msg.center;
        if(!w.hasChunkAt(c)||w.isOutsideBuildHeight(c)||w.isOutsideBuildHeight(c.above(n.kind.height-1))
            ||!w.getWorldBorder().isWithinBounds(c)||!w.mayInteract(p,c)||Math.abs(c.getY()-msg.station.getY())>WarpField.HEIGHT
            ||!WarpLayout.inRange(c.getX()-msg.station.getX(),c.getZ()-msg.station.getZ(),WarpField.LIMIT)){
            WarpPreview.say(p,"地基中心超出范围。请在距折跃站水平 56 格、高差 64 格内选址。");return;
        }
        if(!c.equals(WarpPreview.aim(p,1))){
            WarpPreview.say(p,"准星位置已变化，请对准目标再次右击。");return;
        }
        n.operator=null;n.target=c.immutable();n.stage=WarpPreview.Stage.PROJECT;n.started=w.getGameTime();
        n.coverage();n.sync();n.report(p);
    }
    public static void register(){
        NET.messageBuilder(Lock.class,1,NetworkDirection.PLAY_TO_SERVER)
            .encoder((m,b)->b.writeBlockPos(m.station).writeBlockPos(m.center).writeBoolean(m.cancel))
            .decoder(b->new Lock(b.readBlockPos(),b.readBlockPos(),b.readBoolean()))
            .consumerMainThread((m,ctx)->apply(m,ctx.get().getSender())).add();
        NET.messageBuilder(WarpReturn.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg,b)->b.writeResourceLocation(msg.dimension).writeBlockPos(msg.center).writeByte(msg.turns).writeByte(msg.kind.ordinal()))
            .decoder(b->new WarpReturn(b.readResourceLocation(),b.readBlockPos(),b.readUnsignedByte()&3,WarpKind.fromIndex(b.readUnsignedByte())))
            .consumerMainThread((msg,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->WarpRenderer.Returns.add(msg))).add();
    }
    static void send(ServerLevel w,BlockPos center,int turns,WarpKind kind){
        var at=new PacketDistributor.TargetPoint(center.getX(),center.getY()+16,center.getZ(),128,w.dimension());
        NET.send(PacketDistributor.NEAR.with(()->at),new WarpReturn(w.dimension().location(),center,turns,kind));
    }
}
