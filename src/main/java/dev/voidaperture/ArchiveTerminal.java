package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.RegistryObject;

/** Public archive consoles stay in the ruin. Their neighbours remain harvestable caches. */
public final class ArchiveTerminal extends Block {
    private static final RegistryObject<Block> SHIP=R2.BLOCKS.register("resonance_archive",()->new ArchiveTerminal(0));
    private static final RegistryObject<Block> CITY=R2.BLOCKS.register("annealing_archive",()->new ArchiveTerminal(1));
    private static final RegistryObject<Block> RING=R2.BLOCKS.register("navigation_archive",()->new ArchiveTerminal(2));
    static void register(){}
    public static Block ship(){return SHIP.get();}
    public static Block city(){return CITY.get();}
    public static Block ring(){return RING.get();}
    private final int kind;
    private ArchiveTerminal(int kind){
        super(Properties.of().strength(-1,3600000).noLootTable().noOcclusion().sound(SoundType.AMETHYST)
              .lightLevel(s->12).pushReaction(PushReaction.BLOCK));
        this.kind=kind;
    }
    @Override public InteractionResult use(BlockState state,Level w,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(w.isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer p)||p instanceof FakePlayer||p.isSpectator()||!p.isAlive()
            ||w.dimension()!=HollowGate.KEY||!pos.closerToCenterThan(p.getEyePosition(),6)
            ||!w.mayInteract(p,pos)||!w.getBlockState(pos).is(this))return InteractionResult.FAIL;
        Archive74.learn(p,kind);
        p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,pos.getX()+.5,pos.getY()+1.12,pos.getZ()+.5,9,.22,.1,.22,.025);
        return InteractionResult.CONSUME;
    }
}
