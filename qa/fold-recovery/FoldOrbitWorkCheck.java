package dev.voidaperture;

import dev.voidaperture.orbit.OrbitProduction.*;
import dev.voidaperture.orbit.OrbitShape.Arm;
import java.util.List;
import java.util.UUID;
import static dev.voidaperture.FoldOrbitWork.*;

public final class FoldOrbitWorkCheck {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("case "+checks);checks++;}
    private static Ledger plan(Sample sample,Arm arm,int buffer,int progress,long prior) {
        return new Ledger(new Identity(UUID.randomUUID(),arm,0),sample,buffer,progress,prior,0);
    }
    public static void main(String[] args){
        var water=new Sample(Medium.FLUID,"minecraft:water",1);
        var lava=new Sample(Medium.FLUID,"minecraft:lava",1);
        var iron=new Sample(Medium.ITEM,"minecraft:iron_ingot",64);
        var coal=new Sample(Medium.ITEM,"minecraft:coal",64);
        var block=new Sample(Medium.ITEM,"minecraft:coal_block",64);
        var ore=new Sample(Medium.ITEM,"minecraft:coal_ore",64);
        var deep=new Sample(Medium.ITEM,"minecraft:deepslate_coal_ore",64);
        check(fee(water,30)==30&&fee(lava,21)==21&&fee(water,0)==0&&fee(water,-3)==0&&fee(water,801)==0);
        check(fee(iron,0)==30&&fee(coal,0)==30&&fee(block,0)==108&&fee(ore,0)==48&&fee(deep,0)==48);
        for(var sample:List.of(water,lava,iron,coal,block,ore,deep)){
            int tariff=fee(sample,30);
            for(var arm:Arm.values()){
                var bank=new FoldEnergyBalance(800);
                bank.accept(tariff);
                var live=new Ledger[]{plan(sample,arm,0,0,-1)};
                for(int t=0;t<10;t++){
                    check(advance(live[0],t,tariff,bank.amount(),bank::payFor,x->live[0]=x)
                            ==(t==9?Result.PRODUCED:Result.ADVANCED));
                    check(bank.amount()==(t==9?0:tariff));
                    check(live[0].buffer()==(t==9?sample.batch():0));
                }
                var produced=live[0];
                check(advance(produced,9,tariff,tariff,(c,p)->{throw new AssertionError("same tick fee");},x->{})==Result.NO_WORK);
                check(advance(produced,8,tariff,tariff,(c,p)->{throw new AssertionError("reversed time fee");},x->{})==Result.NO_WORK);
                check(advance(produced,10,tariff,0,bank::payFor,x->{throw new AssertionError("underfunded progression");})==Result.WAIT_POWER);
                var full=plan(sample,arm,sample.capacity()-sample.batch()+1,9,19);
                check(advance(full,20,tariff,tariff,(c,p)->{throw new AssertionError("short space fee");},x->{})==Result.NO_WORK);
            }
        }
        var only=new FoldEnergyBalance(800);
        only.accept(30);
        int outputs=0,waits=0;
        var array=UUID.randomUUID();
        for(var arm:Arm.values()){
            var state=new Ledger[]{new Ledger(new Identity(array,arm,0),water,0,9,0,0)};
            var result=advance(state[0],1,30,only.amount(),only::payFor,x->state[0]=x);
            if(result==Result.WAIT_POWER)waits++;
            outputs+=state[0].buffer();
        }
        check(outputs==250&&waits==3&&only.amount()==0);
        var working=plan(lava,Arm.values()[0],0,9,1);
        check(advance(working,2,fee(lava,0),30,only::payFor,x->{})==Result.PRICE_LOCKED);
        for(int n:new int[]{25,29})check(advance(working,2,30,n,only::payFor,x->{})==Result.WAIT_POWER);
        check(advance(working,2,30,30,(c,actual)->false,x->{throw new AssertionError("failed payment committed");})==Result.WAIT_POWER);
        System.out.println("Real Orbit per-arm payment, fluid hold/cold and contention: "+checks+" checks");
    }
}
