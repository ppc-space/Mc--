package dev.voidaperture.projection;

import java.util.UUID;
import dev.voidaperture.FoldEnergy;
import dev.voidaperture.MachineBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class ConditionerMenu extends AbstractContainerMenu {
    static final int START=0, TOGGLE=1, RETURN=2, CLAIM=3;
    static final String KEY="message.void_aperture.fold.";
    private static final int ACTIVE=1, JOB=2, PAUSED=4, READY=8, POWER=16;
    private final SimpleContainerData fields=new SimpleContainerData(4);
    private final ServerPlayer viewer;
    private final ServerLevel level;
    private final BlockPos pos;
    private final UUID id;

    ConditionerMenu(int menu,Inventory inv) { this(menu,inv,null,null,null); }
    private ConditionerMenu(int menu,Inventory inv,ServerLevel level,BlockPos pos,UUID id) {
        super(ProjectionModule.CONDITIONER_MENU.get(),menu);
        this.level=level; this.pos=pos; this.id=id;
        this.viewer=inv.player instanceof ServerPlayer s?s:null;
        addDataSlots(fields);
        var plan=live(viewer);
        if (plan!=null) refresh(plan);
    }
    static boolean open(ServerPlayer p, BlockPos pos, ProjectionPlan current) {
        var level=p.serverLevel();
        var plan=ProjectionBridge.open(p,pos);
        if (plan==null || plan!=current || (!FoldEnergy.processingEnabled(level) && ProjectionData.get(level).conditioning(plan)==null))
            return false;
        p.openMenu(new SimpleMenuProvider(
                (id,inv,actor)->new ConditionerMenu(id,inv,level,pos.immutable(),plan.id),
                Component.translatable(KEY+"condition_title")));
        return true;
    }
    static boolean allows(ProjectionPlan p) {
        return !p.isolated() && p.size()==0 && p.load()==0 && p.mode()==ProjectionPlan.Mode.EDIT
                && p.receipt()==null && p.ticket()==null;
    }
    private ProjectionPlan live(Player p) {
        if (p==null || p!=viewer || p.level()!=level || id==null || p instanceof net.minecraftforge.common.util.FakePlayer) return null;
        var plan=ProjectionBridge.open(viewer,pos);
        return plan!=null && plan.id.equals(id)?plan:null;
    }
    @Override public boolean stillValid(Player p) { return level==null?p.level().isClientSide:live(p)!=null; }
    @Override public void broadcastChanges() {
        if (level!=null) {
            var plan=live(viewer);
            if (plan==null) { fields.set(0,0); fields.set(1,0); fields.set(2,0); }
            else refresh(plan);
        }
        super.broadcastChanges();
    }
    private void refresh(ProjectionPlan p) {
        var j=ProjectionData.get(level).conditioning(p);
        int flags=FoldEnergy.processingEnabled(level)&&allows(p)?ACTIVE:0;
        if(j!=null) flags|=JOB|(j.paused()?PAUSED:0)|(j.ready()?READY:0);
        if(FoldEnergy.availableAt(level,pos,p.owner)>=ConditioningRecipe.ENERGY_PER_TICK) flags|=POWER;
        fields.set(3,j!=null&&j.ready()?j.remaining():0);
        fields.set(0,flags);
        fields.set(1,j==null?0:j.progress());
        fields.set(2,dev.voidaperture.FoldFuelPolicy.status(level).status().ordinal());
    }
    String fuelStatus() {
        return switch (fields.get(2)) { case 1 -> "fuel_mod"; case 2 -> "fuel_pack"; case 3 -> "fuel_recipe";
             case 4 -> "fuel_meter"; case 5 -> "fuel_ready"; default -> "fuel_off"; };
    }
    boolean has(int flag) { return (fields.get(0)&flag)!=0; }
    boolean paused() { return has(PAUSED); }
    boolean ready() { return has(READY); }
    int remaining(){return fields.get(3);}
    int progress() { return fields.get(1); }
    String status() { return has(READY)?"ready":has(JOB)&&has(PAUSED)?"paused":!has(ACTIVE)?"not_available":
            has(JOB)&&!has(POWER)?"no_power":has(JOB)?"working":"idle"; }
    boolean suggests(int button) {
        return switch(button) {
            case START -> has(ACTIVE)&&!has(JOB);
            case TOGGLE -> has(JOB)&&!has(READY)&&(has(ACTIVE)||!has(PAUSED));
            case RETURN -> has(JOB)&&!has(READY);
            case CLAIM -> has(READY);
            default -> false;
        };
    }
    private static boolean accepted(ItemStack s,Item item) {
        return s.is(item) && !s.hasTag() && MachineBoundary.mayHaul(s);
    }
    private static int count(Inventory inv, Item item) {
        int n=0;
        for(var stack:inv.items) if(accepted(stack,item)) n+=stack.getCount();
        return n;
    }
    private static void take(Inventory inv, Item item,int n) {
        for(var stack:inv.items) if(accepted(stack,item)) {
            int amount=Math.min(stack.getCount(),n);
            stack.shrink(amount);
            n-=amount;
            if(n==0) return;
        }
        throw new IllegalStateException("conditioner materials changed within one server tick");
    }
    private static int empty(Inventory inv,int except) {
        for(int i=0;i<inv.items.size();i++) if(i!=except && inv.getItem(i).isEmpty())return i;
        return -1;
    }
    @Override public boolean clickMenuButton(Player who,int action) {
        var plan=live(who);
        if (plan==null || viewer.containerMenu!=this || !getCarried().isEmpty() || !suggests(action)) return false;
        var data=ProjectionData.get(level);
        var inventory=viewer.getInventory();
        var cycle=data.conditioning(plan);
        if (action==START) {
            if(cycle!=null || !allows(plan) || !FoldEnergy.processingEnabled(level)) return false;
            if(count(inventory,ConditioningRecipe.primary())<ConditioningRecipe.COPPER
                    || count(inventory,ConditioningRecipe.secondary())<ConditioningRecipe.STONE) return problem("missing_inputs");
            take(inventory,ConditioningRecipe.primary(),ConditioningRecipe.COPPER);
            take(inventory,ConditioningRecipe.secondary(),ConditioningRecipe.STONE);
            data.conditioning(plan,new ConditionerCycle());
        } else if (action==TOGGLE) {
            if (cycle==null || (!FoldEnergy.processingEnabled(level) && cycle.paused()) || !cycle.toggle())return false;
            data.setDirty();
        } else if (action==RETURN) {
            if(cycle==null || cycle.ready()) return false;
            int a=empty(inventory,-1),b=empty(inventory,a);
            if(a<0 || b<0) return problem("need_two_slots");
            inventory.setItem(a,new ItemStack(ConditioningRecipe.primary(),ConditioningRecipe.COPPER));
            inventory.setItem(b,new ItemStack(ConditioningRecipe.secondary(),ConditioningRecipe.STONE));
            data.conditioning(plan,null);
        } else if (action==CLAIM) {
            if (cycle==null || !cycle.ready()) return false;
            int a=empty(inventory,-1);
            if(a<0) return problem("need_slot");
            inventory.setItem(a,new ItemStack(ConditioningRecipe.output(),cycle.remaining()));
            data.conditioning(plan,null);
        } else return false;
        inventory.setChanged();
        refresh(plan);
        broadcastChanges();
        return true;
    }
    private boolean problem(String key) {
        viewer.sendSystemMessage(Component.translatable(KEY+key));
        return false;
    }
    @Override public ItemStack quickMoveStack(Player p,int n) { return ItemStack.EMPTY; }
    @Override public void clicked(int slot,int button, ClickType type, Player player) {}
}
