package dev.voidaperture;

import java.util.Random;
import java.util.function.IntUnaryOperator;

public final class FoldGeneratorBudgetCheck{
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("check "+checks);checks++;}
    private static void reject(FoldGeneratorBudget.Snapshot state){
        try{FoldGeneratorBudget.restore(state);}catch(IllegalArgumentException invalid){checks++;return;}
        throw new AssertionError("allowed corrupted budget");
    }
    public static void main(String[] args){
        var rand=new Random(20261217);
        for(int lvl=1;lvl<=3;lvl++){
            check(FoldGeneratorBudget.rate(lvl)==(8<<(lvl-1)));
            check(FoldGeneratorBudget.cap(lvl)==(400<<(lvl-1)));
            for(int i=0;i<91;i++){
                var source=new FoldGeneratorBudget();
                for(int upgrade=2;upgrade<=lvl;upgrade++){
                    check(!source.upgrade(upgrade,()->false));
                    check(source.upgrade(upgrade,()->true));
                }
                int stock=1+rand.nextInt(40),total=stock*FoldGeneratorBudget.CHIP,delivered=0,returned=0;
                check(source.queue(stock,IntUnaryOperator.identity())==stock);
                source.running(true);
                check(source.generate(false)==0&&source.emit(false,800,x->{throw new AssertionError("disabled sink");})==0);
                check(!source.upgrade(lvl+1,()->{throw new AssertionError("unpaused upgrade");}));
                boolean allowOne=i%3==0;
                for(int tick=0;tick<140;tick++){
                    if(tick%9==0){source.running(false);returned+=source.reclaim(x->x>1&&allowOne?1:0);source.running(true);}
                    source.generate(tick%7!=3);
                    int accepted=tick%3==0?0:rand.nextInt(37);
                    delivered+=source.emit(true,800,x->Math.min(x,accepted));
                    var state=source.snapshot();
                    check(state.stored()>=0 && state.stored()<=FoldGeneratorBudget.cap(lvl));
                    check(total==delivered+returned*FoldGeneratorBudget.CHIP+state.stored()+state.remaining()
                            +state.queued()*FoldGeneratorBudget.CHIP);
                    if(tick%13==0)source=FoldGeneratorBudget.restore(state);
                }
            }
        }
        reject(new FoldGeneratorBudget.Snapshot(4,0,0,0,true));
        reject(new FoldGeneratorBudget.Snapshot(1,65,0,0,true));
        reject(new FoldGeneratorBudget.Snapshot(1,0,400,0,true));
        reject(new FoldGeneratorBudget.Snapshot(1,0,100,401,true));
        var b=new FoldGeneratorBudget();
        check(b.queue(100,in->b.queue(100,x->x)+in)==64);
        b.running(true);
        check(b.generate(true)==8);
        check(b.emit(true,7,x->b.emit(true,7,y->y))==0);
        check(b.snapshot().stored()==8&&b.snapshot().remaining()==392);
        System.out.println("Fixed-yield tiered generator escrow/conservation/restore: "+checks+" checks");
    }
}
