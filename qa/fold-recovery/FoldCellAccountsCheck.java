package dev.voidaperture;

import java.util.UUID;
import java.util.Random;

public final class FoldCellAccountsCheck {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("check "+checks);checks++;}
    public static void main(String[] args){
        var random=new Random(20261217);
        var user=UUID.randomUUID();
        var stranger=UUID.randomUUID();
        for(int i=0;i<700;i++) {
            var index=new FoldCellAccounts();
            var one=new FoldEnergyBalance(800);
            var two=new FoldEnergyBalance(6400);
            int n=1+random.nextInt(800), reserve=random.nextInt(6401);
            one.accept(n);two.accept(reserve);
            var first=index.move(user,null,one,false);
            check(first.moved()==n&&first.units()==n&&first.handle()!=null&&one.amount()==0);
            var copy=first.handle();
            check(index.move(stranger,UUID.randomUUID(),one,true).denied()&&one.amount()==0);
            check(index.move(user,UUID.randomUUID(),one,false).denied()&&one.amount()==0);
            var reloaded=new FoldCellAccounts();
            for(var entry:index.entries()){
                check(reloaded.restore(entry));
                check(!reloaded.restore(entry));
            }
            int transferable=Math.min(n,two.capacity()-reserve);
            var consumed=reloaded.move(stranger,copy,two,true);
            check(consumed.moved()==transferable&&two.amount()==reserve+transferable&&consumed.units()==n-transferable);
            var repeat=reloaded.move(user,copy,one,true);
            check(repeat.moved()==n-transferable&&repeat.denied()==(n==transferable));
            check(one.amount()+two.amount()==n+reserve);
            check(reloaded.move(user,copy,one,true).denied()&&one.amount()+two.amount()==n+reserve);
            check(!reloaded.restore(new FoldCellAccounts.Entry(null,user,1)));
            check(!reloaded.restore(new FoldCellAccounts.Entry(UUID.randomUUID(),user,-1)));
            check(!reloaded.restore(new FoldCellAccounts.Entry(UUID.randomUUID(),user,801)));
        }
        System.out.println("Private cell ownership, shared-handle copy, saturation and restart: "+checks+" checks");
    }
}
