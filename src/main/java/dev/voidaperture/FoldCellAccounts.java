package dev.voidaperture;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A stack carries only a handle. All copies spend from the same owner-authenticated account. */
final class FoldCellAccounts {
    static final int CAP=800, MAX_ACCOUNTS=65536;
    private final Map<UUID,Account> accounts=new HashMap<>();
    private record Account(UUID owner,FoldEnergyBalance energy) {}
    record Entry(UUID id,UUID owner,int units) {}
    record Transfer(UUID handle,int units,int moved,boolean denied) {}
    Iterable<Entry> entries(){
        var out=new java.util.ArrayList<Entry>(accounts.size());
        accounts.forEach((id,a)->out.add(new Entry(id,a.owner,a.energy.amount())));
        return out;
    }
    boolean restore(Entry e){
        if(e==null || e.id==null || e.owner==null || e.units<=0 || e.units>CAP || accounts.size()>=MAX_ACCOUNTS)return false;
        var balance=new FoldEnergyBalance(CAP);
        balance.restore(e.units);
        return accounts.putIfAbsent(e.id,new Account(e.owner,balance))==null;
    }
    Transfer move(UUID owner,UUID handle,FoldEnergyBalance bank,boolean fromCell){
        if(owner==null||bank==null)return new Transfer(handle,0,0,true);
        if(handle==null){
            if(fromCell||bank.amount()==0)return new Transfer(null,0,0,false);
            if(accounts.size()>=MAX_ACCOUNTS)return new Transfer(null,0,0,true);
            var next=new Account(owner,new FoldEnergyBalance(CAP));
            var id=UUID.randomUUID();
            if(accounts.containsKey(id))return new Transfer(null,0,0,true);
            int n=bank.transferTo(next.energy,CAP);
            if(n<=0)return new Transfer(null,0,0,false);
            accounts.put(id,next);
            return new Transfer(id,n,n,false);
        }
        var account=accounts.get(handle);
        if(account==null||!account.owner.equals(owner))return new Transfer(handle,0,0,true);
        var cell=account.energy;
        int amount=fromCell?cell.transferTo(bank,CAP):bank.transferTo(cell,CAP);
        if(cell.amount()==0){accounts.remove(handle);return new Transfer(null,0,amount,false);}
        return new Transfer(handle,cell.amount(),amount,false);
    }
}
