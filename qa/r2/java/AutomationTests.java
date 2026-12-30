package dev.voidaperture;

import dev.voidaperture.orbit.OrbitForgeWorld;
import dev.voidaperture.orbit.OrbitProduction;
import dev.voidaperture.orbit.OrbitShape;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class AutomationTests {
    @GameTest(template="va_empty")
    public static void factorySidedAutomation(GameTestHelper h) {
        var pos = new BlockPos(3,2,3);
        h.setBlock(pos,Block.byItem(R2.item("energy02")));
        h.setBlock(pos.above(),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        h.setBlock(pos.below(),Blocks.HOPPER.defaultBlockState());
        var world = h.getLevel();
        var machine = (R2Device)h.getBlockEntity(pos);
        var input = (HopperBlockEntity)h.getBlockEntity(pos.above());
        var output = (HopperBlockEntity)h.getBlockEntity(pos.below());
        input.setItem(0,new ItemStack(Items.GLASS,3));

        machine.line.ports[Direction.UP.ordinal()] = 6;
        tickHopper(input);
        h.assertTrue(machine.getItem(0).isEmpty() && input.getItem(0).getCount()==3,"closed face rejects hopper input");
        h.assertTrue(!machine.getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.UP).isPresent(),"closed face advertises no handler");
        h.assertTrue(!machine.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent(),"unsided queries cannot skip port rules");

        machine.line.ports[Direction.UP.ordinal()] = 1;
        var inlet = machine.getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.UP);
        var supply = inlet.resolve().orElseThrow();
        machine.line.paused = true;
        tickHopper(input);
        h.assertTrue(machine.getItem(0).isEmpty() && input.getItem(0).getCount()==3,"paused hopper input is blocked");
        h.assertTrue(supply.isItemValid(0,new ItemStack(Items.GLASS))
            && !supply.insertItem(0,new ItemStack(Items.GLASS),false).isEmpty(),"paused input remembers valid ingredients without accepting them");
        machine.line.paused = false;
        h.assertTrue(!supply.isItemValid(0,new ItemStack(Items.DIRT)) && supply.isItemValid(0,new ItemStack(Items.GLASS)),"input checks recipe");
        h.assertTrue(supply.insertItem(0,new ItemStack(Items.GLASS),true).isEmpty() && machine.getItem(0).isEmpty(),"simulation does not insert");
        machine.line.locks[0] = new ItemStack(Items.GLASS);
        tickHopper(input);
        h.assertTrue(machine.getItem(0).isEmpty() && input.getItem(0).getCount()==3,"reserved ingredient slot rejects input");
        machine.line.locks[0] = ItemStack.EMPTY;
        tickHopper(input);
        h.assertTrue(machine.getItem(0).getCount()==1 && input.getItem(0).getCount()==2,"open face accepts hopper input");
        h.assertTrue(supply.extractItem(0,1,false).isEmpty(),"input face cannot extract ingredients");
        machine.line.ports[Direction.UP.ordinal()] = 6;
        machine.itemFacesChanged();
        h.assertTrue(!inlet.isPresent() && !supply.insertItem(0,new ItemStack(Items.GLASS),false).isEmpty(),"closing a port invalidates cached access");

        machine.line.ports[Direction.DOWN.ordinal()] = 2;
        var take = machine.getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.DOWN).resolve().orElseThrow();
        var product = R2.item("blank");
        machine.setItem(8,new ItemStack(product,8));
        machine.setItem(7,new ItemStack(Items.DIAMOND,8));
        machine.line.keep = 5;
        machine.line.filter = 1;
        machine.line.rule = new ItemStack(Items.DIAMOND);
        h.assertTrue(!HopperBlockEntity.suckInItems(world,output) && take.extractItem(8,64,false).isEmpty(),"both filters apply to hopper and pipe");
        machine.line.rule = new ItemStack(product);
        machine.line.paused = true;
        h.assertTrue(!HopperBlockEntity.suckInItems(world,output) && take.extractItem(8,64,false).isEmpty(),"paused extraction is blocked");
        machine.line.paused = false;
        h.assertTrue(take.getStackInSlot(8).getCount()==3 && take.getStackInSlot(7).isEmpty()
            && take.extractItem(8,64,true).getCount()==3 && machine.getItem(8).getCount()==8,"simulation and slot views honor reserve and filters");
        h.assertTrue(HopperBlockEntity.suckInItems(world,output) && output.getItem(0).is(product),"hopper takes eligible product");
        h.assertTrue(take.extractItem(8,64,false).getCount()==2 && machine.getItem(8).getCount()==5,"bulk extraction stops at reserve");
        h.assertTrue(!HopperBlockEntity.suckInItems(world,output),"hopper leaves exactly the reserve");
        machine.line.filter = 0;
        machine.line.rule = ItemStack.EMPTY;
        machine.line.ports[Direction.DOWN.ordinal()] = 3;
        machine.setItem(8,new ItemStack(product,8));
        h.assertTrue(take.extractItem(8,1,false).isEmpty() && take.extractItem(7,64,false).getCount()==3,"byproduct face serves only slot seven");

        var storagePos = pos.east(2);
        h.setBlock(storagePos,Block.byItem(R2.item("modified_case")));
        var storage = h.getBlockEntity(storagePos);
        var storageItems = storage.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow();
        h.assertTrue(storageItems.getSlots()==45 && storageItems.insertItem(44,new ItemStack(Items.DIRT),false).isEmpty()
            && storageItems.extractItem(44,1,false).is(Items.DIRT),"storage keeps its existing unsided inventory");

        var annealPos = pos.west(2);
        h.setBlock(annealPos,Block.byItem(R2.item("anneal")));
        var anneal = h.getBlockEntity(annealPos);
        var annealIn = anneal.getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.NORTH).resolve().orElseThrow();
        var matter = new ItemStack(R2.item("terminal_spatial_matter"));
        h.assertTrue(annealIn.insertItem(1,matter,false).isEmpty(),"local input accepts the annealing recipe's exploration material");
        h.succeed();
    }

    private static void tickHopper(HopperBlockEntity hopper) {
        hopper.setCooldown(0);
        HopperBlockEntity.pushItemsTick(hopper.getLevel(),hopper.getBlockPos(),hopper.getBlockState(),hopper);
    }

    @GameTest(template="va_empty",timeoutTicks=200)
    public static void legacyBeaconInvalidatesCapabilities(GameTestHelper h) {
        var world = h.getLevel();
        var base = h.absolutePos(new BlockPos(160,5,160));
        var origin = new BlockPos(OrbitShape.nearestAxis(base.getX()),base.getY(),OrbitShape.nearestAxis(base.getZ()));
        var arm = OrbitShape.Arm.E;
        var station = new OrbitMachine.Station(UUID.randomUUID(),UUID.randomUUID(),origin);
        var identity = new OrbitProduction.Identity(station.id,arm,1);
        var sample = new OrbitProduction.Sample(OrbitProduction.Medium.FLUID,"minecraft:water",1);
        station.arms.put(arm,new OrbitMachine.ArmState(new OrbitProduction.Ledger(identity,sample,1000,0,-1,0),false));
        var cells = station.layout.cells(Set.of(arm));
        var data = OrbitMachine.get(world);
        for(var cell:cells){
            var at = origin.offset(OrbitMachine.pos(cell.point()));
            var block = switch(cell.role()){
                case CORE -> OrbitMachine.CORE.get();
                case FRAME -> WarehouseBlocks.FRAME.get();
                case FOCUSER -> OrbitMachine.LENS.get();
                case BEACON -> OrbitMachine.BEACON.get();
                case CLEAR -> Blocks.AIR;
            };
            var state = block.defaultBlockState();
            if(cell.outward()!=null)state=state.setValue(OrbitMachine.FACE,OrbitForgeWorld.direction(cell.outward()));
            world.getChunkAt(at);
            world.setBlock(at,state,Block.UPDATE_CLIENTS);
        }
        data.stations.put(origin,station);
        data.installClaims(station);
        var at = OrbitMachine.portPos(station,arm);
        try {
            var entity = world.getBlockEntity(at);
            var state = entity.getBlockState();
            var items = entity.getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.EAST);
            var fluids = entity.getCapability(ForgeCapabilities.FLUID_HANDLER,Direction.EAST);
            var liquid = fluids.resolve().orElseThrow();
            h.assertTrue(items.isPresent() && liquid.drain(250,FluidAction.SIMULATE).getAmount()==250,"formed beacon exposes both capability types");
            h.assertTrue(fluids==entity.getCapability(ForgeCapabilities.FLUID_HANDLER,Direction.EAST),"capability is stable across queries");
            var itemNotices = new AtomicInteger();
            var fluidNotices = new AtomicInteger();
            items.addListener(ignored -> itemNotices.incrementAndGet());
            fluids.addListener(ignored -> fluidNotices.incrementAndGet());

            world.removeBlock(at,false);
            h.assertTrue(!items.isPresent() && !fluids.isPresent() && itemNotices.get()==1 && fluidNotices.get()==1,"breaking beacon notifies both listeners once");
            h.assertTrue(liquid.drain(250,FluidAction.EXECUTE).isEmpty(),"removed handler cannot drain");
            world.setBlock(at,state,Block.UPDATE_CLIENTS);
            var replacement = world.getBlockEntity(at);
            var fresh = replacement.getCapability(ForgeCapabilities.FLUID_HANDLER,Direction.EAST);
            h.assertTrue(fresh!=fluids && fresh.resolve().orElseThrow().drain(250,FluidAction.EXECUTE).getAmount()==250,"reinstalled beacon exposes a working fresh handler");
            h.assertTrue(liquid.drain(250,FluidAction.EXECUTE).isEmpty() && station.arms.get(arm).ledger().buffer()==750,"replacement does not revive old handler");
        } finally {
            data.stations.remove(origin,station);
            data.ports.entrySet().removeIf(entry -> entry.getValue().station()==station);
            data.claims.entrySet().removeIf(entry -> entry.getValue()==station);
            for(var cell:cells)if(cell.role()!=OrbitShape.Role.CLEAR)world.removeBlock(origin.offset(OrbitMachine.pos(cell.point())),false);
        }
        h.succeed();
    }
}
