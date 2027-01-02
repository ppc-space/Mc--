package dev.voidaperture;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class R2Tests {
 static void assemble(GameTestHelper h,BlockPos pos){
    var d=(R2Device)h.getBlockEntity(pos);
    for(var c:d.frame().facing(d.frameFace()))if(c.part()!=FactoryPlan.Part.CORE)
        h.setBlock(pos.offset(c.offset()),c.part().block(d.id()));
    h.assertTrue(d.structure(h.getLevel()),d.id()+" failed to form");
 }
 @GameTest(template="va_empty",timeoutTicks=160)
 public static void lightfold(GameTestHelper h){
    var w=h.getLevel();
    var a=new BlockPos(2,2,2);var b=a.east();var box=a.south(3);
    h.setBlock(a,Block.byItem(R2.item("harvester")));
    h.setBlock(b,Block.byItem(R2.item("energy01")));
    h.setBlock(a.west(),Blocks.GLOWSTONE);
    h.setBlock(box,Block.byItem(R2.item("modified_case")));
    var c=(R2Device)h.getBlockEntity(box);
    h.assertTrue(c.getContainerSize()==45,"45 slots");
    c.setItem(44,new ItemStack(R2.item("latitude"),4));
    var saved=c.saveWithoutMetadata();c.clearContent();c.load(saved);
    h.assertTrue(c.getItem(44).getCount()==4,"container save");
    h.assertTrue(w.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse("void_aperture:r2_aperture")).isPresent(),"smithing recipe");
    h.assertTrue(w.getServer().getLevel(dev.voidaperture.hollow.HollowGate.KEY)!=null,"dimension");
    h.runAfterDelay(20,()->{
       var bank=(R2Device)h.getBlockEntity(b);
       int n=bank.saveWithoutMetadata().getInt("LE");
       h.assertTrue(n>0&&n%20==0,"harvester milli LE "+n);
       h.setBlock(a.west(),Blocks.AIR);
       h.runAfterDelay(6,()->{
         h.assertTrue(bank.saveWithoutMetadata().getInt("LE")==n,"must stop in dark");h.succeed();
       });
    });
 }
 @GameTest(template="va_empty",timeoutTicks=160)
 public static void fuel(GameTestHelper h){
    var a=new BlockPos(2,2,2);var b=a.east();
    h.setBlock(a,Block.byItem(R2.item("energy00")));h.setBlock(b,Block.byItem(R2.item("energy02")));
    var g=(R2Device)h.getBlockEntity(a);var m=(R2Device)h.getBlockEntity(b);
    g.setItem(0,new ItemStack(Items.COAL));m.setItem(0,new ItemStack(Items.GLASS));
    h.runAfterDelay(60,()->{
        var data=m.saveWithoutMetadata();h.assertTrue(data.getInt("Work")==50,"one coal should fund 50 ticks "+data);
        h.assertTrue(g.isEmpty(),"one coal consumed");
        g.setItem(0,new ItemStack(Items.STICK));
        h.runAfterDelay(6,()->{
            h.assertTrue(g.getItem(0).is(Items.STICK),"short fuel rejected");
            h.assertTrue(m.saveWithoutMetadata().getInt("Work")==50,"progress retained");h.succeed();
        });
    });
 }

 @GameTest(template="va_empty",timeoutTicks=230)
 public static void grow(GameTestHelper h){
    var a=new BlockPos(3,3,3);
    h.setBlock(a,Block.byItem(R2.item("grow")));
    assemble(h,a);
    h.setBlock(a.below(),Block.byItem(R2.item("energy10")));
    var gen=(R2Device)h.getBlockEntity(a.below());var device=(R2Device)h.getBlockEntity(a);
    gen.setItem(0,new ItemStack(Items.COAL_BLOCK,20));device.setItem(0,new ItemStack(R2.item("raw_refraction")));
    h.runAfterDelay(140,()->{
        h.assertTrue(device.getItem(7).is(R2.item("carrier")),"carrier");
        h.assertTrue(device.getItem(8).is(R2.item("slice")),"slice");
        h.assertTrue(device.getItem(0).isEmpty(),"input consumed");
        h.succeed();
    });
 }
 @GameTest(template="va_empty",timeoutTicks=180)
 public static void registers(GameTestHelper h){
    var w=h.getLevel();
    for(int i=0;i<4;i++)for(int j=0;j<3;j++){
        var a=new BlockPos(i+1,2,j+1);h.setBlock(a,Block.byItem(R2.item("energy"+i+j)));
        var device=(R2Device)h.getBlockEntity(a);
        int[] caps={1000,7500,20000,64000};
        if(j==1)h.assertTrue(device.capacity()==caps[i]*1000,"battery capacity");
        if(j==0)h.assertTrue(device.capacity()==R2Device.CAP[i],"generator capacity");
    }
    var saved=new R2Grid.Store();var r=new R2Grid.Record();r.cells[4095]=23;r.changes=36;saved.maps.put(8L,r);
    var copy=R2Grid.Store.load(saved.save(new net.minecraft.nbt.CompoundTag()));
    h.assertTrue(copy.maps.get(8L).cells[4095]==23&&copy.maps.get(8L).changes==36,"grid persistence");
    h.assertTrue(R2Grid.PALETTE.size()>500,"vanilla palette");
    var dim=w.getServer().getLevel(dev.voidaperture.hollow.HollowGate.KEY);
    var pos=new BlockPos(8,65,13);
    h.assertTrue(dim.getBlockState(pos).is(Block.byItem(Items.AIR))==false,"landing island");
    h.assertTrue(dim.getBlockState(pos).getBlock().getDescriptionId().endsWith("hollow_exit"),"return monument");
    var first=new BlockPos(32,65,-24);
    var relic=dim.getBlockState(first);
    h.assertTrue(relic.getBlock().getDescriptionId().endsWith("hollow_relic"),"guaranteed relic");
    h.assertTrue(relic.getDestroySpeed(dim,first)<0,"shared relic must survive");
    var found=dev.voidaperture.hollow.ShardGenerator.nearest(dim,first,java.util.UUID.randomUUID());
    h.assertTrue(first.equals(found),"guide points to guaranteed relic");
    h.setBlock(new BlockPos(6,3,5),R2.SEEK.get());
    h.assertTrue(h.getBlockEntity(new BlockPos(6,3,5)) instanceof R2.MapEntity,"seeker");
    h.succeed();
 }

 @GameTest(template="va_empty",timeoutTicks=100)
 public static void forgeRecipe(GameTestHelper h){
    var w=h.getLevel();
    var manager=w.getRecipeManager();
    var inputs=new net.minecraft.world.SimpleContainer(new ItemStack(R2.item("latitude")),new ItemStack(R2.item("modified_case")),new ItemStack(R2.item("virtual")));
    var smith=manager.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMITHING,inputs,w).orElseThrow();
    var item=smith.assemble(inputs,w.registryAccess());
    h.assertTrue(item.is(VoidAperture.PORTABLE.get())&&item.getCount()==4,"four apertures");
    h.assertTrue(manager.byKey(net.minecraft.resources.ResourceLocation.parse("void_aperture:wormhole_upgrade")).isEmpty(),"legacy wormhole disabled");
    h.assertTrue(R2.item("iron1").getMaxDamage(new ItemStack(R2.item("iron1")))>250,"pick durability");
    h.assertTrue(new ItemStack(R2.item("rift_iron_ore")).is(net.minecraftforge.common.Tags.Items.ORES),"ore tags");
    h.succeed();
 }

 @GameTest(template="va_empty",batch="absorption",timeoutTicks=120)
 public static void isolation(GameTestHelper h){
    var w=h.getLevel();var p=new BlockPos(3,3,3);
    h.setBlock(p,Block.byItem(R2.item("abyss")));
    assemble(h,p);
    h.setBlock(p.below(),Block.byItem(R2.item("energy20")));
    var g=(R2Device)h.getBlockEntity(p.below());g.setItem(0,new ItemStack(Items.COAL_BLOCK,64));
    var black=(R2Device)h.getBlockEntity(p);black.setItem(0,new ItemStack(R2.item("anti")));
    var q=p.east(2);h.setBlock(q,Block.byItem(R2.item("energy02")));
    var target=(R2Device)h.getBlockEntity(q);target.setItem(0,new ItemStack(Items.GLASS,8));
    var box=p.west(2);h.setBlock(box,Block.byItem(R2.item("modified_case")));
    var chest=(R2Device)h.getBlockEntity(box);chest.setItem(0,new ItemStack(Items.GLASS,8));
    h.runAfterDelay(23,()->{
        h.assertTrue(target.getItem(0).getCount()==8,"default isolation");
        black.setItem(1,new ItemStack(Items.NETHER_STAR));
        black.line.absorbing=true;
        h.assertTrue(!target.line.donate,"donation defaults off");
        target.line.donate=true;
        h.runAfterDelay(24,()->{
            black.setItem(1,ItemStack.EMPTY);
            h.assertTrue(target.getItem(0).getCount()<8,"opt in absorption");
            h.assertTrue(chest.getItem(0).getCount()==8,"storage untouched");
            black.line.protect=false;
            h.assertTrue(black.getItem(7).is(R2.item("gap_shard")),"assimilation output");
            h.succeed();
        });
    });
 }

 @GameTest(template="va_empty",timeoutTicks=120)
 public static void batches(GameTestHelper h){
    var pos=new BlockPos(3,2,3);h.setBlock(pos,Block.byItem(R2.item("energy32")));
    var d=(R2Device)h.getBlockEntity(pos);d.setItem(0,new ItemStack(Items.GLASS,19));
    var w=h.getLevel();
    for(int i=0;i<20;i++){d.energy=18000;d.work(w);}
    var state=d.saveWithoutMetadata();d.load(state);
    d.work(w);h.assertTrue(d.progress==20&&d.line.locked(0),"power loss + reload");
    d.setItem(8,new ItemStack(R2.item("blank"),47));d.energy=18000;d.work(w);
    h.assertTrue(d.energy==18000&&d.progress==20,"reject partial batch");
    d.setItem(8,ItemStack.EMPTY);
    for(int i=0;i<30;i++){d.energy=18000;d.work(w);}
    h.assertTrue(d.getItem(8).getCount()==18&&d.line.done&&d.line.duration()==3,"18 output + tail");
    h.succeed();
 }
 @GameTest(template="va_empty",timeoutTicks=100)
 public static void transport(GameTestHelper h){
    var p=new BlockPos(2,2,3);h.setBlock(p,Block.byItem(R2.item("energy02")));
    h.setBlock(p.east(),Blocks.BARREL);
    var d=(R2Device)h.getBlockEntity(p);
    var c=(net.minecraft.world.level.block.entity.BarrelBlockEntity)h.getBlockEntity(p.east());
    d.setItem(8,new ItemStack(R2.item("blank"),8));d.line.keep=5;d.formed=true;
    d.line.rule=new ItemStack(Items.DIAMOND);
    h.assertTrue(FactoryIO.move(h.getLevel(),d,c,2,false)==0,"item filter");
    d.line.rule=ItemStack.EMPTY;
    h.assertTrue(FactoryIO.move(h.getLevel(),d,c,2,true)==3&&c.isEmpty(),"dry run");
    FactoryIO.move(h.getLevel(),d,c,2,false);FactoryIO.move(h.getLevel(),d,c,2,false);
    h.assertTrue(c.getItem(0).getCount()==3&&d.getItem(8).getCount()==5,"conservation");
    h.succeed();
 }
 @GameTest(template="va_empty",timeoutTicks=120)
 public static void beam(GameTestHelper h){
    var p=new BlockPos(2,2,3);var q=p.east(4);
    h.setBlock(p,Block.byItem(R2.item("spectrum")));h.setBlock(q,Block.byItem(R2.item("well")));
    assemble(h,p);assemble(h,q);
    var star=(R2Device)h.getBlockEntity(p);var well=(R2Device)h.getBlockEntity(q);
    well.line.front=net.minecraft.core.Direction.NORTH;well.formed=true;well.energy=40;
    var w=h.getLevel();h.setBlock(p.east(2),Blocks.STONE);
    h.assertTrue(!star.line.signal(w,true)&&well.energy==40,"blocked");
    h.setBlock(p.east(2),Blocks.GLASS);
    h.assertTrue(star.line.signal(w,true)&&well.energy==20,"transparent");
    h.succeed();
 }
 @GameTest(template="va_empty",timeoutTicks=60)
 public static void shield(GameTestHelper h){
    var p=new BlockPos(3,2,3);h.setBlock(p,Block.byItem(R2.item("abyss")));
    var d=(R2Device)h.getBlockEntity(p);d.energy=4800000;d.setItem(0,new ItemStack(R2.item("anti")));
    for(int i=0;i<200;i++)d.work(h.getLevel());
    h.assertTrue(d.line.ignited&&d.energy==1200000,"ignition");
    d.line.maintain();h.assertTrue(d.energy==1200000,"no maintenance outside the Hollow");
    d.load(d.saveWithoutMetadata());h.assertTrue(d.line.ignited,"preserved");
    h.succeed();
 }

 @GameTest(template="va_empty",timeoutTicks=160)
 public static void interdimensional(GameTestHelper h){
    var w=h.getLevel();var target=w.getServer().getLevel(dev.voidaperture.hollow.HollowGate.KEY);
    var depot=new BlockPos(3,3,3);
    h.setBlock(depot,Block.byItem(R2.item("energy01")));
    var origin=(R2Device)h.getBlockEntity(depot);
    var q=new BlockPos(72,162,72);target.getChunkAt(q);
    var old=target.getBlockState(q);
    h.assertTrue(old.isAir(),"test position must be empty");
    target.setBlockAndUpdate(q,Block.byItem(R2.item("energy02")).defaultBlockState());
    var dst=(R2Device)target.getBlockEntity(q);
    var side=net.minecraft.core.Direction.NORTH;var owner=java.util.UUID.randomUUID();
    var a=Anchor.create(w,new Surface(origin.getBlockPos(),side),owner,Rules.Roll.RANDOM);
    var b=Anchor.create(target,new Surface(q,side),owner,Rules.Roll.RANDOM);
    var m=ApertureManager.get(w);var n=ApertureManager.get(target);
    m.add(a);n.add(b);
    try{
        var first=new FactoryLink.End(w,a);var second=new FactoryLink.End(target,b);
        h.assertTrue(FactoryLink.compatible(first,second,1)&&b.valid(target),"hollow endpoint");
        FactoryLink.set(first,second,1,true);FactoryLink.set(second,first,1,false);
        h.assertTrue(Anchor.read(a.save()).remote.equals(b.id),"persist remote");
        origin.energy=20000;origin.share(w);
        h.assertTrue(origin.energy==0&&dst.energy==20000,"milli LE conservation");
        b.paused=true;origin.energy=9000;origin.share(w);
        h.assertTrue(origin.energy==9000&&dst.energy==20000,"pause");
    }finally{m.detach(a);n.detach(b);target.setBlockAndUpdate(q,old);}
    h.succeed();
 }
 @GameTest(template="va_empty",timeoutTicks=80)
 public static void startup(GameTestHelper h){
    var w=h.getLevel();var p=new BlockPos(3,2,3);
    h.assertTrue(w.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse("void_aperture:r2_startup")).isPresent(),"permit");
    h.setBlock(p,Block.byItem(R2.item("polar")));
    var d=(R2Device)h.getBlockEntity(p);
    d.setItem(0,new ItemStack(R2.item("freq")));d.generate(w);
    h.assertTrue(d.energy==8000&&d.burn+d.energy==1600000,"freq total");
    var state=d.saveWithoutMetadata();d.load(state);
    h.assertTrue(d.burn==1592000,"fuel persistence");
    h.succeed();
 }

 @GameTest(template="va_empty",timeoutTicks=100)
 public static void sharedPanel(GameTestHelper h){
    var p=new BlockPos(3,2,3);
    h.setBlock(p,Block.byItem(R2.item("well")));h.setBlock(p.east(2),Block.byItem(R2.item("well")));
    assemble(h,p);assemble(h,p.east(2));
    var a=(R2Device)h.getBlockEntity(p);
    h.assertTrue(FactoryIO.core(h.getLevel(),a.getBlockPos().east())==null,"shared frame rejected");
    h.assertTrue(FactoryIO.core(h.getLevel(),a.getBlockPos().west())==a,"independent frame");
    h.succeed();
 }
 @GameTest(template="va_empty",timeoutTicks=100)
 public static void lockedBatch(GameTestHelper h){
    var p=new BlockPos(2,2,3);h.setBlock(p,Block.byItem(R2.item("grow")));
    var d=(R2Device)h.getBlockEntity(p);d.energy=120000;
    d.setItem(0,new ItemStack(R2.item("raw_refraction")));d.setItem(7,new ItemStack(R2.item("carrier"),64));
    d.work(h.getLevel());h.assertTrue(d.progress==0&&d.energy==120000,"secondary full");
    d.setItem(7,ItemStack.EMPTY);d.work(h.getLevel());d.getItem(0).getOrCreateTag().putBoolean("Changed",true);
    d.work(h.getLevel());h.assertTrue(d.progress==1&&d.energy==118000,"input identity locked");
    h.succeed();
 }

 @GameTest(template="va_empty",batch="remoteShield",timeoutTicks=450)
 public static void remoteShield(GameTestHelper h){
    var w=h.getLevel().getServer().getLevel(dev.voidaperture.hollow.HollowGate.KEY);
    var pos=new BlockPos(2056,100,2056);
    w.getChunkAt(pos);
    w.removeBlock(pos,false);
    w.setBlockAndUpdate(pos,Block.byItem(R2.item("abyss")).defaultBlockState());
    for(var c:FactoryPlan.of("abyss").facing(net.minecraft.core.Direction.SOUTH))if(c.part()!=FactoryPlan.Part.CORE)
        w.setBlockAndUpdate(pos.offset(c.offset()),c.part().block("abyss").defaultBlockState());
    var d=(R2Device)w.getBlockEntity(pos);
    d.line.ignited=true;d.energy=19000000;d.setChanged();
    d.line.maintain();h.assertTrue(d.energy==18998000,"Hollow maintenance costs 2 LE");
    Production.sustain(d);
    for(int i=20;i<=320;i+=20)h.runAfterDelay(i,()->Production.sustain(d));
    h.runAfterDelay(330,()->{
        h.assertTrue(w.isPositionEntityTicking(pos)&&d.energy<18500000&&d.energy>=18300000,"remote protection must keep ticking "+d.energy);
        h.assertTrue(Production.protection(h.getLevel())==d,"remote protection available "+Production.protection(h.getLevel())+" active="+R2Device.ACTIVE.size());
        d.line.protect=false;
    });
    h.runAfterDelay(417,()->{
        h.assertTrue(!w.isPositionEntityTicking(pos),"temporary ticket expired");
        h.succeed();
    });
 }
}
