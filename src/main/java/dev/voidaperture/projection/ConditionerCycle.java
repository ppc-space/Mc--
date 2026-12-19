package dev.voidaperture.projection;

/** One escrowed input per machine; only paid, useful ticks can advance it once. */
final class ConditionerCycle {
    private int progress;
    private int remaining=ConditioningRecipe.RESULT;
    int remaining(){return remaining;}
    boolean deliver(int count){
        if(!ready()||count<=0||count>remaining)throw new IllegalArgumentException("invalid substrate debit");
        remaining-=count;
        return remaining==0;
    }
    private boolean paused;
    int progress() { return progress; }
    boolean paused() { return paused; }
    boolean ready() { return progress == ConditioningRecipe.TICKS; }
    boolean step() {
        if (paused || ready()) return false;
        progress++;
        return true;
    }
    boolean toggle() {
        if (ready()) return false;
        paused = !paused;
        return true;
    }
    static ConditionerCycle restore(int p, boolean paused) {
        return restore(p,paused,ConditioningRecipe.RESULT);
    }
    static ConditionerCycle restore(int p,boolean paused,int remaining){
        if(remaining<1||remaining>ConditioningRecipe.RESULT||remaining!=ConditioningRecipe.RESULT&&p!=ConditioningRecipe.TICKS)
            throw new IllegalArgumentException("invalid substrate escrow");
        if (p < 0 || p > ConditioningRecipe.TICKS || (p == ConditioningRecipe.TICKS && paused))
            throw new IllegalArgumentException("invalid conditioner state");
        var job = new ConditionerCycle();
        job.remaining=remaining;
        job.progress = p;
        job.paused = paused;
        return job;
    }
}
