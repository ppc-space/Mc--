package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.RegistryObject;

final class Panels79 extends Block {
    private final boolean control;
    private static final List<RegistryObject<Block>> ALL=new ArrayList<>();
    static void register(){
        for(int i=0;i<17;i++){
            int id=i;
            ALL.add(R2.BLOCKS.register("civic_"+id,()->id==5?
                new GlassBlock(Properties.copy(Blocks.GLASS).strength(2,6).noLootTable().pushReaction(PushReaction.BLOCK)):
                new Panels79(id)));
        }
    }
    static Block get(int theme,int m){
        return ALL.get(theme==0?m:m==3?7+2*theme:m==7?8+2*theme:m).get();
    }
    private Panels79(int id){
        super(Properties.of().strength(4,16).sound(SoundType.METAL).noLootTable()
            .lightLevel(s->id==4?14:id==8?12:id==7||id>=10&&id%2==0?8:0)
            .pushReaction(PushReaction.BLOCK));
        control=id==8;
    }
    @Override public InteractionResult use(BlockState state,Level l,BlockPos at,Player actor,InteractionHand hand,BlockHitResult hit){
        if(!control||hand!=InteractionHand.MAIN_HAND||l.dimension()!=HollowGate.KEY)return InteractionResult.PASS;
        if(l.isClientSide)return InteractionResult.SUCCESS;
        if(!(actor instanceof ServerPlayer p)||p instanceof FakePlayer||p.isSpectator()||!p.isAlive()
            ||!l.mayInteract(p,at)||!at.closerToCenterThan(p.getEyePosition(),6)||!l.getBlockState(at).is(this))return InteractionResult.FAIL;
        City79.console(p,at);
        return InteractionResult.CONSUME;
    }
}
