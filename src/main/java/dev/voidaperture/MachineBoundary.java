package dev.voidaperture;

import java.util.UUID;
import dev.voidaperture.hollow.HollowGate;
import dev.voidaperture.projection.ProjectionRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Shared integration guards. No grants, tickets, owner impersonation or mutations in these checks. */
public final class MachineBoundary {
    private MachineBoundary() {}
    public static boolean permits(Level l,BlockPos pos) {
        return l!=null && pos!=null && HollowGate.permitsMachine(l,pos);
    }
    public static boolean mayHaul(ItemStack stack) {
        return stack!=null && !stack.isEmpty() && !ProjectionRules.isVirtual(stack) && !HollowGate.isExclusive(stack);
    }
    // Unknown endpoints (including wormhole buffers) keep the restrictive default.
    static boolean mayHaul(ItemStack stack, Level from, Level to) {
        if(mayHaul(stack))return true;
        return from instanceof ServerLevel w && from==to && w.dimension()==HollowGate.KEY
            && stack!=null && !stack.isEmpty() && stack.is(R2.item("terminal_spatial_matter"))
            && !ProjectionRules.isVirtual(stack) && HollowGate.isAuthentic(w,stack);
    }
    public static boolean isWormhole(ServerLevel level, BlockPos pos, Direction side, UUID owner) {
        if (side==null || owner==null || !permits(level,pos) || !level.getServer().isSameThread()) return false;
        var wall=new Surface(pos,side);
        if (!wall.loaded(level)) return false;
        var manager=ApertureManager.get(level);
        Anchor a=manager.at(wall);
        return !manager.locked() && a!=null && a.worm() && a.wall.equals(wall) && a.valid(level);
    }
    public static boolean logisticsClaim(ServerLevel level,BlockPos pos) {
        return !permits(level,pos) || logisticsOccupied(level,pos);
    }
    // Physical claims remain binding even for construction that does not use the network.
    static boolean logisticsOccupied(ServerLevel level,BlockPos pos) {
        if (!level.getServer().isSameThread()) return true;
        var d=ApertureManager.get(level);
        return d.locked() || d.warehouse.station(pos)!=null || d.relay.station(pos)!=null;
    }
    public static boolean mounted(ServerLevel level,BlockPos pos,Direction side) {
        return level.getServer().isSameThread() && ApertureManager.get(level).at(new Surface(pos,side))!=null;
    }
}
