package dev.voidaperture;

import dev.voidaperture.orbit.OrbitProduction;
import dev.voidaperture.orbit.OrbitProduction.Ledger;
import dev.voidaperture.orbit.OrbitProduction.Medium;
import dev.voidaperture.orbit.OrbitProduction.Sample;
import dev.voidaperture.orbit.OrbitProduction.State;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One exact bank transaction and one ledger state per authorized arm. No ownership or loading checks are bypassed. */
final class FoldOrbitWork {
    enum Result { NO_WORK, PRICE_LOCKED, WAIT_POWER, ADVANCED, PRODUCED }
    @FunctionalInterface interface Charge { boolean commit(int fee,BooleanSupplier usefulWork); }
    private FoldOrbitWork() {}
    static int fee(Sample sample,int fluidPrice){
        if(sample==null)return 0;
        return sample.medium()==Medium.FLUID?(fluidPrice>0&&fluidPrice<=FoldProfilePricing.MAX_PRICE?fluidPrice:0)
                :Math.max(30,FoldFuelGraph.floor(sample.key(),0));
    }
    static Result advance(Ledger ledger,long now,int fee,int available,Charge charge,Consumer<Ledger> install) {
        var expected=ledger.tick(ledger.port(),OrbitProduction.Gate.READY,now);
        if(expected.state()!=State.ADVANCED && expected.state()!=State.PRODUCED)return Result.NO_WORK;
        if(fee<=0)return Result.PRICE_LOCKED;
        if(available<fee)return Result.WAIT_POWER;
        if(ledger.sample().medium()==Medium.FLUID&&!FoldProfilePricing.mayCommitFluid(fee,available,
                ledger.sample().capacity()-ledger.buffer()))return Result.NO_WORK;
        if(expected.state()==State.ADVANCED){install.accept(expected.next());return Result.ADVANCED;}
        return charge.commit(fee,()->{install.accept(expected.next());return true;})?Result.PRODUCED:Result.WAIT_POWER;
    }
}
