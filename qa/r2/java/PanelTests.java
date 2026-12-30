package dev.voidaperture;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import static dev.voidaperture.WarehouseBlocks.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class PanelTests {
    @GameTest(template="va_empty")
    public static void directPortChoice(GameTestHelper h){
        var pos=new BlockPos(2,2,2);
        h.setBlock(pos,Block.byItem(R2.item("energy02")));
        var device=(R2Device)h.getBlockEntity(pos);
        var user=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PanelTest"));
        var at=device.getBlockPos();
        user.setPos(at.getX()+.5,at.getY()+1,at.getZ()+.5);
        device.line.owner=user.getUUID();
        var menu=new FactoryMenu(1,user.getInventory(),device);
        user.containerMenu=menu;
        int[] expected=new int[6];
        for(int side=0;side<6;side++)for(int mode=6;mode>=0;mode--){
            int action=FactoryMenu.portChoice(side,mode);
            h.assertTrue(menu.clickMenuButton(user,action),"server accepts direct choice "+action);
            expected[side]=mode;
            h.assertTrue(java.util.Arrays.equals(expected,device.line.ports),"only chosen side changes");
        }
        int close=FactoryMenu.portChoice(0,6);
        h.assertTrue(!menu.clickMenuButton(user,FactoryMenu.portChoice(6,0)),"reject out of range");
        menu.setCarried(new ItemStack(Items.STONE));
        h.assertTrue(!menu.clickMenuButton(user,close),"reject carried stack");
        menu.setCarried(ItemStack.EMPTY);
        user.containerMenu=user.inventoryMenu;
        h.assertTrue(!menu.clickMenuButton(user,close)&&device.line.ports[0]==0,"reject closed menu");
        h.succeed();
    }

    private static FakePlayer viewer(GameTestHelper h,BlockPos at){
        var user=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PanelViewer"));
        user.setPos(at.getX()+.5,at.getY()+1,at.getZ()+.5);
        return user;
    }
    @GameTest(template="va_empty",batch="panelWarehouse")
    public static void warehouseFormAndBind(GameTestHelper h){
        var w=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,2));
        var user=viewer(h,at);
        var data=ApertureManager.get(w);
        var shape=new Warehouse.Station(at,Direction.NORTH,user.getUUID());
        for(var pos:shape.cells)w.setBlockAndUpdate(pos,pos.equals(at)?CONTROL.get().defaultBlockState().setValue(FACING,shape.front):
            (pos.equals(shape.input)||pos.equals(shape.output)?PORT:FRAME).get().defaultBlockState());
        data.warehouse.placed(w,at,shape.front,user.getUUID());
        var a=Anchor.create(w,shape.back,user.getUUID(),Rules.Roll.RANDOM);
        var other=at.south(3);
        w.setBlockAndUpdate(other,Blocks.STONE.defaultBlockState());
        var b=Anchor.create(w,new Surface(other,Direction.UP),user.getUUID(),Rules.Roll.RANDOM);
        data.add(a);data.add(b);data.connect(a,b);
        var menu=new WarehouseMenu(1,user.getInventory(),w,at);
        user.containerMenu=menu;
        int op=WarehouseMenu.FORM_BIND;
        h.assertTrue(menu.suggests(op),"paired and ready "+menu.status());
        h.assertTrue(menu.clickMenuButton(user,op),"warehouse combined action");
        h.assertTrue(menu.has(WarehouseMenu.FORMED|WarehouseMenu.BOUND)&&!menu.has(WarehouseMenu.AUTO),"no automatic permission");
        h.assertTrue(!menu.clickMenuButton(user,op),"no repeated binding");
        h.succeed();
    }
    @GameTest(template="va_empty",batch="panelRelay")
    public static void relayFormAndBind(GameTestHelper h){
        var w=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,2));
        var user=viewer(h,at);
        var data=ApertureManager.get(w);
        var shape=new Relay.Station(at,Direction.NORTH,user.getUUID());
        for(var part:shape.plan.parts()){
            var pos=Relay.pos(part.pos());
            w.setBlockAndUpdate(pos,pos.equals(at)?RELAY.get().defaultBlockState().setValue(FACING,shape.front):
                part.port()?PORT.get().defaultBlockState().setValue(FACING,Direction.valueOf(part.face().name())):FRAME.get().defaultBlockState());
        }
        data.relay.placed(w,at,shape.front,user.getUUID());
        var a=Anchor.create(w,shape.back,user.getUUID(),Rules.Roll.RANDOM);
        var other=at.south(3);
        w.setBlockAndUpdate(other,Blocks.STONE.defaultBlockState());
        var b=Anchor.create(w,new Surface(other,Direction.UP),user.getUUID(),Rules.Roll.RANDOM);
        data.add(a);data.add(b);
        Wormholes.create(w,data,a,false);Wormholes.create(w,data,b,false);
        Wormholes.action(user,a,0);Wormholes.action(user,b,0);
        var menu=new RelayMenu(1,user.getInventory(),w,at);
        user.containerMenu=menu;
        int op=RelayMenu.FORM_BIND;
        h.assertTrue(menu.suggests(op),"relay ready "+menu.status());
        h.assertTrue(menu.clickMenuButton(user,op),"relay combined action");
        h.assertTrue(menu.has(RelayMenu.FORMED|RelayMenu.BOUND)&&!menu.has(RelayMenu.AUTO),"relay does not authorize ports");
        h.assertTrue(!menu.clickMenuButton(user,op),"no repeated binding");
        h.succeed();
    }
    @GameTest(template="va_empty",batch="panelWhite")
    public static void whiteSampleStart(GameTestHelper h){
        var w=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,1));
        var user=viewer(h,at);
        var data=Singularity.get(w);
        data.placed(w,at,Direction.NORTH,user);
        var station=data.cores.get(at);
        station.cells.forEach((pos,c)->w.setBlockAndUpdate(pos,switch(c.type()){
            case 'C'->SingularityBlocks.CORE.get().defaultBlockState().setValue(FACING,Direction.NORTH);
            case 'L'->SingularityBlocks.LENS.get().defaultBlockState().setValue(FACING,Singularity.DIR[c.facing()]);
            case 'I','O'->PORT.get().defaultBlockState();
            case 'F'->FRAME.get().defaultBlockState();
            default->Blocks.AIR.defaultBlockState();
        }));
        station.goal=1;
        station.line.elapsed=1;
        h.assertTrue(data.warpForm(w,at,user),"test structure formed");
        var menu=new SingularityMenu(1,user.getInventory(),data,w,station);
        user.containerMenu=menu;
        int op=SingularityMenu.START_SAMPLE;
        user.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.DIAMOND));
        h.assertTrue(!menu.clickMenuButton(user,op)&&menu.phase()==SingularityMenu.IDLE&&user.getOffhandItem().getCount()==1,"invalid sample kept");
        user.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_INGOT,3));
        h.assertTrue(menu.clickMenuButton(user,op)&&menu.phase()==SingularityMenu.PRODUCING,"valid sample starts white production");
        h.assertTrue(!menu.clickMenuButton(user,op)&&user.getOffhandItem().getCount()==2,"consume only one");
        h.succeed();
    }
}
