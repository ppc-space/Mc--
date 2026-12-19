package dev.voidaperture;

import java.util.*;
import dev.voidaperture.orbit.OrbitShape.Arm;
import dev.voidaperture.orbit.OrbitOrders.Rule;

/** Uses the production catalog, fuel escrow, payment routine and order serialization without opening a world. */
public final class IndustryCheck {
    private static int n;
    static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static void machineLinks(){
        var power=SupplyMode.POWER;
        var feed=SupplyMode.FEED;
        var buffer=SupplyMode.BUFFER;
        require(SupplyMode.preferred(true,true,true)==power,"power first for banks and generators");
        require(SupplyMode.preferred(false,true,true)==feed,"materials into workshop");
        require(SupplyMode.preferred(false,false,false)==buffer,"old buffer");
        require(power.next(true,true)==buffer&&buffer.next(true,true)==feed&&feed.next(true,true)==power,"mode cycle");
        require(buffer.next(true,false)==power&&buffer.next(false,false)==buffer,"skip incompatible modes");
        for(int i=0;i<=64;i++)for(int count:new int[]{0,1,4,16,64})for(int per:new int[]{1,3,8,16}){
            int requested=SupplyMode.request(per,count,false,i,Rules.BATCH);
            require(requested==Math.min(8,Math.max(0,Math.min(64,count*per)-i)),"finite feed cap");
            require(SupplyMode.request(per,count,true,i,Rules.BATCH)==Math.min(8,64-i),"continuous feed cap");
        }
        var machine=new FoldEnergyBalance(SupplyMode.CAPACITY);
        var nearby=new FoldEnergyBalance(800);
        for(int i=0;i<=800;i++){
            machine.restore(i);
            nearby.restore(800-i);
            require(!machine.payWithBackup(800,nearby::payFor,()->false)&&machine.amount()==i&&nearby.amount()==800-i,
                    "failed work restores both balances");
            require(!machine.payWithBackup(801,nearby::payFor,()->{throw new AssertionError("underfunded");})
                    &&machine.amount()==i&&nearby.amount()==800-i,"underfunded operation");
            require(machine.payWithBackup(800,nearby::payFor,()->true)&&machine.amount()==0&&nearby.amount()==0,"combined payment");
        }
        require(machine.payWithBackup(0,nearby::payFor,()->true),"manual press");
        var gen=new FoldGeneratorBudget();
        gen.running(true);gen.queue(2,k->k);
        for(int i=0;i<100;i++){
            gen.generate(true);
            int moved=gen.emit(true,8,amount->{
                int remote=machine.accept(Math.min(amount,Math.max(0,12-machine.amount())));
                return remote+nearby.accept(amount-remote);
            });
            require(moved==8&&machine.amount()+nearby.amount()==8*(i+1),"no double emission");
        }
        require(machine.amount()==12&&nearby.amount()==788,"partial demand then adjacent fallback");
        for(int i=0;i<5;i++)require(nearby.transferTo(machine,SupplyMode.BANK_BATCH)==(i==4?148:160),"bounded bank route");
        require(machine.amount()==800&&nearby.amount()==0&&machine.transferTo(machine,160)==0,"no self charge");
        nearby.accept(20);
        require(nearby.transferTo(machine,160)==0&&nearby.amount()==20,"full receiver");
        for(int style=1;style<=16;style++){
            var decal=new Visuals.Decal(null,style);
            require(decal.base()==(style-1)%4+1&&decal.worm()==(style>=5&&style<=8),"decal families");
        }
    }
    public static void main(String[] args){
        machineLinks();
        var faces=new OutputSettings();
        for(int mask=0;mask<=127;mask++){
            faces.restore(mask);
            int expected=(mask&64)!=0?mask&63:0;
            require(faces.enabled()==expected,"persisted output faces");
            int[] seen={0};
            require(faces.next(i->{seen[0]|=1<<i;return false;})==-1&&seen[0]==expected,"skip full destinations");
            faces.toggle(6);require(faces.bits()==(mask^64),"master toggle preserves faces");
        }
        faces.restore(127);
        for(int i=0;i<18;i++)require(faces.next(v->true)==i%6,"rotate after acceptance");
        faces.toggle(0);require(faces.next(v->true)==1,"disabled face");
        require(OutputSettings.transfer(64,v->0,v->{throw new AssertionError("full target");})==0,"full");
        require(OutputSettings.transfer(64,v->24,v->{require(v==24,"simulation limit");return 9;})==9,"partial insert");
        require(OutputSettings.transfer(1000,v->550,v->0)==0,"rejected after simulation");
        require(OutputSettings.transfer(1000,v->550,v->480)==480,"partial fluid fill");
        require(OutputSettings.transfer(64,v->65,v->{throw new AssertionError("bad handler");})==0,"malformed target");
        var catalog=IndustryCatalog.JOBS;
        var outputs=new HashSet<String>();
        require(IndustryCatalog.ORES.size()==5&&IndustryCatalog.MACHINES.size()==8,"registry counts");
        for(var job:catalog){
            require(IndustryCatalog.MACHINES.contains(job.station()),"station");
            require(outputs.add(job.station()+"/"+job.output().id()),"unique route");
            require(job.inputs().stream().map(Industry.Part::id).distinct().count()==job.inputs().size(),"one slot per item");
            require(job.energy()<=800,"starter bank capacity");
            require(job.inputs().stream().noneMatch(p->p.id().equals("void_aperture:terminal_spatial_matter")),"no generic proof use");
            require(!job.output().id().matches(".*(singularity_core|terminal_projector|terminal_spatial_matter)"),"protected assembly");
            var bank=new FoldEnergyBalance(800);
            if(job.energy()>0){
                bank.accept(job.energy()-1);
                require(!bank.payFor(job.energy(),()->{throw new AssertionError("insufficient");}),"blocked");
                bank.accept(1);
                require(!bank.payFor(job.energy(),()->false)&&bank.amount()==job.energy(),"rollback");
                require(bank.payFor(job.energy(),()->true)&&bank.amount()==0,"charge once");
            }
        }
        require(catalog.size()==23,"machine route count");
        require(catalog.stream().filter(Industry.Job::fuel).count()==1&&FoldFuelGraph.minimumChipCostI()==436,"fuel graph");
        var gen=new FoldGeneratorBudget();gen.running(true);
        require(gen.queue(65,k->k)==64,"fuel cap");
        for(int i=0;i<50;i++)require(gen.generate(true)==8,"burn rate");
        require(gen.generate(true)==0&&gen.snapshot().queued()==63,"full buffer stops burn");
        var bank=new FoldEnergyBalance(800);
        gen=FoldGeneratorBudget.restore(gen.snapshot());
        for(int i=0;i<50;i++)require(gen.emit(true,100,bank::accept)==8,"emission rate");
        require(bank.amount()==400&&gen.snapshot().stored()==0,"single real chip");
        gen.running(false);require(gen.reclaim(i->i)==63&&gen.generate(true)==0,"unstarted fuel reclaim");
        var prog=new OrbitProgram();prog.setEnabled(true);
        prog.remember(Arm.E,"minecraft:iron_ingot",new Rule(6,180,0,0,false,false,false));
        var restored=new OrbitProgram();restored.load(prog.save());
        require(!restored.repeat(Arm.E,"minecraft:copper_ingot",0),"changed sample");
        require(restored.repeat(Arm.E,"minecraft:iron_ingot",0),"repeat after reload");
        require(restored.rule(Arm.E).remaining()==6&&restored.rule(Arm.E).budget()==180,"order values");
        require(!restored.repeat(Arm.E,"minecraft:iron_ingot",0),"do not overwrite pending work");
        System.out.println("Industry catalog, machine links, auto-output, metering, fuel and repeat orders: "+n+" checks passed");
    }
}
