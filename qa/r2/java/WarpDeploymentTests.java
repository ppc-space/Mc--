package dev.voidaperture.orbitprint;

import com.mojang.authlib.GameProfile;
import dev.voidaperture.WarpPowerTests;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class WarpDeploymentTests {
    @GameTest(template="va_empty",timeoutTicks=100)
    public static void multipleBoxesTick(GameTestHelper h){
        var w=h.getLevel();var book=WarpBook.get(w);
        var player=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"SupplyTest"));
        var station=new BlockPos(3,2,3);var pos=h.absolutePos(station);
        var left=station.west(2);var right=station.east(2);
        h.setBlock(station,WarpPreview.DEVICES[0]);h.setBlock(left,Blocks.CHEST);h.setBlock(right,Blocks.BARREL);
        var n=(WarpPreview.Node)h.getBlockEntity(station);
        var a=(Container)h.getBlockEntity(left);var b=(Container)h.getBlockEntity(right);
        a.setItem(0,new ItemStack(Items.COPPER_INGOT,48));b.setItem(0,new ItemStack(Items.COPPER_INGOT,48));
        n.kind=WarpKind.WAREHOUSE;n.slot=7;n.feed=WarpPreview.OrderFeed.AUTO;
        n.load(n.saveWithoutMetadata());
        h.assertTrue(n.feed==WarpPreview.OrderFeed.AUTO&&n.slot==7,"station restores the selected order and feed switch");
        WarpPowerTests.chestRoute(h,player,left,station,Direction.WEST,false);
        WarpPowerTests.chestRoute(h,player,right,station,Direction.EAST,true);
        h.runAfterDelay(45,()->{
            try{
                var entry=book.find(pos,n.kind,7);
                h.assertTrue(entry!=null&&entry.order.count(0)==24,"two loaded routes fill exactly one copper requirement");
                h.assertTrue(a.getItem(0).getCount()==32&&b.getItem(0).getCount()==40,"automatic routes share demand at eight and four per pulse");
                h.assertTrue(WarpBook.load(book.save(new net.minecraft.nbt.CompoundTag())).find(pos,n.kind,7).order.count(0)==24,
                    "station ledger persists by position, kind and slot");
                h.assertTrue(book.find(pos,n.kind,0)==null,"unselected slot untouched");
            }finally{
                WarpPowerTests.removeChestRoute(h,left,station,Direction.WEST);
                WarpPowerTests.removeChestRoute(h,right,station,Direction.EAST);
                var e=book.find(pos,n.kind,7);
                if(e!=null){e.order=WarpOrder.fresh(player.getUUID(),n.kind);book.record(pos,e);}
            }
            h.succeed();
        });
    }
    @GameTest(template="va_empty",batch="stationPowerDeployment",timeoutTicks=160)
    public static void chestAndGeneratorDeployment(GameTestHelper h){
        var w=h.getLevel();
        // The vanilla mock is creative-only and has no channel for Forge login events.
        var player=new ServerPlayer(w.getServer(),w,new GameProfile(UUID.randomUUID(),"StationBuilder"));
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        var station=new BlockPos(3,1,3);var source=new BlockPos(1,3,1);var chest=new BlockPos(5,3,5);
        var pos=h.absolutePos(station);
        var book=WarpBook.get(w);var kind=WarpKind.WELL;
        try{
            w.getServer().getPlayerList().placeNewPlayer(connection,player);
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
            var removed=ResourceLocation.parse("void_aperture:link_station");
            h.assertTrue(!ForgeRegistries.BLOCKS.containsKey(removed)&&!ForgeRegistries.ITEMS.containsKey(removed),
                "no standalone link station is registered");
            h.setBlock(station,WarpPreview.DEVICES[0]);h.setBlock(chest,Blocks.CHEST);
            var n=(WarpPreview.Node)h.getBlockEntity(station);
            n.owner=player.getUUID();
            var box=(Container)h.getBlockEntity(chest);
            box.setItem(0,new ItemStack(Items.DIAMOND,6));
            var named=new ItemStack(WarpMenu.item(kind,1),5);
            named.setHoverName(net.minecraft.network.chat.Component.literal("Keep"));
            box.setItem(1,named);
            box.setItem(2,new ItemStack(WarpMenu.item(kind,0),2));
            box.setItem(3,new ItemStack(WarpMenu.item(kind,1),1));
            box.setItem(4,new ItemStack(WarpMenu.item(kind,1),9));
            box.setItem(5,new ItemStack(Items.COPPER_INGOT,32));
            for(int i=2;i<16;i++)if(kind.required(i)>0)
                box.setItem(6+i,new ItemStack(WarpMenu.item(kind,i),kind.required(i)*2));
            var tick=WarpPowerTests.chestRoute(h,player,chest,station,Direction.EAST,false);
            tick.run();
            h.assertTrue(box.getItem(5).getCount()==32,"no default order on an untouched station");
            int feet=Long.bitCount(StationLift.layerMask(n.plan(),1));
            player.getInventory().add(new ItemStack(WarpPart.BLOCKS[0],feet));
            h.assertTrue(StationLift.start(n,player,1),"station can upgrade with a supply aperture on the side");
            n.lift=new StationLift.Job(1,n.lift.mask(),w.getGameTime()-StationLift.DURATION,player.getUUID(),true);
            StationLift.tick(n);
            h.assertTrue(n.rank==1&&StationLift.count(player,0)==0,"base assembly succeeds without removing aperture");
            WarpMenu.open(player,n);
            var menu=(WarpMenu)player.containerMenu;
            h.assertTrue(menu.clickMenuButton(player,kind.action())&&menu.value(WarpMenu.FEED)==1,"enter order and arm automatic supply");
            player.getInventory().add(new ItemStack(WarpMenu.item(kind,1),2));
            h.assertTrue(menu.clickMenuButton(player,0)&&menu.value(1)==2,"manual deposit through the station");
            tick.run();tick.run();menu.broadcastChanges();
            var entry=book.find(pos,kind,0);
            h.assertTrue(entry.order.ready()&&box.getItem(2).getCount()==1&&box.getItem(3).isEmpty()&&box.getItem(4).getCount()==8,
                "only one core and two missing blocks taken from multiple slots");
            h.assertTrue(box.getItem(0).getCount()==6&&box.getItem(1).getCount()==5&&box.getItem(5).getCount()==32,"unrelated and tagged stacks retained");
            h.assertTrue(menu.clickMenuButton(player,1)&&menu.value(WarpMenu.FEED)==0,"refund pauses automatic supply");
            tick.run();
            h.assertTrue(book.find(pos,kind,0)==null&&box.getItem(4).getCount()==8,"no immediate refill after refund");
            h.assertTrue(menu.clickMenuButton(player,2),"resume supply");
            // Supply is limited to eight items per pulse. The well uses sixteen now.
            tick.run();tick.run();menu.broadcastChanges();
            entry=book.find(pos,kind,0);
            h.assertTrue(entry.order.ready()&&box.getItem(2).isEmpty()&&box.getItem(4).getCount()==4,"replenish after resuming");
            h.assertTrue(menu.clickMenuButton(player,5),"switch order");
            tick.run();
            h.assertTrue(book.find(pos,kind,1).order.count(1)==4&&entry.order.ready(),"per-slot accounting");
            h.assertTrue(menu.clickMenuButton(player,1)&&menu.clickMenuButton(player,4),"clear second and return to first");
            n.target=pos.above(4);n.stage=WarpPreview.Stage.PLAN;
            WarpSurvival.start(n,player);
            h.assertTrue(n.pending==null&&entry.order.ready(),"unpowered station cannot deploy");
            WarpPowerTests.supply(h,player,source,station,410);
            menu.broadcastChanges();
            h.assertTrue(menu.value(WarpMenu.POWER)==410&&menu.value(WarpMenu.STORED)==410,"console exposes the direct charge");
            h.assertTrue(menu.clickMenuButton(player,18)&&n.pending==entry&&n.power.amount()==410,"reserve order without early payment");
            n.started=w.getGameTime()-44;
            n.step();
            h.assertTrue(entry.order.stage==WarpOrder.Stage.DEPLOYED&&entry.core!=null&&w.getBlockEntity(entry.core)!=null,
                "survival deployment places a real machine without a bank");
            h.assertTrue(n.power.amount()==10,"deduct exactly 400 from the station");
            player.getInventory().selected=8;
            player.setShiftKeyDown(true);
            var core=entry.core;
            h.assertTrue(WarpConstruction.interact(player,core)&&WarpConstruction.interact(player,core)
                &&entry.order.stage==WarpOrder.Stage.SEALED&&entry.core==null,"recover to the original station");
            box.setItem(2,new ItemStack(WarpMenu.item(kind,0),2));
            tick.run();
            h.assertTrue(box.getItem(2).getCount()==2,"sealed order never pulls fresh materials");
        }finally{
            WarpPowerTests.disconnect(h,source,station);
            WarpPowerTests.removeChestRoute(h,chest,station,Direction.EAST);
            for(int slot=0;slot<=1;slot++){
                var e=book.find(pos,kind,slot);
                if(e!=null){e.order=WarpOrder.fresh(player.getUUID(),kind);book.record(pos,e);}
            }
            if(w.getServer().getPlayerList().getPlayer(player.getUUID())==player)
                w.getServer().getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
        h.succeed();
    }
}
