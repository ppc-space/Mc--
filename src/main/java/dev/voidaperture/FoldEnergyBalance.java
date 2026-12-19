package dev.voidaperture;

import java.util.function.BooleanSupplier;

/** Server-thread balance; reservations prevent spending the same units from nested operations. */
final class FoldEnergyBalance {
    private final int cap;
    private int amount;
    private boolean paying;

    FoldEnergyBalance(int cap) {
        if (cap < 0) throw new IllegalArgumentException("negative capacity");
        this.cap = cap;
    }
    int amount() { return amount; }
    int capacity() { return cap; }
    boolean restore(int number) {
        if (paying || number < 0 || number > cap) return false;
        amount = number;
        return true;
    }
    int accept(int incoming) {
        if (paying || incoming <= 0) return 0;
        int accepted = Math.min(incoming, cap - amount);
        amount += accepted;
        return accepted;
    }
    int extract(int requested) {
        if (paying || requested <= 0) return 0;
        int taken = Math.min(requested, amount);
        amount -= taken;
        return taken;
    }
    int transferTo(FoldEnergyBalance other, int requested) {
        if (paying || other == this || requested <= 0) return 0;
        int sent = other.accept(Math.min(amount, requested));
        amount -= sent;
        return sent;
    }
    interface Backup {boolean pay(int cost,BooleanSupplier work);}
    /** Reserve the machine's received power first. A failed local debit or job restores both balances. */
    boolean payWithBackup(int cost,Backup backup,BooleanSupplier work){
        if(paying||cost<0)return false;
        if(cost==0)return work.getAsBoolean();
        int local=Math.min(amount,cost);
        if(local==0)return backup.pay(cost,work);
        if(local==cost)return payFor(cost,work);
        return payFor(local,()->backup.pay(cost-local,work));
    }
    /** The callback must be part of this server-thread transaction and must not mutate on false. */
    boolean payFor(int cost, BooleanSupplier work) {
        if (paying || cost <= 0 || cost > amount) return false;
        paying = true;
        amount -= cost;
        boolean complete = false;
        try {
            complete = work.getAsBoolean();
            return complete;
        } finally {
            if (!complete) amount += cost;
            paying = false;
        }
    }
}
