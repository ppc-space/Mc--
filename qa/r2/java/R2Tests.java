package dev.voidaperture;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class R2Tests {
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
    h.runAfterDelay(12,()->{
        var data=m.saveWithoutMetadata();h.assertTrue(data.getInt("Work")==2,"1600 fuel should fund two ticks "+data);
        h.assertTrue(g.isEmpty(),"one coal consumed");
        g.setItem(0,new ItemStack(Items.STICK));
        h.runAfterDelay(6,()->{
            h.assertTrue(g.getItem(0).is(Items.STICK),"short fuel rejected");
            h.assertTrue(m.saveWithoutMetadata().getInt("Work")==2,"progress retained");h.succeed();
        });
    });
 }

 @GameTest(template="va_empty",timeoutTicks=230)
 public static void grow(GameTestHelper h){
    var a=new BlockPos(3,3,3);
    h.setBlock(a,Block.byItem(R2.item("grow")));
    for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)h.setBlock(a.relative(side),R2.IRON.get());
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
    for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)h.setBlock(p.relative(side),R2.IRON.get());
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
        h.runAfterDelay(24,()->{
            black.setItem(1,ItemStack.EMPTY);
            h.assertTrue(target.getItem(0).getCount()<8,"opt in absorption");
            h.assertTrue(chest.getItem(0).getCount()==8,"storage untouched");
            h.assertTrue(black.getItem(7).is(R2.item("gap_shard")),"assimilation output");
            h.succeed();
        });
    });
 }
}
