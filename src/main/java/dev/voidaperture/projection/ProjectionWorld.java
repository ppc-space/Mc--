package dev.voidaperture.projection;

import dev.voidaperture.ProjectionClaims;
import net.minecraft.server.level.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.LivingEntity;
import java.util.*;
import static dev.voidaperture.projection.ProjectionPlan.*;
import static dev.voidaperture.projection.ProjectionData.pos;

/** Exact cells only. Avoid querying even a neighbor until its chunk is known resident. */
final class ProjectionWorld implements Access {
    private final ServerLevel level;
    private final ProjectionData data;
    private final ProjectionPlan plan;
    private final ServerPlayer player;
    Cell failure;
    ProjectionWorld(ServerPlayer p,ProjectionPlan a){
        level=p.serverLevel();data=ProjectionData.get(level);plan=a;player=p;
    }
    private boolean check(Cell p,boolean pass){if(!pass)failure=p;return pass;}
    @Override public boolean loaded(Cell c){return check(c,ProjectionData.loaded(level,pos(c)));}
    @Override public boolean permitted(Cell c){
        return check(c,player.mayBuild() && !player.isSpectator() && player.isAlive() && level.getWorldBorder().isWithinBounds(pos(c))
                && level.mayInteract(player,pos(c)));
    }
    @Override public boolean available(Cell c){
        BlockPos p=pos(c);
        return check(c,data.at(p)==null && data.claim(p)==null && level.getBlockState(p).isAir()
                && !ProjectionClaims.blocked(level,p));
    }
    @Override public boolean support(Cell c){
        var p=pos(c);var state=level.getBlockState(p);
        return check(c,!ProjectionRules.isImage(state) && state.isFaceSturdy(level,p,Direction.UP));
    }
    @Override public boolean owned(Cell c){
        BlockPos p=pos(c);
        return check(c,data.claim(p)==plan && ProjectionRules.isImage(level.getBlockState(p)));
    }
    @Override public boolean apply(Collection<Group> groups,Action action){
        Map<BlockPos,BlockState> previous=new LinkedHashMap<>(), desired=new LinkedHashMap<>();
        for(Group g:groups)for(Cell c:g.cells){
            var p=pos(c);
            if(!loaded(c) || !permitted(c) || !(action==Action.PUT?available(c):owned(c)))return false;
            if((action==Action.ACTIVATE||action==Action.TOGGLE) && !level.getEntitiesOfClass(LivingEntity.class,new AABB(p),e->!e.isSpectator()).isEmpty())return check(c,false);
            previous.put(p,level.getBlockState(p));
            desired.put(p,action==Action.DROP?Blocks.AIR.defaultBlockState():
                    ImageBlock.image(g,c,action==Action.ACTIVATE||action==Action.TOGGLE,action==Action.TOGGLE&&!g.open()));
        }
        // Suppress neighbor shape propagation and drops: this placeholder never becomes a vanilla machine.
        List<BlockPos> applied=new ArrayList<>();
        final int flags=2|16|32;
        for(var entry:desired.entrySet()){
            BlockPos p=entry.getKey();BlockState state=entry.getValue();
            if(level.getBlockState(p)==state)continue;
            if(level.getBlockState(p)!=previous.get(p) || !level.setBlock(p,state,flags)){
                Collections.reverse(applied);
                for(var q:applied)if(level.getBlockState(q)==desired.get(q))level.setBlock(q,previous.get(q),flags);
                failure=ProjectionData.cell(p);return false;
            }
            applied.add(p);
        }
        return true;
    }
}
