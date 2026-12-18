package dev.voidaperture;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import static dev.voidaperture.FoldProfilePricing.*;

public final class FoldProfilePricingCheck {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("Failed check "+checks);checks++;}
    private static byte[] data(String s){return s.getBytes(StandardCharsets.UTF_8);}
    public static void main(String[] args) {
        var fresh=decide(null,false,Origin.PROVED_FRESH,31);
        check(fresh.action()==Action.INITIALIZE_FORMAL&&fresh.profile().price()==30);
        var absent=decide(null,false,Origin.EXISTING_OR_AMBIGUOUS,31);
        check(absent.action()==Action.KEEP_LEGACY&&absent.profile()==null);
        check(explicitUpgrade(absent,false,31).equals(absent));
        check(explicitUpgrade(absent,true,31).equals(fresh));
        for(var mode:Mode.values())for(int flags=0;flags<=31;flags++){
            String base="# generated\nversion = 1\nmode="+mode.name().toLowerCase(Locale.ROOT)+"\nflags="+flags+"\n";
            var missing=decide(data(base),true,Origin.EXISTING_OR_AMBIGUOUS,31);
            check(missing.action()==Action.ADD_MISSING_PRICE&&missing.profile().price()==30);
            check(missing.profile().flags()==flags&&missing.profile().mode()==mode);
            for(int price:new int[]{0,21,30,799,800}){
                var kept=decide(data(base+"orbitFluidBatch="+price+"\n"),true,Origin.PROVED_FRESH,31);
                check(kept.action()==Action.KEEP && kept.profile().price()==price);
                check(kept.equals(decide(encode(kept.profile()),true,Origin.EXISTING_OR_AMBIGUOUS,31)));
                var opted=explicitUpgrade(kept,true,31);
                check(opted.profile().price()==price);
                check(mode==Mode.LEGACY?opted.profile().mode()==Mode.FORMAL:opted.equals(kept));
            }
        }
        for(String bad:List.of("", "version=1\nmode=formal\n", "version=2\nmode=formal\nflags=31\n",
                "version=1\nmode=legacy\nflags=32\n", "version=1\nmode=trial\nflags=-1\n",
                "version=1\nmode=trial\nflags=1\nextra=9\n","version=1\nmode=trial\nflags=3\norbitFluidBatch=-1\n",
                "version=1\nmode=trial\nflags=3\norbitFluidBatch=801\n","version=1\nmode=trial\nflags=3\nflags=21\n",
                "version=1\nmode=trial\nflags=2\norbitFluidBatch=0\norbitFluidBatch=21\n")){
            var locked=decide(data(bad),true,Origin.PROVED_FRESH,31);
            check(locked.action()==Action.PROTECTED && locked.profile()==null && locked.equals(explicitUpgrade(locked,true,31)));
        }
        check(decide(null,true,Origin.PROVED_FRESH,31).action()==Action.PROTECTED);
        check(decide(new byte[]{(byte)0xA0},true,Origin.PROVED_FRESH,31).action()==Action.PROTECTED);
        for(int n:new int[]{0,25,29})check(!mayCommitFluid(30,n,250));
        check(!mayCommitFluid(30,30,249)&&mayCommitFluid(30,30,250));
        check(!mayCommitFluid(0,100,250)&&mayCommitFluid(21,21,250));
        System.out.println("Profile origin, integrity and tariff decisions: "+checks+" checks");
    }
}
