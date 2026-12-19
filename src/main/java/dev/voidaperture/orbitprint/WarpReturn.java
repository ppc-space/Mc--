package dev.voidaperture.orbitprint;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;

/** Cosmetic only. Sent after removal so the original field station may already be gone. */
public record WarpReturn(ResourceLocation dimension,BlockPos center,int turns) {
    private static final String VERSION="1";
    private static final net.minecraftforge.network.simple.SimpleChannel NET=NetworkRegistry.ChannelBuilder
        .named(OrbitPrint.id("warp_return")).networkProtocolVersion(()->VERSION)
        .clientAcceptedVersions(VERSION::equals).serverAcceptedVersions(VERSION::equals).simpleChannel();
    public static void register(){
        NET.messageBuilder(WarpReturn.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((msg,b)->b.writeResourceLocation(msg.dimension).writeBlockPos(msg.center).writeByte(msg.turns))
            .decoder(b->new WarpReturn(b.readResourceLocation(),b.readBlockPos(),b.readUnsignedByte()&3))
            .consumerMainThread((msg,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->WarpRenderer.Returns.add(msg))).add();
    }
    static void send(ServerLevel w,BlockPos center,int turns){
        var at=new PacketDistributor.TargetPoint(center.getX(),center.getY()+16,center.getZ(),128,w.dimension());
        NET.send(PacketDistributor.NEAR.with(()->at),new WarpReturn(w.dimension().location(),center,turns));
    }
}
