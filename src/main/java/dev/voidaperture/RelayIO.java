package dev.voidaperture;

import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

/** A lease onto one local buffer, not a container. Every method, including simulation, checks the lease. */
final class RelayIO {
    private final WarehousePort port;
    private Stamp current;
    private LazyOptional<?> cached;
    private long generation;
    RelayIO(WarehousePort port) { this.port=port; }

    private record Stamp(ServerLevel level,Relay.Station own,Relay.Station other,int index,int role,
                         Direction side,Anchor a,Anchor b,WormRoute route,
                         long localVersion,long otherVersion,long routeVersion,long revision,int slots) {}
    private record Lease(Stamp stamp, Relay.Flow flow) {}
    private Lease acquire(Direction face) {
        if (face == null || !face.getAxis().isHorizontal() || !(port.getLevel() instanceof ServerLevel l)
                || !l.getServer().isSameThread() || port.isRemoved()) return null;
        var data=ApertureManager.get(l); var pos=port.getBlockPos();
        var s=data.relay.station(pos);
        if (data.locked() || s==null || !s.enabled) return null;
        int i=s.index(pos);
        if (i<0 || face!=s.side(i)) return null;
        var c=l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (c==null || c.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK)!=port) return null;
        Anchor a=data.at(s.back);
        var net=data.network; var route=net.route(a); var owner=Wormholes.online(l.getServer(),s.owner);
        if (!s.matches(a,route) || !net.check(l.getServer(),route,owner)) return null;
        var flow=Relay.flow(l.getServer(),net,route,owner);
        if (flow==null || !flow.joined || !flow.lane[i]) return null;
        var other=flow.a==s?flow.b:flow.a;
        int role=s.role(i,route);
        if (role==0 || role==1 && route.items.paused || role==3 && route.liquid.paused ||
                role==2 && s.push[i]!=null) return null;
        var b=route.first==a?route.second:route.first;
        return new Lease(new Stamp(l,s,other,i,role,face,a,b,route,s.version,other.version,route.version,a.revision,
                a.buffer.getContainerSize()),flow);
    }
    <T> LazyOptional<T> capability(Capability<T> cap, Direction side) {
        var lease=acquire(side);
        if (lease==null) return LazyOptional.empty();
        Stamp stamp=lease.stamp;
        boolean item=stamp.role<=2;
        if (item ? cap!=ForgeCapabilities.ITEM_HANDLER : cap!=ForgeCapabilities.FLUID_HANDLER) return LazyOptional.empty();
        if (!stamp.equals(current)) {
            invalidate();
            current=stamp;
            stamp.own.handles.add(this);
            stamp.other.handles.add(this);
            long at=generation;
            cached=item?LazyOptional.of(() -> new Goods(stamp,at)):LazyOptional.of(() -> new Liquid(stamp,at));
        }
        return cached.cast();
    }
    void invalidate() {
        generation++;
        if (current!=null) {
            current.own.handles.remove(this); current.other.handles.remove(this);
        }
        current=null;
        var old=cached; cached=null;
        if (old!=null) old.invalidate();
    }
    private Lease validate(Stamp s,long token) {
        if (token!=generation || current!=s) return null;
        var result=acquire(s.side);
        return result!=null && token==generation && Objects.equals(s,result.stamp)?result:null;
    }

    private final class Goods implements IItemHandler {
        final Stamp s;
        final long token;
        Goods(Stamp stamp,long token) { s=stamp; this.token=token; }
        private Lease valid(int slot) { return slot>=0 && slot<s.slots?validate(s,token):null; }
        private boolean accepted(Lease lease,ItemStack stack) {
            return lease!=null && s.role==1 && MachineBoundary.mayHaul(stack) && s.own.accepts(s.index,Relay.key(stack))
                    && lease.flow.accept(stack) && s.b.buffer.canAddItem(stack);
        }
        public int getSlots() { return s.slots; }
        public int getSlotLimit(int slot) { return slot>=0 && slot<s.slots?64:0; }
        public boolean isItemValid(int slot,ItemStack item) { return accepted(valid(slot),item); }
        public ItemStack getStackInSlot(int slot) {
            if (valid(slot)==null) return ItemStack.EMPTY;
            var stack=s.a.buffer.getItem(slot);
            return stack.isEmpty() || !s.own.accepts(s.index,Relay.key(stack))?ItemStack.EMPTY:stack.copy();
        }
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!accepted(valid(slot),stack)) return stack;
            var old=s.a.buffer.getItem(slot);
            if (!old.isEmpty() && !ItemStack.isSameItemSameTags(old,stack)) return stack;
            int n=Math.min(stack.getCount(),Math.min(stack.getMaxStackSize(),64)-old.getCount());
            if (n<=0) return stack;
            if (!simulate) s.a.buffer.setItem(slot,stack.copyWithCount(old.getCount()+n));
            return n==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-n);
        }
        public ItemStack extractItem(int slot,int n,boolean simulate) {
            if (AutoOutput.busy() || s.role!=2 || n<=0 || valid(slot)==null) return ItemStack.EMPTY;
            var old=s.a.buffer.getItem(slot);
            if (!MachineBoundary.mayHaul(old) || !s.own.accepts(s.index,Relay.key(old))) return ItemStack.EMPTY;
            return simulate?old.copyWithCount(Math.min(n,old.getCount())):s.a.buffer.removeItem(slot,n);
        }
    }
    private static boolean accepts(Stamp s,FluidStack stack) {
        return Relay.liquid(stack) && s.own.accepts(s.index,Relay.key(stack));
    }
    private static int fit(Stamp s, FluidStack offer) {
        return s.role==3 && accepts(s,offer)?Math.min(s.a.tank.fill(offer,true),s.b.tank.fill(offer,true)):0;
    }
    private final class Liquid implements IFluidHandler {
        final Stamp s;
        final long token;
        Liquid(Stamp stamp,long token) { s=stamp; this.token=token; }
        boolean live() { return validate(s,token)!=null; }
        public int getTanks() { return 1; }
        public int getTankCapacity(int tank) { return tank==0 && live()?4000:0; }
        public FluidStack getFluidInTank(int tank) {
            if (tank!=0 || !live()) return FluidStack.EMPTY;
            var stack=s.a.tank.contents();
            return accepts(s,stack)?stack:FluidStack.EMPTY;
        }
        public boolean isFluidValid(int tank,FluidStack stack) { return tank==0 && live() && accepts(s,stack); }
        public int fill(FluidStack offered,FluidAction action) {
            if (action==null || !live()) return 0;
            int n=fit(s,offered);
            if (n>0 && action.execute()) {
                n=s.a.tank.fill(new FluidStack(offered,n),false);
                Wormholes.get(s.level.getServer()).setDirty();
            }
            return n;
        }
        public FluidStack drain(FluidStack request,FluidAction action) {
            if (AutoOutput.busy() || action==null || s.role!=4 || !live() || !accepts(s,request)) return FluidStack.EMPTY;
            var actual=s.a.tank.drain(request,action.simulate());
            if (!actual.isEmpty() && action.execute()) Wormholes.get(s.level.getServer()).setDirty();
            return actual;
        }
        public FluidStack drain(int n,FluidAction action) {
            if (n<=0 || s.role!=4 || !live()) return FluidStack.EMPTY;
            return drain(s.a.tank.drain(n,true),action);
        }
    }
    boolean bucket(ServerPlayer p,Direction face) {
        var lease=acquire(face);
        if (lease==null || lease.stamp.role<3 || !p.getUUID().equals(lease.stamp.own.owner)
                || !p.isAlive() || p.isSpectator() || !p.mayBuild() || p.serverLevel()!=lease.stamp.level) return false;
        var s=lease.stamp; var item=p.getMainHandItem();
        if (s.role==3) {
            var liquid=item.is(Items.WATER_BUCKET)?Fluids.WATER:item.is(Items.LAVA_BUCKET)?Fluids.LAVA:Fluids.EMPTY;
            if (liquid==Fluids.EMPTY || fit(s,new FluidStack(liquid,1000))!=1000) return false;
        } else if (!accepts(s,s.a.tank.contents())) return false;
        if (!s.a.tank.bucket(p,s.role==3)) return false;
        Wormholes.get(s.level.getServer()).setDirty();
        return true;
    }
}
