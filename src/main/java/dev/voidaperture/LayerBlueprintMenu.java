package dev.voidaperture;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import static dev.voidaperture.LayerBlueprintGrid.*;

final class LayerBlueprintMenu extends AbstractContainerMenu {
    static final int OPEN=30;
    static final net.minecraftforge.registries.RegistryObject<MenuType<LayerBlueprintMenu>> TYPE=
        VoidAperture.MENUS.register("construction_layers",()->new MenuType<>(LayerBlueprintMenu::new,FeatureFlags.DEFAULT_FLAGS));
    static void register(){} // Force static registration before the deferred register attaches.
    private static final int VALID=0,LAYER=1,TOTAL=2,ABS_Y=3,DX=4,DZ=5,CONTROLS=6,FRONT=7,KIND=8,BASE=9;
    private static final int TICK_REFRESH=10, CLICK_DELAY=3;
    private static final Map<ServerPlayer,Long> OPEN_AT=new WeakHashMap<>(); // Only accessed on the logical server thread.
    private final SimpleContainerData data=new SimpleContainerData(BASE+SIZE*SIZE);
    private final ServerPlayer owner;
    private final BuildPrinter.Blueprint plan;
    private final LayerBlueprintGrid<BuildPrinter.Cell> grid;
    private View view;
    private long nextRefresh,nextClick;
    LayerBlueprintMenu(int id,Inventory inv){this(id,inv,null,null);}
    private LayerBlueprintMenu(int id,Inventory inv,BuildPrinter.Blueprint plan,LayerBlueprintGrid<BuildPrinter.Cell> grid){
        super(TYPE.get(),id);this.plan=plan;this.grid=grid;
        owner=plan==null?null:(ServerPlayer)inv.player;
        addDataSlots(data);
        if(grid!=null){view=grid.initial();refresh();}
    }
    static boolean open(ServerPlayer p,Supplier<BuildPrinter.Blueprint> source){
        var level=p.serverLevel();
        if(!level.getServer().isSameThread())return false;
        long now=level.getGameTime();
        var prior=OPEN_AT.get(p);
        if(prior!=null&&prior<=now&&now-prior<CLICK_DELAY)return false;
        OPEN_AT.put(p,now);
        var plan=source.get();
        if(!allowed(plan,p))return false;
        var points=new LinkedHashMap<Point,BuildPrinter.Cell>();
        for(var c:plan.cells())if(c.policy()!=BuildPrinter.Policy.UNCLAIMED){
            var at=c.pos().subtract(plan.core());points.put(new Point(at.getX(),at.getY(),at.getZ()),c);
        }
        try{
            var g=new LayerBlueprintGrid<>(points);
            return p.openMenu(new SimpleMenuProvider((id,inv,player)->new LayerBlueprintMenu(id,inv,plan,g),
                Component.translatable("layers.va.title"))).isPresent();
        }catch(IllegalArgumentException malformed){return false;}
    }
    private static boolean allowed(BuildPrinter.Blueprint plan,ServerPlayer p){
        return plan!=null&&BuildPrinter.canViewLayers(plan,p)
            &&p.distanceToSqr(Vec3.atCenterOf(plan.core()))<=36
            &&plan.level().mayInteract(p,plan.core());
    }
    @Override public boolean stillValid(Player p){
        return plan==null?p.level().isClientSide:p==owner&&allowed(plan,owner);
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if(plan==null||p.containerMenu!=this||!stillValid(p)||id<PREV||id>BACK||!getCarried().isEmpty())return false;
        long now=plan.level().getGameTime();
        if(id==BACK){
            // Use only the still-valid original core, through its normal authorization/interaction path.
            if(!p.getMainHandItem().isEmpty()&&plan.kind()!=BuildPrinter.Kind.ORBIT)return false;
            BlockPos home=plan.core();
            var result=plan.level().getBlockState(home).use(plan.level(),owner,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(home),Direction.UP,home,false));
            return owner.containerMenu!=this&&result.consumesAction();
        }
        if(now<nextClick)return false;
        var changed=grid.move(view,id);if(changed.equals(view))return false;
        nextClick=now+CLICK_DELAY;view=changed;refresh();super.broadcastChanges();return true;
    }
    @Override public void broadcastChanges(){
        if(plan!=null){
            if(!stillValid(owner))clear();
            else if(plan.level().getGameTime()>=nextRefresh)refresh();
        }
        super.broadcastChanges();
    }
    @Override public void sendAllDataToRemote(){
        if(plan!=null){if(stillValid(owner))refresh();else clear();}
        super.sendAllDataToRemote();
    }
    private void clear(){
        for(int i=0;i<data.getCount();i++)data.set(i,0);
    }
    private void refresh(){
        if(!stillValid(owner)){clear();return;}
        nextRefresh=plan.level().getGameTime()+TICK_REFRESH;
        var core=plan.level().getBlockState(plan.core());
        data.set(VALID,1);data.set(LAYER,view.level()+1);data.set(TOTAL,grid.count());
        data.set(ABS_Y,plan.core().getY()+grid.height(view));data.set(DX,view.x());data.set(DZ,view.z());
        data.set(CONTROLS,grid.buttons(view));data.set(FRONT,face(core));data.set(KIND,plan.kind().ordinal());
        for(int i=0;i<SIZE*SIZE;i++){
            var c=grid.at(view,i);
            if(c==null){data.set(BASE+i,0);continue;}
            Part part=part(c,plan.core());
            int direction=c.expected()!=null?face(c.expected()):
                part==Part.CORE?face(core):0;
            data.set(BASE+i,pack(BuildPrinter.layerHealth(plan,owner,c),part,direction));
        }
    }
    static int face(BlockState st){
        if(st.hasProperty(BlockStateProperties.HORIZONTAL_FACING))return face(st.getValue(BlockStateProperties.HORIZONTAL_FACING));
        if(st.hasProperty(BlockStateProperties.FACING))return face(st.getValue(BlockStateProperties.FACING));
        return 0;
    }
    private static int face(Direction dir){
        return switch(dir){case NORTH->1;case EAST->2;case SOUTH->3;case WEST->4;case UP->5;case DOWN->6;};
    }
    private static Part part(BuildPrinter.Cell c,BlockPos core){
        if(c.pos().equals(core))return Part.CORE;
        if(c.policy()==BuildPrinter.Policy.CLEAR)return Part.AIR;
        if(c.policy()==BuildPrinter.Policy.EXISTING)return Part.PROJECTOR;
        var st=c.expected();
        if(st.is(WarehouseBlocks.FRAME.get()))return Part.FRAME;
        if(st.is(WarehouseBlocks.PORT.get()))return Part.PORT;
        if(st.is(Blocks.AMETHYST_BLOCK))return Part.PROBE;
        if(st.is(OrbitMachine.BEACON.get()))return Part.BEACON;
        if(st.is(OrbitMachine.LENS.get())||st.is(SingularityBlocks.LENS.get()))return Part.LENS;
        return Part.OTHER;
    }
    boolean shown(){return data.get(VALID)!=0;}
    int level(){return data.get(LAYER);}
    int total(){return data.get(TOTAL);}
    int y(){return (short)data.get(ABS_Y);}
    int x(){return (short)data.get(DX);}
    int z(){return (short)data.get(DZ);}
    int front(){return data.get(FRONT);}
    int kind(){return data.get(KIND);}
    boolean permits(int k){return shown()&&(data.get(CONTROLS)&1<<k)!=0;}
    int cell(int i){return shown()&&i>=0&&i<SIZE*SIZE?data.get(BASE+i):0;}
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public void clicked(int slot,int button,ClickType type,Player p){}
}
