package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;

/** Runs the same checked grid and station decoder as the play JAR. No FakePlayer or client. */
public final class WarehouseChecks {
    private static int cases;
    private static void require(boolean yes, String label) {
        if (!yes) throw new AssertionError(label);
        cases++;
    }
    private static CompoundTag registry(Warehouse.Station... stations) {
        var tag = new CompoundTag();
        var entries = new ListTag();
        tag.putInt("Version", 1);
        for (var station : stations) entries.add(station.save());
        tag.put("Controllers", entries);
        return tag;
    }
    private static void invalid(CompoundTag nbt) {
        try { new Warehouse(null).read(nbt); }
        catch (IllegalStateException | IllegalArgumentException expected) { cases++; return; }
        throw new AssertionError("accepted invalid registry " + nbt);
    }
    public static void main(String[] args) {
        var owner = new UUID(101L,102L);
        var other = new UUID(103L,104L);
        for (int x : new int[]{-1048576,-17,-16,-1,0,15,16,17,1048576})
            for (int z : new int[]{-17,-16,-1,0,15,16,17})
                for (var front : Direction.Plane.HORIZONTAL) {
                    var center = new BlockPos(x, -48, z);
                    var s = new Warehouse.Station(center, front, owner);
                    var left = center.offset(-front.getStepZ(), 0, front.getStepX());
                    var right = center.offset(front.getStepZ(), 0, -front.getStepX());
                    var back = front.getOpposite();
                    var expected = Set.of(center,left,right,left.relative(back),center.relative(back),right.relative(back),
                            left.above(),right.above(),center.relative(back).above());
                    require(s.cells.size()==9 && new HashSet<>(s.cells).equals(expected), "unique cells");
                    require(s.input.equals(left) && s.output.equals(right), "not mirrored");
                    require(s.back.equals(new Surface(center.relative(back).above(),back)), "rear anchor");
                    require(!s.enabled && !s.formed && s.anchor == null && s.link == null, "not authorized by placement");
                    var placed = new Warehouse(null);
                    placed.read(registry(s));
                    for (var p : expected) require(placed.station(p)==null, "unformed reservation");
                    s.formed = true;
                    var data = new Warehouse(null);
                    var tag = registry(s);
                    data.read(tag);
                    require(data.save().equals(tag),"registry round trip");
                    for (var p : expected) require(data.station(p).owner.equals(owner), "claimed");
                    for (var p : List.of(center.above(),left.relative(back).above(),right.relative(back).above()))
                        require(data.station(p)==null, "unoccupied cells");
                    var adjacent = new Warehouse.Station(center.relative(front.getClockWise(),2), front, other);
                    adjacent.formed = true;
                    invalid(registry(s,adjacent));
                    invalid(registry(s,s));
                    s.enabled = true;
                    invalid(registry(s));
                    s.enabled = false;
                    var malformed = registry(s);
                    malformed.putInt("Version",20);
                    invalid(malformed);
                    var extra = registry(s);
                    extra.putInt("unrecognized",1);
                    invalid(extra);
                }
        System.out.println("Alpha 3 offline warehouse orientation / membership / stored claims: " + cases + " checks passed");
    }
}
