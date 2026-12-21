package dev.voidaperture.orbitprint;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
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
import net.minecraftforge.registries.*;

/** Structural parts contain no inventory, ticking entity or stored upgrade rights. */
final class WarpPart extends Block {
    static final IntegerProperty TURN=IntegerProperty.create("turn",0,19);
    private final int type;
    private final VoxelShape shape;
    private WarpPart(int index){
        super(Properties.of().strength(3.5f,40).noOcclusion().lightLevel(s->index==5?10:index==3?7:3)
            .pushReaction(PushReaction.BLOCK).sound(net.minecraft.world.level.block.SoundType.METAL));
        registerDefaultState(defaultBlockState().setValue(TURN,0));
        type=index;
        shape=switch(index){
            case 0->box(2,0,2,14,6,14);
            case 1->box(1,0,1,15,5,15);
            case 5->Shapes.or(box(3,0,3,13,8,13),box(5,8,5,11,16,11));
            default->box(1,0,1,15,16,15);
        };
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(TURN);}
    private static final List<WarpUpgrade.Cell> CELLS=java.util.stream.Stream.concat(
        WarpUpgrade.PRISM.stream(),WarpUpgrade.PLAN.stream()).toList();
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();
        for(var c:CELLS){
            if(c.part()!=type)continue;
            var at=pos.offset(-c.x(),-c.y(),-c.z());
            if(level.hasChunkAt(at)&&level.getBlockState(at).is(WarpPreview.DEVICES[c.variant()==0?0:3]))
                return defaultBlockState().setValue(TURN,c.turn());
        }
        return defaultBlockState();
    }
    // Handles stations built core-last and saves from before directional housings.
    static void align(ServerLevel level,WarpPreview.Node node,ServerPlayer owner){
        long mask=WarpUpgrade.filled(level,node,owner);
        for(int i=0;i<node.plan().size();i++){
            if((mask&(1L<<i))==0)continue;
            var c=node.plan().get(i);
            var pos=node.getBlockPos().offset(c.x(),c.y(),c.z());
            var state=level.getBlockState(pos);
            if(state.is(c.block())&&state.getValue(TURN)!=c.turn())
                level.setBlock(pos,state.setValue(TURN,c.turn()),Block.UPDATE_CLIENTS);
        }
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
    @Override public VoxelShape getShape(BlockState state,BlockGetter world,BlockPos pos,CollisionContext context){
        int turn=state.getValue(TURN);
        if(turn>=4)return switch(type){
            case 0->box(0,0,0,16,turn<8?16:13,16);
            case 1,2->box(2,0,2,14,16,14);
            case 3->turn>=16?box(3,1,3,13,15,13):turn>=12?box(0,9,0,16,15,16):box(1,0,1,15,15,15);
            case 4->box(0,1,0,16,14,16);
            default->shape;
        };
        if(type==0){
            int x=turn==0||turn==3?4:0,z=turn<2?4:0;
            return box(x,0,z,x+12,6.6,z+12);
        }
        if(type==1)return switch(turn){
            case 0->box(1,0,2,15,5.6,16);case 1->box(0,0,1,14,5.6,15);
            case 2->box(1,0,0,15,5.6,14);default->box(2,0,1,16,5.6,15);
        };
        return shape;
    }
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player who,InteractionHand hand,BlockHitResult hit){
        if(hand!=InteractionHand.MAIN_HAND||!who.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(who instanceof ServerPlayer p){
            for(var cell:CELLS){
                if(cell.part()!=type)continue;
                var at=pos.offset(-cell.x(),-cell.y(),-cell.z());
                if(level.hasChunkAt(at)&&level.getBlockState(at).is(WarpPreview.DEVICES[cell.variant()==0?0:3])
                    &&level.getBlockEntity(at) instanceof WarpPreview.Node n&&n.allowed(p)&&at.distToCenterSqr(p.position())<=36)
                    return n.getBlockState().use(level,p,hand,new BlockHitResult(hit.getLocation(),hit.getDirection(),at,false));
            }
            WarpPreview.say(p,WarpUpgrade.hint(type));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
