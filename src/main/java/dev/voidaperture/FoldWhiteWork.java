package dev.voidaperture;

import java.util.function.BooleanSupplier;

/** Takes a single affordable commit at the production boundary, never a fee for unavailable work. */
final class FoldWhiteWork {
    private static final int BASE_COST=20;
    private FoldWhiteWork() {}
    @FunctionalInterface interface Charge {
        boolean commit(int fee,BooleanSupplier usefulStep);
    }
    static int cost(String item) {
        return Math.max(BASE_COST,FoldFuelGraph.floor(item,0));
    }
    static boolean advance(SingularityShape.Line line,int period,int fee,int available,Charge charge){
        if(period<1 || fee<1 || available<fee || line.count>=576 || line.progress<0)return false;
        // Funds must be present even while advancing, but are debited only once when the output is committed.
        if(line.progress+1<period)return line.produce(period);
        return charge.commit(fee,()->line.produce(period));
    }
}
