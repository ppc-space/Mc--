import java.util.UUID;
import dev.voidaperture.orbit.OrbitShape.Arm;
import dev.voidaperture.orbit.OrbitProduction.*;
import dev.voidaperture.orbit.OrbitLedgerCodec;

class ConsoleLedgerCheck {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        UUID id=UUID.randomUUID();
        for(Arm arm:Arm.values())for(Medium m:Medium.values()){
            Sample sample=m==Medium.ITEM?new Sample(m,"minecraft:stone",64):new Sample(m,"minecraft:water",1);
            Ledger l=Ledger.fresh(new Identity(id,arm,0)).configure(sample);
            for(int i=0;i<40;i++)l=l.tick(l.port(),Gate.READY,i).next();
            check(l.buffer()==sample.batch()*4);
            check(l.retireSample(l.port(),Gate.READY).backing()==null);
            check(l.equals(OrbitLedgerCodec.load(OrbitLedgerCodec.save(l))));
            check(l.tick(l.port(),Gate.UNFORMED,40).state()==State.BLOCKED);
            var take=l.withdraw(l.port(),Gate.READY,l.buffer(),m==Medium.FLUID);
            check(take.removed()==l.buffer());
            check(sample.equals(take.next().retireSample(l.port(),Gate.READY).backing()));
        }
        System.out.println("PASS four arms, item/fluid ledger, codec, interruption, withdrawal and retirement");
    }
}
