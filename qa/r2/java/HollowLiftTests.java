package dev.voidaperture.orbitprint;

import com.mojang.authlib.GameProfile;
import dev.voidaperture.MachineBoundary;
import dev.voidaperture.ProjectionClaims;
import dev.voidaperture.R2;
import dev.voidaperture.hollow.HollowGate;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class HollowLiftTests {
    private static void finish(WarpPreview.Node n,ServerPlayer player){
        var job=n.lift;
        n.lift=new StationLift.Job(job.layer(),job.mask(),
            player.serverLevel().getGameTime()-StationLift.DURATION,job.buyer(),job.paid());
        n.step();
    }

    @GameTest(template="va_empty",batch="hollowStationLift",timeoutTicks=200)
    public static void hollowStation(GameTestHelper h){
        var server=h.getLevel().getServer();
        var w=server.getLevel(HollowGate.KEY);
        var pos=new BlockPos(6152,178,6152);
        var player=new ServerPlayer(server,h.getLevel(),new GameProfile(UUID.randomUUID(),"PrismLift"));
        var link=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(link);
        try{
            server.getPlayerList().placeNewPlayer(link,player);
            player.setGameMode(GameType.SURVIVAL);
            w.getChunkAt(pos);
            for(var a:BlockPos.betweenClosed(pos.offset(-6,0,-6),pos.offset(6,6,6)))
                if(!w.isEmptyBlock(a))w.setBlock(a,Blocks.AIR.defaultBlockState(),2);
            player.teleportTo(w,pos.getX()+5.5,pos.getY(),pos.getZ()+.5,0f,0f);
            w.setBlock(pos,WarpPreview.DEVICES[0].defaultBlockState(),2);
            var n=(WarpPreview.Node)w.getBlockEntity(pos);
            n.owner=player.getUUID();
            var foot=pos.west();
            h.assertTrue(!MachineBoundary.permits(w,foot)&&MachineBoundary.logisticsClaim(w,foot)
                &&ProjectionClaims.blocked(w,foot)&&!WarpSurvival.clear(w,foot,player),"ordinary projections still blocked");
            h.assertTrue(!ProjectionClaims.blockedForStationPart(w,foot,pos),"physical station shell permitted");
            for(var c:n.plan())player.getInventory().add(new ItemStack(WarpPart.BLOCKS[c.part()]));
            int feet=Long.bitCount(StationLift.layerMask(n.plan(),1));
            w.setBlock(foot,Blocks.STONE.defaultBlockState(),2);
            h.assertTrue(!StationLift.start(n,player,1)&&StationLift.count(player,0)==feet,"blocked start leaves inventory intact");
            w.removeBlock(foot,false);
            h.assertTrue(StationLift.start(n,player,1),"first attempt");
            w.setBlock(foot,Blocks.STONE.defaultBlockState(),2);
            finish(n,player);
            h.assertTrue(n.rank==0&&StationLift.count(player,0)==feet&&w.getBlockState(foot).is(Blocks.STONE),"changed clearance refunds");
            w.removeBlock(foot,false);
            for(int tier=1;tier<=5;tier++){
                player.setShiftKeyDown(true);
                WarpMenu.open(player,n);
                var menu=(WarpMenu)player.containerMenu;
                h.assertTrue(menu.clickMenuButton(player,19+tier)&&n.lift!=null,"start layer "+tier);
                finish(n,player);
                h.assertTrue(n.rank==tier&&WarpUpgrade.complete(n.plan(),WarpUpgrade.filled(w,n,player))==tier
                    &&FieldCrystal.online(n),"completed layer "+tier);
            }
            h.assertTrue(player.getInventory().isEmpty(),"paid for exactly all 57 parts");
            n.load(n.saveWithoutMetadata());
            h.assertTrue(n.rank==5&&FieldCrystal.online(n),"rank survives reload");
            w.removeBlock(foot,false);
            h.assertTrue(!FieldCrystal.online(n)&&!StationLift.start(n,player,1),"repair needs material");
            player.getInventory().add(new ItemStack(WarpPart.BLOCKS[0]));
            h.assertTrue(StationLift.start(n,player,1),"repair starts");
            finish(n,player);
            h.assertTrue(FieldCrystal.online(n)&&player.getInventory().isEmpty(),"repaired in survival");
            player.setShiftKeyDown(false);
            n.kind=WarpKind.LOGIC;n.target=pos.north(5);n.stage=WarpPreview.Stage.PLAN;
            var core=WarpSurvival.core(n);
            for(int i=0;i<16;i++)if(n.kind.required(i)>0)
                player.getInventory().add(new ItemStack(WarpMenu.item(n.kind,i),n.kind.required(i)));
            player.getInventory().add(new ItemStack(R2.item("signal")));
            WarpSurvival.direct(n,player);
            h.assertTrue(n.localJob==WarpKind.LOGIC,"local construction starts");
            n.started=w.getGameTime()-44;n.step();
            h.assertTrue(w.getBlockState(core).getBlock().asItem()==R2.item("logic")
                &&player.getInventory().isEmpty()&&n.stage==WarpPreview.Stage.OFF,"local construction completes");
            player.setGameMode(GameType.CREATIVE);
            w.removeBlock(pos.above(5),false);
            h.assertTrue(StationLift.start(n,player,5),"creative crown repair");
            finish(n,player);
            h.assertTrue(FieldCrystal.online(n)&&player.getInventory().isEmpty(),"creative repair completes");
        }finally{
            if(server.getPlayerList().getPlayer(player.getUUID())==player)server.getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
        h.succeed();
    }
}
