package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.*;
import net.minecraftforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class WorkshopTests {
    @GameTest(template="va_empty",batch="workshop",timeoutTicks=200)
    public static void allLayouts(GameTestHelper h){
        var w=h.getLevel();
        var core=h.absolutePos(new BlockPos(3,2,3));
        var p=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"FrameQA"));
        var shapes=new HashSet<Set<BlockPos>>();
        for(var kind:WarpKind.values())if(kind.device!=null){
            var plan=WarpPattern.of(kind);
            WarpLayout.bounds(plan.parts);
            var shape=new HashSet<BlockPos>();
            for(var c:plan.cells)shape.add(c.pos());
            h.assertTrue(shapes.add(shape),"reused shape "+kind);
            int[] stock=new int[16];
            for(int i=0;i<16;i++){
                stock[i]=kind.required(i);
                if(stock[i]==0)continue;
                var item=WarpMenu.item(kind,i);
                h.assertTrue(stock[i]==plan.cells.stream().filter(c->c.block().asItem()==item).count(),"bill "+kind+" "+i);
            }
            var order=WarpOrder.fresh(p.getUUID(),kind).submit(stock);
            h.assertTrue(order.ready()&&order.deploy().recover().ready(),"order "+kind);
            for(int turn=0;turn<4;turn++){
                var cells=plan.pieces(core,turn);
                for(var c:cells)w.setBlock(c.at(),c.state(),2);
                h.assertTrue(WarpMachines.form(w,core,p,kind),"formation "+kind+" "+turn);
                for(int i=1;i<cells.size();i++){
                    var c=cells.get(i);
                    w.setBlock(c.at(),Blocks.AIR.defaultBlockState(),2);
                    h.assertTrue(!WarpMachines.form(w,core,p,kind),"missing part "+kind+" "+i);
                    w.setBlock(c.at(),c.state(),2);
                }
                h.assertTrue(WarpMachines.form(w,core,p,kind),"repair "+kind);
                for(var c:cells)w.setBlock(c.at(),Blocks.AIR.defaultBlockState(),2);
            }
        }
        h.assertTrue(shapes.size()==10,"all ten devices");
        h.succeed();
    }

    @GameTest(template="va_empty",batch="hollowMaterials")
    public static void localOrders(GameTestHelper h){
        var w=h.getLevel().getServer().getLevel(dev.voidaperture.hollow.HollowGate.KEY);
        var p=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"LocalWorkshop"));
        var inv=p.getInventory();
        for(var k:WarpKind.values())if(k.plan!=null){
            for(int i=0;i<16;i++)if(k.required(i)>0)
                inv.setItem(i,new net.minecraft.world.item.ItemStack(WarpMenu.item(k,i),k.required(i)));
            h.assertTrue(!HollowAssembly.pay(p,k,true)&&inv.getItem(0).getCount()==1,"missing beacon "+k);
            inv.setItem(16,new net.minecraft.world.item.ItemStack(R2.item("signal")));
            h.assertTrue(HollowAssembly.pay(p,k,false)&&inv.getItem(0).getCount()==1,"simulate "+k);
            h.assertTrue(HollowAssembly.pay(p,k,true)&&inv.isEmpty(),"commit "+k);
        }
        h.succeed();
    }

    @GameTest(template="va_empty",batch="migration")
    public static void legacyCross(GameTestHelper h){
        var w=h.getLevel();var core=h.absolutePos(new BlockPos(3,2,3));
        var p=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"FrameLegacy"));
        var kind=WarpKind.WELL;
        var cells=WarpPattern.of(kind).pieces(core,0);
        w.setBlock(core,cells.get(0).state(),2);
        var positions=new long[5];positions[0]=core.asLong();
        int i=1;
        for(var side:Direction.Plane.HORIZONTAL){
            var at=core.relative(side);
            positions[i++]=at.asLong();
            w.setBlock(at,cells.get(1).state(),2);
        }
        h.assertTrue(!WarpMachines.form(w,core,p,kind),"new machine must reject old cross");
        var d=w.getBlockEntity(core);
        var tag=d.saveWithoutMetadata();tag.remove("WorkshopFrame");d.load(tag);
        h.assertTrue(WarpMachines.form(w,core,p,kind),"old machine still works");
        d.load(d.saveWithoutMetadata());
        h.assertTrue(WarpMachines.form(w,core,p,kind),"old machine survives save");
        var book=new WarpBook();var station=core.north(3);
        var e=book.account(station,p.getUUID(),kind,0);
        e.core=core;e.positions=positions;e.printer=UUID.randomUUID();
        e.order=new WarpOrder(p.getUUID(),UUID.randomUUID(),WarpOrder.Stage.DEPLOYED,new int[16],kind);
        book.record(station,e);
        var reloaded=WarpBook.load(book.save(new CompoundTag()));
        h.assertTrue(reloaded.at(core)!=null&&reloaded.at(core).oldFactory()&&reloaded.member(core.north())==reloaded.at(core),"old positions");
        h.succeed();
    }
}
