package dev.voidaperture.orbitprint;

import dev.voidaperture.orbit.OrbitRelocation;
import java.util.*;
import java.io.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;

/** Production data structures only. This runs without a client, server or save directory. */
public final class WarpOrderCheck {
    static int checks;
    static void require(boolean pass){if(!pass)throw new AssertionError("warp check "+(checks+1));checks++;}
    static void reject(Runnable r){
        try{r.run();}catch(IllegalArgumentException|IllegalStateException expected){checks++;return;}
        throw new AssertionError("accepted invalid transition");
    }
    static WarpBook round(WarpBook book)throws Exception{
        var bytes=new ByteArrayOutputStream();
        NbtIo.write(book.save(new CompoundTag()),new DataOutputStream(bytes));
        return WarpBook.load(NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
    }
    public static void main(String[] args)throws Exception{
        WarpLayoutCheck.main(args);
        UUID owner=UUID.randomUUID(),other=UUID.randomUUID();
        int[] bill={400,370,36,16,26,90,44,22,8,8,7,18,4,4,1,1};
        require(WarpOrder.BILL.stream().map(WarpOrder.Ingredient::id).distinct().count()==16);
        var initial=WarpOrder.fresh(owner);
        require(initial.empty()&&!initial.ready()&&initial.cost()==4800);
        reject(initial::deploy);reject(initial::recover);
        int[] partial=bill.clone();partial[0]=63;partial[15]=0;
        var waiting=initial.submit(partial);
        require(!waiting.empty()&&!waiting.ready());reject(waiting::deploy);
        int[] spare=new int[bill.length];Arrays.fill(spare,Integer.MAX_VALUE);
        var ready=waiting.submit(spare);
        require(waiting.count(0)==63&&initial.count(0)==0&&ready.ready());
        require(Arrays.equals(ready.amounts(),bill)&&Arrays.equals(ready.submit(spare).amounts(),bill));
        var built=ready.deploy();
        require(!built.ready()&&built.cost()==0&&Arrays.stream(built.amounts()).sum()==0);
        reject(built::deploy);reject(()->built.submit(spare));
        var sealed=built.recover();require(sealed.ready()&&sealed.cost()==800&&sealed.identity.equals(ready.identity));
        reject(sealed::recover);reject(()->sealed.submit(spare));
        int[] invalid=bill.clone();invalid[3]=-1;reject(()->waiting.submit(invalid));
        invalid[3]=17;reject(()->new WarpOrder(owner,initial.identity,initial.stage,invalid));
        reject(()->new WarpOrder(owner,initial.identity,built.stage,bill));
        var link=new BlockPos(-12,72,100);
        var book=new WarpBook();var entry=new WarpBook.Entry(waiting);
        book.record(link,entry);
        book=round(book);
        require(book.blocked(link)&&book.account(link,other)==null&&Arrays.equals(book.find(link).order.amounts(),partial));
        var saved=book.find(link);
        saved.order=built;saved.core=new BlockPos(17,63,-9);saved.printer=UUID.randomUUID();
        var active=round(book).find(link);
        require(active.core.equals(saved.core)&&active.printer.equals(saved.printer)&&active.order.stage==WarpOrder.Stage.DEPLOYED);
        var oldSite=new OrbitRelocation.Site("minecraft:overworld",active.core.asLong());
        var newSite=new OrbitRelocation.Site("minecraft:overworld",44);
        var auth=OrbitRelocation.initial(UUID.randomUUID(),owner,UUID.randomUUID(),oldSite);
        var moved=auth.seal(owner,oldSite,UUID.randomUUID(),true);
        require(moved!=auth&&moved.redeem(auth.world(),other,moved.token(),newSite,true)==moved);
        var redeemed=moved.redeem(auth.world(),owner,moved.token(),newSite,true);
        require(redeemed.active().equals(newSite)&&redeemed.redeem(auth.world(),owner,moved.token(),oldSite,true)==redeemed);
        saved.order=sealed;saved.core=null;saved.printer=null;
        var proof=new CompoundTag();proof.putString("id","void_aperture:orbit_printer_core");proof.putByte("Count",(byte)1);
        var token=new CompoundTag();token.putUUID("nonce",moved.token().nonce());
        var data=new CompoundTag();data.put("OrbitMove",token);proof.put("tag",data);saved.seal=proof;
        var back=round(book).find(link);
        require(back.seal.equals(proof)&&back.order.cost()==800&&back.order.identity.equals(initial.identity));
        saved.interrupted=true;require(round(book).find(link).locked());
        var bad=book.save(new CompoundTag());bad.getList("Orders",Tag.TAG_COMPOUND).getCompound(0).putIntArray("Held",bill);
        var frozen=WarpBook.load(bad);require(frozen.account(link,owner)==null&&frozen.save(new CompoundTag()).equals(bad));
        book.record(link,new WarpBook.Entry(WarpOrder.fresh(owner)));require(!round(book).blocked(link));
        var cycle=sealed;
        for(int i=0;i<100;i++){
            cycle=cycle.deploy().recover();
            require(cycle.identity.equals(initial.identity)&&cycle.cost()==800&&Arrays.stream(cycle.amounts()).sum()==0);
        }
        System.out.println("Warp material, seal, re-deploy and NBT checks: "+checks);
    }
}
