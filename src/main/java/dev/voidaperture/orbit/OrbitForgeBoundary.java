package dev.voidaperture.orbit;

import java.util.UUID;
import java.util.function.Predicate;
import dev.voidaperture.MachineBoundary;
import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Narrow Forge adapter. Admission is intentionally deny by default: registration, physical input
 * and the immutable ledger commit must be provided by the machine that owns the input.
 * The policy checks must be read-only; passing the original preserves Forge capability identity. */
public final class OrbitForgeBoundary {
    private OrbitForgeBoundary(){}
    public static OrbitProduction.Sample item(ItemStack real,Predicate<ItemStack> allowOrdinary) {
        if(real==null||allowOrdinary==null||!MachineBoundary.mayHaul(real)||real.hasTag()
            ||!real.isStackable()||!allowOrdinary.test(real)) return null;
        var id=ForgeRegistries.ITEMS.getKey(real.getItem());
        return id==null?null:new OrbitProduction.Sample(OrbitProduction.Medium.ITEM,id.toString(),real.getMaxStackSize());
    }
    public static OrbitProduction.Sample fluid(FluidStack real,Predicate<FluidStack> allowOrdinary) {
        if(real==null||allowOrdinary==null||real.isEmpty()||real.getAmount()<OrbitProduction.BUCKET||real.hasTag()
            ||real.getFluid()==Fluids.FLOWING_WATER||real.getFluid()==Fluids.FLOWING_LAVA
            ||!allowOrdinary.test(real))return null;
        var id=ForgeRegistries.FLUIDS.getKey(real.getFluid());
        return id==null?null:new OrbitProduction.Sample(OrbitProduction.Medium.FLUID,id.toString(),1);
    }
    /** An already-preflighted assembly transaction passes the original stack and a fresh order ID.
     * Never call during recipe matching/preview. This spends the Hollow proof and shrinks the actual stack once. */
    public static boolean spendHeartProof(ServerLevel world,BlockPos origin,ItemStack actual,UUID order) {
        return world!=null&&origin!=null&&actual!=null&&order!=null&&world.getServer().isSameThread()
            &&MachineBoundary.permits(world,origin)&&HollowGate.isAuthentic(world,actual)
            &&HollowGate.consume(world,actual,order,HollowGate.Use.ORBIT_HEART);
    }
}
