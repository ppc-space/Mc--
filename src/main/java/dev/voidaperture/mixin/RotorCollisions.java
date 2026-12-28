package dev.voidaperture.mixin;

import dev.voidaperture.orbitprint.RotorPhysics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;

/** Preserve the inherited collision iterator and append only dynamic rotor intersections. */
@Mixin(Level.class)
public abstract class RotorCollisions implements LevelAccessor {
    @Override public Iterable<VoxelShape> getBlockCollisions(Entity moving,AABB box){
        var blocks=RotorPhysics.blocks((Level)(Object)this,moving,box);
        var extra=RotorPhysics.query((Level)(Object)this,box);
        return extra==null?blocks:com.google.common.collect.Iterables.concat(blocks,extra);
    }
}