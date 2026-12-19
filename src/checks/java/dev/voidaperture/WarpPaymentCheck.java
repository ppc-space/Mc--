package dev.voidaperture;

/** Uses the same reservation as FoldEnergy.tryWork. */
public final class WarpPaymentCheck {
    public static void main(String[] args)throws Exception{
        var b=new FoldEnergyBalance(6400);
        b.accept(4799);
        if(b.payFor(4800,()->{throw new AssertionError();})||b.amount()!=4799)throw new AssertionError("short");
        b.accept(801);
        if(b.payFor(4800,()->false)||b.amount()!=5600)throw new AssertionError("veto");
        try{b.payFor(4800,()->{throw new IllegalStateException();});throw new AssertionError();}
        catch(IllegalStateException expected){if(b.amount()!=5600)throw new AssertionError("exception");}
        if(!b.payFor(4800,()->!b.payFor(800,()->true))||b.amount()!=800)throw new AssertionError("nested");
        if(!b.payFor(800,()->true)||b.amount()!=0||b.payFor(800,()->true))throw new AssertionError("redeploy");
        System.out.println("Warp power: shortage, veto, exception, nested debit, redeployment passed");
        WarpGeometryCheck.run();
        dev.voidaperture.orbitprint.WarpOrderCheck.main(args);
    }
}
