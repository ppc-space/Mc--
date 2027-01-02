package dev.voidaperture;

import dev.voidaperture.hollow.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class CityIndustryTests {
    @GameTest(template="va_empty",batch="citySite",timeoutTicks=300)
    public static void construction(GameTestHelper h){
        var server=h.getLevel().getServer();
        var w=server.getLevel(HollowGate.KEY);
        var anchor=new BlockPos(9128,166,9128);
        var player=new net.minecraft.server.level.ServerPlayer(server,h.getLevel(),
            new com.mojang.authlib.GameProfile(UUID.randomUUID(),"CityBuilder"));
        var link=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(link);
        try{
            server.getPlayerList().placeNewPlayer(link,player);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.teleportTo(w,anchor.getX()+2,166,anchor.getZ(),0,0);
            var site=anchor.relative(player.getDirection(),36).atY(119);
            for(int x=-24;x<=24;x++)for(int z=-24;z<=24;z++){
                w.getChunkAt(site.offset(x,0,z));
                for(int y=0;y<28;y++){
                    var q=site.offset(x,y,z);
                    if(!w.isEmptyBlock(q))w.setBlock(q,Blocks.AIR.defaultBlockState(),2);
                }
            }
            w.setBlock(anchor,RuinNodes.dormant().defaultBlockState().setValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT,true),2);
            var parts=List.of(R2.item("refraction_wafer"),R2.item("rift_iron_ingot"),Items.AMETHYST_SHARD);
            for(int i=0;i<3;i++){
                Archive74.learn(player,i);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(parts.get(i),4));
                Restoration.interact(player,anchor);
            }
            h.assertTrue(Restoration.flags(w,anchor)==7,"restoration complete");
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,item("plan"));
            for(int phase=1;phase<=3;phase++){
                for(boolean confirm:new boolean[]{false,true}){
                    player.getCooldowns().removeCooldown(R2.item("plan"));
                    player.setShiftKeyDown(confirm);
                    Base77.interact(player,anchor);
                }
                var city=City79.site(w,anchor);
                h.assertTrue(city!=null&&city.printing,"start phase "+phase);
                for(int n=0;n<450&&city.printing;n++)City79.tick(w);
                h.assertTrue(city.active==phase&&w.getBlockState(city.console(phase)).is(Panels79.get(0,8)),
                    "physical city phase "+phase+" "+city.state());
            }
            var city=City79.site(w,anchor);
            player.setShiftKeyDown(false);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.REDSTONE));
            City79.console(player,city.console(2));
            h.assertTrue(city.enabled,"phase II redstone control");
            var depot=put(w,anchor.east(4),"depot",player.getUUID());
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.HOPPER));
            var at=depot.getBlockPos();
            var hit=new net.minecraft.world.phys.BlockHitResult(at.getCenter(),Direction.UP,at,false);
            for(boolean enabled:new boolean[]{true,false}){
                w.getBlockState(at).use(w,player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
                h.assertTrue(depot.cityDepot==enabled,"toggle depot");
            }
            var hub=put(w,anchor.west(2),"vault",player.getUUID());
            var receipt=RelicTests.receipt(w,player.getUUID());
            hub.setItem(0,receipt);
            R2Vault.open(player,hub,true);
            h.assertTrue(player.containerMenu instanceof R2Vault local&&ItemStack.matches(receipt,local.getSlot(0).getItem()),"local vault");
            player.closeContainer();
            player.teleportTo(h.getLevel(),0,130,0,0,0);
            R2Vault.open(player,hub,true);
            var view=(R2Vault)player.containerMenu;
            h.assertTrue(view.getSlot(0).getItem().isEmpty()&&!view.getSlot(1).mayPlace(receipt)
                &&view.quickMoveStack(player,0).isEmpty()&&hub.getItem(0)==receipt,"no remote vault extraction or deposit");
            player.closeContainer();
        }finally{
            City79.remove(w,anchor);
            if(server.getPlayerList().getPlayer(player.getUUID())==player)server.getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
        h.succeed();
    }
    private static R2Device put(ServerLevel w,BlockPos pos,String key,UUID owner){
        w.getChunkAt(pos);
        w.setBlock(pos,Block.byItem(R2.item(key)).defaultBlockState(),2);
        var d=(R2Device)w.getBlockEntity(pos);
        if(d==null)throw new IllegalStateException("missing "+key+" at "+pos);
        d.line.owner=owner;
        if(d.line.framed())for(var c:d.frame().facing(d.frameFace()))if(c.part()!=FactoryPlan.Part.CORE)
            w.setBlock(pos.offset(c.offset()),c.part().block(key).defaultBlockState(),2);
        d.formed=d.structure(w);
        if(!d.formed)throw new AssertionError(key+" frame");
        return d;
    }
    private static ItemStack item(String id){return new ItemStack(R2.item(id));}
    private static void loaded(GameTestHelper h,BlockPos center,java.util.function.Consumer<ServerLevel> run){
        var w=h.getLevel().getServer().getLevel(HollowGate.KEY);
        int x=center.getX()>>4,z=center.getZ()>>4;
        w.setChunkForced(x,z,true);
        w.getChunkAt(center);
        h.runAfterDelay(12,()->{
            try{
                h.assertTrue(w.shouldTickBlocksAt(net.minecraft.world.level.ChunkPos.asLong(center)),"chunk ticking");
                run.accept(w);
            }finally{
                Industry79.remove(w,center);
                w.setChunkForced(x,z,false);
            }
            h.succeed();
        });
    }

    @GameTest(template="va_empty",batch="cityIndustry",timeoutTicks=180)
    public static void power(GameTestHelper h){
        var center=new BlockPos(8056,177,8056);
        loaded(h,center,w->{
            UUID owner=UUID.randomUUID();
            h.assertTrue(ProjectionClaims.blocked(w,center)&&!ProjectionClaims.blockedForCity(w,center),"city local build");
            var bank=put(w,center,"energy31",owner);
            var depot=put(w,center.east(),"depot",owner);
            depot.cityDepot=true;depot.setItem(0,item("slice"));
            var well=put(w,center.offset(-5,0,-4),"well",owner);
            var black=put(w,center.offset(3,0,4),"abyss",owner);
            var logic=put(w,center.offset(-5,0,3),"logic",owner);
            var star=put(w,center.offset(3,0,-4),"spectrum",owner);
            var kiln=put(w,center.above(10),"anneal",owner);
            var foreign=put(w,center.below(10),"well",UUID.randomUUID());
            var all=List.of(well,logic,star,kiln,black);
            for(var d:all)d.setItem(0,item(d.line.recipe().inputs().get(0)));
            black.line.ignited=true;black.line.done=true;black.setItem(0,ItemStack.EMPTY);
            bank.energy=bank.capacity()/4+10000;
            Industry79.tick(w,center,center,1,false,owner,true);
            h.assertTrue(black.energy==0,"first phase inactive");
            Industry79.tick(w,center,center,2,false,owner,true);
            h.assertTrue(black.energy==10000&&bank.energy==bank.capacity()/4,"protect before work, reserve 25%");
            Industry79.remove(w,center);
            bank.energy=bank.capacity();
            Industry79.tick(w,center,center,2,false,owner,true);
            int total=all.stream().mapToInt(d->d.energy).sum();
            h.assertTrue(all.stream().allMatch(d->d.energy>0)&&foreign.energy==0&&bank.capacity()-bank.energy==total-10000,
                "all five and exact LE debit "+Industry79.status(w,center));
            h.assertTrue(logic.getItem(1).isEmpty(),"no phase II deliveries");
            Industry79.remove(w,center);
            black.line.maintain();black.line.protect=false;black.energy=0;
            Industry79.tick(w,center,center,2,false,owner,true);
            h.assertTrue(black.energy==0,"disabled idle shield");
        });
    }

    @GameTest(template="va_empty",batch="cityIndustry",timeoutTicks=180)
    public static void logistics(GameTestHelper h){
        var center=new BlockPos(8120,177,8120);
        loaded(h,center,w->{
            UUID owner=UUID.randomUUID();
            var depot=put(w,center,"depot",owner);
            depot.cityDepot=true;depot.load(depot.saveWithoutMetadata());
            h.assertTrue(depot.cityDepot,"depot enrollment persists");
            var spare=put(w,center.east(),"depot",owner);
            var other=put(w,center.west(),"depot",UUID.randomUUID());other.cityDepot=true;
            var well=put(w,center.offset(-5,0,-4),"well",owner);
            var black=put(w,center.offset(3,0,4),"abyss",owner);
            var logic=put(w,center.offset(-5,0,3),"logic",owner);
            var star=put(w,center.offset(3,0,-4),"spectrum",owner);
            var kiln=put(w,center.above(10),"anneal",owner);
            spare.setItem(0,item("blank"));other.setItem(0,item("blank"));
            RelicTests.receipt(w,owner);
            well.line.ports[Direction.EAST.ordinal()]=5;
            well.line.ports[Direction.WEST.ordinal()]=2;
            star.line.ports[Direction.WEST.ordinal()]=5;
            star.line.ports[Direction.EAST.ordinal()]=2;
            star.line.scan=true;star.line.continuous=true;
            star.setItem(0,item("guidebase"));
            well.energy=1000;star.energy=24000;star.progress=1199;
            star.line.process(w);
            var proof=star.getItem(7).copy();
            h.assertTrue(HollowGate.isAuthentic(w,proof),"qualified optical scan: "+star.status);
            well.setItem(8,item("prism"));
            String[] raw={"anti","slice","carrier","fluid","base","guidebase"};
            for(int i=0;i<raw.length;i++)depot.setItem(i,item(raw[i]).copyWithCount(9));
            depot.setItem(6,new ItemStack(Items.NETHER_STAR));
            Industry79.tick(w,center,center,3,false,owner,false);
            h.assertTrue(black.getItem(0).is(R2.item("anti"))&&black.getItem(1).isEmpty(),"ignition input only");
            h.assertTrue(logic.getItem(2).is(R2.item("prism"))&&logic.getItem(1).getCount()==1&&logic.getItem(0).getCount()==1,"logic complete");
            h.assertTrue(star.getItem(0).getCount()==1&&star.getItem(7).isEmpty()&&star.getItem(8).isEmpty()
                &&depot.countItem(R2.item("raw_refraction"))==1,"scanner supply and collection");
            h.assertTrue(ItemStack.matches(proof,kiln.getItem(1))&&kiln.getItem(0).getCount()==1&&kiln.getItem(2).getCount()==1,"authentic direct feed");
            h.assertTrue(well.getItem(0).isEmpty()&&well.getItem(8).isEmpty(),"ignore other and unregistered stores");
            kiln.progress=239;kiln.energy=18000;kiln.line.process(w);
            h.assertTrue(kiln.getItem(8).is(R2.item("anchor"))&&!HollowGate.isAuthentic(w,proof),"consumed exactly once");
            Industry79.remove(w,center);
            depot.setItem(12,item("blank"));well.line.paused=true;
            Industry79.tick(w,center,center,3,false,owner,false);
            h.assertTrue(depot.countItem(R2.item("anchor"))==1&&well.getItem(0).isEmpty(),"collect single batch, skip paused");
            Industry79.remove(w,center);
            for(int i=0;i<45;i++)depot.setItem(i,new ItemStack(Items.STONE,64));
            black.setItem(8,item("gap_shard"));
            Industry79.tick(w,center,center,3,false,owner,false);
            h.assertTrue(black.getItem(8).getCount()==1,"no loss on full warehouse");
        });
    }

    @GameTest(template="va_empty",batch="cityIndustry",timeoutTicks=180)
    public static void localMatter(GameTestHelper h){
        var w=h.getLevel().getServer().getLevel(HollowGate.KEY);
        var p=new BlockPos(8184,177,8184);
        var owner=UUID.randomUUID();
        var star=put(w,p,"spectrum",owner);
        var kiln=put(w,p.above(10),"anneal",owner);
        var depot=put(w,p.west(5),"depot",owner);
        var outside=put(h.getLevel(),h.absolutePos(new BlockPos(2,2,2)),"depot",owner);
        var matter=RelicTests.receipt(w,owner);
        var proof=matter.copy();star.setItem(7,matter);
        h.assertTrue(!MachineBoundary.mayHaul(matter)&&!MachineBoundary.mayHaul(matter,h.getLevel(),w),"deny unknown or inbound");
        h.assertTrue(FactoryIO.move(w,star,outside,3,false)==0&&outside.isEmpty()&&ItemStack.matches(star.getItem(7),proof),"deny outbound");
        h.assertTrue(FactoryIO.move(w,star,depot,3,false)==1&&FactoryIO.move(w,depot,kiln,2,false)==1
            &&ItemStack.matches(kiln.getItem(1),proof)&&star.isEmpty()&&depot.isEmpty(),"permit local receipt");
        star.setItem(7,item("terminal_spatial_matter"));
        h.assertTrue(FactoryIO.move(w,star,depot,3,false)==0,"invalid serial");
        star.setItem(8,item("real"));
        h.assertTrue(FactoryIO.move(w,star,outside,2,false)==1&&outside.countItem(R2.item("real"))==1,"normal exports");
        star.setItem(7,kiln.removeItem(1,1));
        star.line.ports[Direction.SOUTH.ordinal()]=3;
        var hook=Anchor.create(w,new Surface(p,Direction.SOUTH),owner,Rules.Roll.RANDOM);
        var manager=ApertureManager.get(w);
        manager.add(hook);
        var remote=Anchor.create(h.getLevel(),new Surface(outside.getBlockPos(),Direction.SOUTH),owner,Rules.Roll.RANDOM);
        var dest=Anchor.create(w,new Surface(depot.getBlockPos(),Direction.SOUTH),owner,Rules.Roll.RANDOM);
        var overworld=ApertureManager.get(h.getLevel());
        manager.add(dest);overworld.add(remote);
        try{
            h.assertTrue(ProjectionClaims.blockedForCity(w,p.south()),"city respects mounted face");
            var a=new FactoryLink.End(w,hook);
            var b=new FactoryLink.End(h.getLevel(),remote);
            var c=new FactoryLink.End(w,dest);
            FactoryLink.set(a,b,2,true);FactoryLink.set(b,a,2,false);
            h.assertTrue(FactoryLink.other(w,hook)!=null&&FactoryLink.compatible(a,b,2),"live cross-world channel");
            FactoryLink.transfer(w,hook);
            h.assertTrue(ItemStack.matches(proof,star.getItem(7))&&outside.countItem(proof.getItem())==0,"industrial export blocked");
            FactoryLink.set(b,null,0,false);
            FactoryLink.set(a,c,2,true);FactoryLink.set(c,a,2,false);
            FactoryLink.transfer(w,hook);
            h.assertTrue(star.isEmpty()&&ItemStack.matches(proof,depot.getItem(0)),"local industrial channel");
        }finally{manager.detach(hook);manager.detach(dest);overworld.detach(remote);}
        h.succeed();
    }
}
