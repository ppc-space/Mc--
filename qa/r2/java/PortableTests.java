package dev.voidaperture;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class PortableTests {
    private static final BlockPos LEFT=new BlockPos(1,2,3), RIGHT=new BlockPos(5,2,3);
    private static R2Device device(GameTestHelper h,BlockPos p,String id){
        h.setBlock(p,Block.byItem(R2.item(id)));
        var d=(R2Device)h.getBlockEntity(p);
        d.formed=true;
        return d;
    }
    private static Anchor mount(GameTestHelper h,BlockPos p,Direction side,UUID owner){
        var w=h.getLevel();
        var a=Anchor.create(w,new Surface(h.absolutePos(p),side),owner,Rules.Roll.RANDOM);
        ApertureManager.get(w).add(a);
        h.assertTrue(a.valid(w),"mountable "+p+" "+side);
        return a;
    }
    private static void face(GameTestHelper h,FakePlayer user,R2Device d,Direction side,int mode){
        var pos=d.getBlockPos();
        user.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        var menu=new FactoryMenu(1,user.getInventory(),d);
        user.containerMenu=menu;
        h.assertTrue(menu.clickMenuButton(user,FactoryMenu.portChoice(side.ordinal(),mode)),"set machine face");
        user.containerMenu=user.inventoryMenu;
    }

    @GameTest(template="va_empty",timeoutTicks=80)
    public static void pairThenOpenFaces(GameTestHelper h){
        var w=h.getLevel();var data=ApertureManager.get(w);
        var user=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"PortableTest"));
        var src=device(h,LEFT,"energy02");
        var dst=device(h,RIGHT,"well");
        for(var f:Direction.Plane.HORIZONTAL)h.setBlock(RIGHT.relative(f),R2.IRON.get());
        src.line.owner=dst.line.owner=user.getUUID();
        src.setItem(8,new ItemStack(R2.item("blank"),11));
        src.line.keep=4;
        face(h,user,src,Direction.EAST,6);
        face(h,user,dst,Direction.WEST,6);
        var a=mount(h,LEFT,Direction.EAST,user.getUUID());
        var b=mount(h,RIGHT.west(),Direction.WEST,user.getUUID());
        Controls.execute(user,a,"link");
        Controls.execute(user,b,"link");
        h.assertTrue(data.peer(a)==b&&a.source&&a.channel==0,"normal pair with closed faces");
        face(h,user,src,Direction.EAST,2);
        Freight.tick(w,data,a);
        h.assertTrue(src.getItem(8).getCount()==11&&b.buffer.isEmpty(),"closed receiver leaves output at source");
        face(h,user,dst,Direction.WEST,1);
        h.assertTrue(Freight.automatic(w,a,b,true)==7&&dst.isEmpty(),"probe through frame is read only");
        // No more transfer calls. The server's normal level tick must discover the change.
        h.runAfterDelay(25,()->{
            try{
                h.assertTrue(src.getItem(8).getCount()==4&&dst.getItem(0).getCount()==7,"automatic delivery on next pulse");
                h.assertTrue(a.buffer.isEmpty()&&b.buffer.isEmpty()&&a.delivered==7&&b.delivered==7,"direct transfer and counters");
            }finally{data.detach(a);data.detach(b);}
            h.succeed();
        });
    }

    @GameTest(template="va_empty")
    public static void automaticFacesAndLimits(GameTestHelper h){
        var w=h.getLevel();var data=ApertureManager.get(w);var owner=UUID.randomUUID();
        var src=device(h,LEFT,"energy02");var dst=device(h,RIGHT,"energy02");
        var a=mount(h,LEFT,Direction.WEST,owner);var b=mount(h,RIGHT,Direction.NORTH,owner);
        data.connect(a,b);
        try{
            src.setItem(8,new ItemStack(Items.GLASS,19));
            src.setItem(7,new ItemStack(Items.DIRT,12));
            Freight.tick(w,data,a);
            h.assertTrue(src.getItem(8).getCount()==11&&dst.getItem(0).getCount()==8,"resolved automatic faces transfer eight");
            b.paused=true;Freight.tick(w,data,a);b.paused=false;
            dst.line.paused=true;Freight.tick(w,data,a);dst.line.paused=false;
            src.line.paused=true;Freight.tick(w,data,a);src.line.paused=false;
            dst.line.locks[0]=new ItemStack(Items.GLASS);Freight.tick(w,data,a);dst.line.locks[0]=ItemStack.EMPTY;
            src.line.rule=new ItemStack(Items.DIAMOND);Freight.tick(w,data,a);src.line.rule=ItemStack.EMPTY;
            src.line.filter=2;Freight.tick(w,data,a);src.line.filter=0;
            src.line.ports[Direction.WEST.ordinal()]=3;Freight.tick(w,data,a);
            h.assertTrue(src.getItem(8).getCount()==11&&dst.getItem(0).getCount()==8&&src.getItem(7).getCount()==12,
                "pause, reservation, filters and incompatible byproduct stop extraction");
            src.setItem(7,new ItemStack(Items.GLASS,9));
            dst.setItem(0,new ItemStack(Items.GLASS,62));
            Freight.tick(w,data,a);Freight.tick(w,data,a);
            h.assertTrue(dst.getItem(0).getCount()==64&&src.getItem(7).getCount()==7&&src.getItem(8).getCount()==11,
                "only two fit, no overflow to receiver buffer");
            dst.setItem(0,ItemStack.EMPTY);
            src.line.ports[Direction.WEST.ordinal()]=6;Freight.tick(w,data,a);
            h.assertTrue(dst.isEmpty()&&b.buffer.isEmpty(),"closing output stops the pair");
            src.line.ports[Direction.WEST.ordinal()]=3;Freight.tick(w,data,a);
            h.assertTrue(dst.getItem(0).getCount()==7&&src.getItem(7).isEmpty(),"reopening resumes without relinking");
        }finally{data.detach(a);data.detach(b);}
        h.succeed();
    }

    @GameTest(template="va_empty")
    public static void storageAndIndustrialLink(GameTestHelper h){
        var w=h.getLevel();var data=ApertureManager.get(w);
        var user=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"StorageTest"));
        var d=device(h,RIGHT,"energy02");d.line.owner=user.getUUID();
        h.setBlock(LEFT,Blocks.BARREL);
        var box=(Container)h.getBlockEntity(LEFT);
        box.setItem(0,new ItemStack(Items.DIRT,9));box.setItem(1,new ItemStack(Items.GLASS,17));
        var a=mount(h,LEFT,Direction.UP,user.getUUID());var b=mount(h,RIGHT,Direction.UP,user.getUUID());
        try{
            data.connect(a,b);
            face(h,user,d,Direction.UP,1);Freight.tick(w,data,a);
            h.assertTrue(box.getItem(0).getCount()==9&&box.getItem(1).getCount()==9&&d.getItem(0).getCount()==8,"select matching input from barrel");
            data.disconnect(a,false);data.connect(b,a);
            d.setItem(8,new ItemStack(R2.item("blank"),3));
            face(h,user,d,Direction.UP,2);Freight.tick(w,data,b);
            h.assertTrue(d.getItem(8).isEmpty()&&box.getItem(2).getCount()==3,"send machine output to barrel");
            data.disconnect(b,false);
            face(h,user,d,Direction.UP,6);
            FactoryLink.edit(user,a,11);FactoryLink.edit(user,b,13);FactoryLink.edit(user,b,14);
            h.assertTrue(a.channel==2&&b.channel==2,"industrial pair can be completed before setting input");
            Freight.tick(w,data,a);
            h.assertTrue(box.getItem(1).getCount()==9,"industrial pair waits for matching face");
            face(h,user,d,Direction.UP,1);Freight.tick(w,data,a);
            h.assertTrue(d.getItem(0).getCount()==12&&box.getItem(1).getCount()==5&&b.delivered==4,"industrial route resumes at its normal rate");
        }finally{data.detach(a);data.detach(b);}
        h.succeed();
    }

    @GameTest(template="va_empty")
    public static void buffersAndExpress(GameTestHelper h){
        var w=h.getLevel();var data=ApertureManager.get(w);var owner=UUID.randomUUID();
        var d=device(h,LEFT,"energy02");
        h.setBlock(RIGHT,Blocks.STONE);
        var a=mount(h,LEFT,Direction.UP,owner);var b=mount(h,RIGHT,Direction.UP,owner);
        data.connect(a,b);
        try{
            a.buffer.setItem(0,new ItemStack(Items.GLASS,3));
            d.line.ports[Direction.UP.ordinal()]=2;
            d.setItem(8,new ItemStack(Items.GLASS,40));
            Freight.tick(w,data,a);
            h.assertTrue(Freight.quantity(b.buffer)==3&&d.getItem(8).getCount()==40,"manual cargo keeps priority");
            h.setBlock(LEFT.below(),ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("void_aperture:fold_energy_pedestal")));
            var bank=(FoldEnergy.Bank)h.getBlockEntity(LEFT.below());
            bank.owner=owner;bank.balance.accept(8);
            MachineLink.configure(data,a,b,SupplyMode.EXPRESS);
            d.line.paused=true;Freight.tick(w,data,a);
            h.assertTrue(bank.balance.amount()==8,"blocked express route is free");
            d.line.paused=false;Freight.tick(w,data,a);
            h.assertTrue(bank.balance.amount()==4&&d.getItem(8).getCount()==8&&Freight.quantity(b.buffer)==35,"charge once for 32 items");
            data.disconnect(a,false);data.connect(b,a);
            d.line.ports[Direction.UP.ordinal()]=1;Freight.tick(w,data,b);
            h.assertTrue(d.getItem(0).getCount()==8&&a.buffer.isEmpty()&&Freight.quantity(b.buffer)==27,"ordinary sender feeds an input face");
            b.buffer.clearContent();
        }finally{data.detach(a);data.detach(b);}
        h.succeed();
    }
}
