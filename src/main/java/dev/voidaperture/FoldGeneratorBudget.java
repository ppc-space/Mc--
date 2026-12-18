package dev.voidaperture;

import java.util.function.BooleanSupplier;
import java.util.function.IntUnaryOperator;

/** Pure fixed-yield chip escrow. There is no public fuel, block or world entry point in this source cut. */
final class FoldGeneratorBudget {
    static final int CHIP=400,MAX_QUEUE=64;
    private int tier=1,queued,remaining,stored;
    private boolean running,inside;
    record Snapshot(int tier,int queued,int remaining,int stored,boolean running) {}
    static int rate(int tier){ validateTier(tier);return 8<<(tier-1); }
    static int cap(int tier){ validateTier(tier);return 400<<(tier-1); }
    private static void validateTier(int tier){if(tier<1||tier>3)throw new IllegalArgumentException("generator tier");}
    Snapshot snapshot(){return new Snapshot(tier,queued,remaining,stored,running);}
    static FoldGeneratorBudget restore(Snapshot s) {
        validateTier(s.tier());
        if(s.queued()<0||s.queued()>MAX_QUEUE||s.remaining()<0||s.remaining()>=CHIP||s.stored()<0||s.stored()>cap(s.tier()))
            throw new IllegalArgumentException("generator escrow");
        var b=new FoldGeneratorBudget();
        b.tier=s.tier();b.queued=s.queued();b.remaining=s.remaining();b.stored=s.stored();b.running=s.running();
        return b;
    }
    void running(boolean desired){if(!inside)running=desired;}
    private int request(int max,IntUnaryOperator handler) {
        if(inside||max<=0)return 0;
        inside=true;
        try{
            int result=handler.applyAsInt(max);
            if(result<0||result>max)throw new IllegalArgumentException("inconsistent generator transfer");
            return result;
        }finally{inside=false;}
    }
    int queue(int available,IntUnaryOperator debitRealChips){
        int added=request(Math.min(available,MAX_QUEUE-queued),debitRealChips);
        queued+=added;return added;
    }
    int reclaim(IntUnaryOperator creditRealChips){
        if(running)return 0;
        int reclaimed=request(queued,creditRealChips);
        queued-=reclaimed;return reclaimed;
    }
    boolean upgrade(int next,BooleanSupplier payRealMaterials){
        if(running||inside||next!=tier+1||next>3)return false;
        inside=true;
        try{if(!payRealMaterials.getAsBoolean())return false;tier=next;return true;}
        finally{inside=false;}
    }
    int generate(boolean allowed){
        if(!allowed||inside||!running||stored>=cap(tier)||remaining==0&&queued==0)return 0;
        if(remaining==0){queued--;remaining=CHIP;}
        int n=Math.min(rate(tier),Math.min(remaining,cap(tier)-stored));
        remaining-=n;stored+=n;return n;
    }
    int emit(boolean allowed,int desired,IntUnaryOperator sink){
        if(!allowed||inside||!running)return 0;
        int delivered=request(Math.min(desired,Math.min(rate(tier),stored)),sink);
        stored-=delivered;return delivered;
    }
}
