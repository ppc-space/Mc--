package dev.voidaperture.projection;

public final class ConditionerRecoveryCheck {
    private static int checks;
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Failed check "+checks);
        checks++;
    }
    private static void reject(int p, boolean paused) {
        try { ConditionerCycle.restore(p,paused); }
        catch(IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("accepted bad persisted job");
    }
    public static void main(String[] args) {
        check(ConditioningRecipe.COPPER==2&&ConditioningRecipe.STONE==1&&ConditioningRecipe.RESULT==2);
        check(ConditioningRecipe.ENERGY_PER_TICK==1&&ConditioningRecipe.TICKS==200);
        var cycle=new ConditionerCycle();
        check(cycle.toggle()&&cycle.paused()&&!cycle.step()&&cycle.progress()==0);
        var reload=ConditionerCycle.restore(0,true);
        for(int i=0;i<ConditioningRecipe.TICKS;i++) check(reload.progress()==0&&!reload.step()&&!reload.ready());
        check(reload.toggle()&&!reload.paused());
        for(int i=0;i<ConditioningRecipe.TICKS;i++){
            // The useful-tick supplier is not invoked by the power ledger when there is no charge.
            for(int idle=0;idle<4;idle++) check(reload.progress()==i&&!reload.ready());
            reload=ConditionerCycle.restore(i,false);
            check(reload.step()&&reload.progress()==i+1);
        }
        check(reload.ready()&&!reload.step()&&!reload.toggle());
        check(ConditionerCycle.restore(ConditioningRecipe.TICKS,false).ready());
        reject(-1,false);
        reject(ConditioningRecipe.TICKS+1,false);
        reject(ConditioningRecipe.TICKS,true);
        System.out.println("Conditioning phase, restart and malformed state checks: "+checks);
    }
}
