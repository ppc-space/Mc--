package dev.voidaperture.projection;

/** One escrowed input per machine; only paid, useful ticks can advance it once. */
final class ConditionerCycle {
    private int progress;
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
        if (p < 0 || p > ConditioningRecipe.TICKS || (p == ConditioningRecipe.TICKS && paused))
            throw new IllegalArgumentException("invalid conditioner state");
        var job = new ConditionerCycle();
        job.progress = p;
        job.paused = paused;
        return job;
    }
}
