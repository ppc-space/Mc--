package dev.voidaperture.orbitprint;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.*;

/** Structural parts contain no inventory, ticking entity or stored upgrade rights. */
final class WarpPart extends Block {
    private final int type;
    private final VoxelShape shape;
    private WarpPart(int index){
        super(Properties.of().strength(3.5f,40).noOcclusion().lightLevel(s->index==5?13:8)
            .pushReaction(PushReaction.BLOCK).sound(net.minecraft.world.level.block.SoundType.METAL));
        type=index;
        shape=switch(index){
            case 0->box(0,0,0,16,16,16);
            case 1->box(0,0,0,16,9,16);
            case 5->Shapes.or(box(1,0,1,15,4,15),box(3,4,3,13,16,13));
            default->Shapes.or(box(1,0,1,15,3,15),box(2,3,2,14,13,14),box(1,13,1,15,16,15));
        };
    }
    static final WarpPart[] BLOCKS=new WarpPart[6];
    static void register(RegisterEvent event){
        for(int i=0;i<BLOCKS.length;i++){
            final int index=i;
            var id=OrbitPrint.id(WarpUpgrade.PARTS[i]);
            event.register(ForgeRegistries.Keys.BLOCKS,id,()->BLOCKS[index]=new WarpPart(index));
            event.register(ForgeRegistries.Keys.ITEMS,id,()->new BlockItem(BLOCKS[index],new Item.Properties()){
                @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag){
                    lines.add(Component.literal(WarpUpgrade.hint(index)));
                }
            });
        }
    }
    static void tab(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)for(var b:BLOCKS)event.accept(b);
    }
    @Override public VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context){return shape;}
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player who,InteractionHand hand,BlockHitResult hit){
        if(hand!=InteractionHand.MAIN_HAND||!who.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(who instanceof ServerPlayer p){
            for(var cell:WarpUpgrade.PLAN){
                if(cell.part()!=type)continue;
                var at=pos.offset(-cell.x(),-cell.y(),-cell.z());
                if(level.hasChunkAt(at)&&level.getBlockState(at).is(WarpPreview.DEVICES[0])
                    &&level.getBlockEntity(at) instanceof WarpPreview.Node n&&n.allowed(p)&&at.distToCenterSqr(p.position())<=36)
                    return n.getBlockState().use(level,p,hand,new BlockHitResult(hit.getLocation(),hit.getDirection(),at,false));
            }
            WarpPreview.say(p,WarpUpgrade.hint(type));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
