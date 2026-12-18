package dev.voidaperture;

import java.util.Random;

public final class FoldEnergyCheck {
    private static int checks;
    private static void check(boolean ok) {
        if(!ok) throw new AssertionError("Failed check "+checks);
        checks++;
    }
    public static void main(String[] args){
        var a=new FoldEnergyBalance(800);
        var b=new FoldEnergyBalance(6400);
        var c=new FoldEnergyBalance(51200);
        check(!a.restore(-1)&&!a.restore(801)&&a.amount()==0);
        check(a.accept(-1)==0&&a.extract(-1)==0&&a.amount()==0);
        check(!a.payFor(1,()->{throw new AssertionError("zero balance started work");}));
        check(a.accept(900)==800&&a.accept(100)==0&&a.amount()==800);
        check(a.transferTo(a,400)==0&&a.amount()==800);
        check(a.transferTo(b,200)==200&&a.amount()+b.amount()==800);
        check(a.transferTo(b,Integer.MAX_VALUE)==600&&a.amount()==0&&b.amount()==800);
        check(b.restore(6400));
        check(!b.payFor(20,()->false)&&b.amount()==6400);
        check(!b.payFor(0,()->true)&&b.amount()==6400);
        try {
            b.payFor(20,()->{throw new IllegalStateException();});
            throw new AssertionError("exception lost");
        } catch(IllegalStateException expected) { check(b.amount()==6400); }
        check(b.payFor(5,()->!b.payFor(1,()->true)&&b.accept(12)==0&&b.extract(12)==0&&b.transferTo(c,12)==0));
        check(b.amount()==6395&&c.amount()==0);
        var random=new Random(20261217);
        for(var first:new FoldEnergyBalance[]{a,b,c}) for(var other:new FoldEnergyBalance[]{a,b,c}){
            if(first==other) continue;
            for(int i=0;i<1200;i++){
                int n=random.nextInt(first.capacity()+1), m=random.nextInt(other.capacity()+1);
                first.restore(n);other.restore(m);
                int req=random.nextInt(60000);
                int got=first.transferTo(other,req);
                check(got==Math.min(Math.min(n,req),other.capacity()-m));
                check(first.amount()==n-got&&other.amount()==m+got&&first.amount()+other.amount()==n+m);
                boolean useful=random.nextBoolean();
                int cost=random.nextInt(first.capacity()+2);
                int before=first.amount();
                boolean expect=useful&&cost>0&&cost<=before;
                check(first.payFor(cost,()->useful)==expect);
                check(first.amount()==before-(expect?cost:0));
            }
        }
        System.out.println("Fold 3-capacity conservation, bounds and rollback: "+checks+" checks");
    }
}
