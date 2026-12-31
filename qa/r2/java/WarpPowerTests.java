package dev.voidaperture;

import com.mojang.authlib.GameProfile;
import dev.voidaperture.orbitprint.WarpPreview;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class WarpPowerTests {
    private static final BlockPos SOURCE=new BlockPos(1,2,3), STATION=new BlockPos(5,2,3);
    private static FakePlayer operator(GameTestHelper h){
        return new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"WarpPowerTest"));
    }
    private static void setup(GameTestHelper h,String source){
        h.setBlock(SOURCE,Block.byItem(Industry.item(source)));
        h.setBlock(STATION,Block.byItem(Industry.item("warp_station_prism")));
    }
    private static void connect(GameTestHelper h,ServerPlayer player,BlockPos p,BlockPos q,boolean industrial){
        var w=h.getLevel();var data=ApertureManager.get(w);
        var a=Anchor.create(w,new Surface(h.absolutePos(p),Direction.UP),player.getUUID(),Rules.Roll.RANDOM);
        var b=Anchor.create(w,new Surface(h.absolutePos(q),Direction.UP),player.getUUID(),Rules.Roll.RANDOM);
        data.add(a);data.add(b);
        if(industrial){
            FactoryLink.edit(player,a,10);FactoryLink.edit(player,b,13);FactoryLink.edit(player,b,14);
        }else{
            Controls.execute(player,a,"link");Controls.execute(player,b,"link");
        }
        h.assertTrue(a.source&&a.channel==(industrial?1:0)&&FactoryLink.other(w,a).anchor()==b,"pair directly with station core");
    }
    public static void disconnect(GameTestHelper h,BlockPos p,BlockPos q){
        var data=ApertureManager.get(h.getLevel());
        for(var pos:new BlockPos[]{p,q}){
            var end=data.at(new Surface(h.absolutePos(pos),Direction.UP));
            if(end!=null)data.detach(end);
        }
    }
    public static Runnable chestRoute(GameTestHelper h,ServerPlayer p,BlockPos box,BlockPos station,Direction side,boolean industrial){
        var w=h.getLevel();var data=ApertureManager.get(w);
        var a=Anchor.create(w,new Surface(h.absolutePos(box),Direction.UP),p.getUUID(),Rules.Roll.RANDOM);
        var b=Anchor.create(w,new Surface(h.absolutePos(station),side),p.getUUID(),Rules.Roll.RANDOM);
        data.add(a);data.add(b);
        if(industrial){
            FactoryLink.edit(p,a,11);FactoryLink.edit(p,b,13);FactoryLink.edit(p,b,14);
        }else{
            Controls.execute(p,a,"link");Controls.execute(p,b,"link");
        }
        h.assertTrue(a.source&&a.channel==(industrial?2:0)&&FactoryLink.other(w,a).anchor()==b,"pair box directly with station");
        return ()->Freight.tick(w,data,a);
    }
    public static void removeChestRoute(GameTestHelper h,BlockPos box,BlockPos station,Direction side){
        var data=ApertureManager.get(h.getLevel());
        var a=data.at(new Surface(h.absolutePos(box),Direction.UP));
        var b=data.at(new Surface(h.absolutePos(station),side));
        if(a!=null)data.detach(a);
        if(b!=null)data.detach(b);
    }
    public static void supply(GameTestHelper h,ServerPlayer player,BlockPos p,BlockPos q,int units){
        h.setBlock(p,Block.byItem(R2.item("energy30")));
        var d=(R2Device)h.getBlockEntity(p);d.line.owner=player.getUUID();
        d.line.ports[Direction.UP.ordinal()]=4;
        connect(h,player,p,q,false);
        while(units>0){
            int amount=Math.min(100,units);
            d.energy=amount*1000;d.share(h.getLevel());
            h.assertTrue(d.energy==0,"generator debited only for accepted units");
            units-=amount;
        }
    }

    @GameTest(template="va_empty",timeoutTicks=80)
    public static void directGeneratorTick(GameTestHelper h){
        setup(h,"energy20");
        var w=h.getLevel();var player=operator(h);
        var d=(R2Device)h.getBlockEntity(SOURCE);d.line.owner=player.getUUID();
        d.line.ports[Direction.UP.ordinal()]=6;
        connect(h,player,SOURCE,STATION,false);
        var a=ApertureManager.get(w).at(new Surface(d.getBlockPos(),Direction.UP));
        var b=ApertureManager.get(w).peer(a);
        var power=WarpPreview.powerAt(w,b.wall.pos());
        d.energy=2500;d.share(w);
        h.assertTrue(power.amount()==0&&d.energy==2500,"closed face");
        d.line.ports[Direction.UP.ordinal()]=4;
        b.paused=true;d.share(w);b.paused=false;
        h.assertTrue(power.amount()==0&&d.energy==2500,"paused route");
        d.share(w);
        h.assertTrue(power.amount()==2&&d.energy==500&&a.powerFlow&&b.powerFlow,"keep fractional LE");
        h.assertTrue(new AnchorMenu(1,player.getInventory(),w,a).stationPower()==2
            &&new AnchorMenu(2,player.getInventory(),w,b).stationPower()==2,"both aperture screens report the station charge");
        d.setItem(0,new ItemStack(Items.COAL));
        h.runAfterDelay(6,()->{
            try{
                h.assertTrue(power.amount()==42&&d.energy==500&&d.getItem(0).isEmpty(),"one coal adds 40 fold through normal ticks");
                var be=h.getBlockEntity(STATION);
                var saved=be.saveWithoutMetadata();
                h.assertTrue(saved.getInt("StationFold")==42,"station persists its charge");
                be.load(saved);
                h.assertTrue(power.amount()==42,"charge restores");
            }finally{disconnect(h,SOURCE,STATION);}
            h.succeed();
        });
    }

    @GameTest(template="va_empty")
    public static void industrialPowerAndCap(GameTestHelper h){
        setup(h,"energy30");
        var w=h.getLevel();var player=operator(h);
        var d=(R2Device)h.getBlockEntity(SOURCE);d.line.owner=player.getUUID();
        d.line.ports[Direction.UP.ordinal()]=4;
        connect(h,player,SOURCE,STATION,true);
        try{
            var power=WarpPreview.powerAt(w,h.absolutePos(STATION));
            for(int i=0;i<47;i++){d.energy=100000;d.share(w);}
            d.energy=120500;d.share(w);d.share(w);
            h.assertTrue(power.amount()==4800&&d.energy==20500,"full station leaves excess with generator");
            h.assertTrue(!power.pay(w,player.getUUID(),4800,()->false)&&power.amount()==4800,"veto restores full charge");
            h.assertTrue(power.pay(w,player.getUUID(),4800,()->true)&&power.amount()==0,"maximum tier can use station alone");
            d.share(w);
            h.assertTrue(power.amount()==20&&d.energy==500,"automatically resume charging");
        }finally{disconnect(h,SOURCE,STATION);}
        h.succeed();
    }

    @GameTest(template="va_empty")
    public static void foldGeneratorAndBackup(GameTestHelper h){
        setup(h,"fold_generator");
        var w=h.getLevel();var player=operator(h);var owner=player.getUUID();
        var d=(Workshop)h.getBlockEntity(SOURCE);d.owner=owner;
        connect(h,player,SOURCE,STATION,false);
        try{
            var power=WarpPreview.powerAt(w,h.absolutePos(STATION));
            int up=1<<Direction.UP.get3DDataValue();
            h.assertTrue(FoldEnergy.deposit(w,d.getBlockPos(),owner,8,up)==8&&power.amount()==8,"fold generator shares original emission budget");
            h.setBlock(STATION.below(),Block.byItem(Industry.item("fold_energy_pedestal")));
            var bank=(FoldEnergy.Bank)h.getBlockEntity(STATION.below());bank.owner=owner;bank.balance.accept(392);
            var at=h.absolutePos(STATION);
            h.assertTrue(!power.pay(w,owner,8,()->FoldEnergy.tryWork(w,at,owner,1,()->true))
                &&bank.balance.amount()==392&&power.amount()==8,"station-only payment also blocks nested spending");
            h.assertTrue(!power.pay(w,owner,401,()->true)&&bank.balance.amount()==392&&power.amount()==8,"insufficient combined power");
            h.assertTrue(!power.pay(w,owner,400,()->false)&&bank.balance.amount()==392&&power.amount()==8,"rollback both debits");
            h.assertTrue(power.pay(w,owner,400,()->true)&&bank.balance.amount()==0&&power.amount()==0,"pay only the shortfall from bank");
        }finally{disconnect(h,SOURCE,STATION);}
        h.succeed();
    }
}
