package dev.voidaperture.orbitprint;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Exercises the actual inventory staging adapter with vanilla stack limits and NBT. */
public final class PrinterRefundCheck {
    private static int checks;
    private static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args){
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var protectedStack=new ItemStack(Items.IRON_INGOT,63);
        protectedStack.getOrCreateTag().putInt("fixture",1);
        var partial=new ItemStack(Items.IRON_INGOT,60);
        var live=List.of(protectedStack,partial,ItemStack.EMPTY,ItemStack.EMPTY);
        var stage=new ArrayList<>(live.stream().map(ItemStack::copy).toList());
        check(Printer.credit(stage,new ItemStack(Items.IRON_INGOT),132),"without a core, both empty slots can be used");
        // Retry a feasible mock payout with the nonstackable physical core taking its own slot.
        stage=new ArrayList<>(live.stream().map(ItemStack::copy).toList());
        check(Printer.credit(stage,new ItemStack(Items.MINECART),1),"core reserves separate slot");
        check(Printer.credit(stage,new ItemStack(Items.IRON_INGOT),68),"fills 4 in old stack and 64 in last slot");
        check(stage.get(0).getCount()==63&&stage.get(0).hasTag(),"does not merge with a tagged lookalike");
        check(stage.get(1).getCount()==64&&stage.get(2).is(Items.MINECART)&&stage.get(3).getCount()==64,"right amounts and item");
        check(live.get(1).getCount()==60&&live.get(2).isEmpty()&&live.get(3).isEmpty(),"staging never mutates live inventory");
        check(!Printer.credit(stage,new ItemStack(Items.IRON_INGOT),1),"full inventory rejects surplus");
        System.out.println("Printer refund inventory: "+checks+" checks passed");
    }
}
