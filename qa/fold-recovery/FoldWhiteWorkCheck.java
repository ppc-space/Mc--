package dev.voidaperture;

import java.util.Random;

public final class FoldWhiteWorkCheck {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("Failed check "+checks);checks++;}
    public static void main(String[] args) {
        var line=new SingularityShape.Line();
        var bank=new FoldEnergyBalance(800);
        final int cost=FoldWhiteWork.cost(FoldFuelGraph.COAL), period=20;
        check(cost==20);
        check(FoldWhiteWork.cost(FoldFuelGraph.BLOCK)==108&&FoldWhiteWork.cost(FoldFuelGraph.ORE)==48);
        check(!FoldWhiteWork.advance(line,period,cost,0,(a,b)->{throw new AssertionError("unfunded debit");}));
        check(line.count==0&&line.progress==0&&bank.amount()==0);
        bank.accept(800);
        for(int i=0;i<period-1;i++){
            check(FoldWhiteWork.advance(line,period,cost,bank.amount(),(a,b)->{throw new AssertionError("early debit");}));
            check(line.count==0&&line.progress==i+1&&bank.amount()==800);
        }
        check(!FoldWhiteWork.advance(line,period,cost,19,bank::payFor));
        check(line.count==0&&line.progress==period-1&&bank.amount()==800);
        check(FoldWhiteWork.advance(line,period,cost,bank.amount(),bank::payFor));
        check(line.count==1&&line.progress==0&&bank.amount()==780);
        check(line.extract(0,1,true)==1&&line.count==1&&bank.amount()==780);
        check(line.extract(0,1,false)==1&&line.count==0&&bank.amount()==780);
        var random=new Random(20261217);
        for(int i=0;i<2200;i++){
            line.count=random.nextInt(577);
            line.progress=random.nextInt(period);
            int amount=random.nextInt(801);
            bank.restore(amount);
            int before=line.count, progress=line.progress;
            boolean result=FoldWhiteWork.advance(line,period,cost,bank.amount(),bank::payFor);
            boolean valid=amount>=cost&&before<576;
            boolean produces=valid&&progress==period-1;
            check(result==valid);
            check(line.count==before+(produces?1:0));
            check(line.progress==(valid?(progress+1)%period:progress));
            check(bank.amount()==amount-(produces?cost:0));
        }
        line.stop();
        check(line.progress==0);
        System.out.println("White useful-tick, affordability, capacity and one-charge checks: "+checks);
    }
}
