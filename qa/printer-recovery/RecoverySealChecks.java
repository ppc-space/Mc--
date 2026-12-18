package dev.voidaperture;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Standalone format/quarantine check. Does not open a Minecraft world or start Forge. */
final class RecoverySealChecks {
    private static int assertions;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);assertions++;}
    public static void main(String... args)throws Exception{
        var u=new UUID(41,4096);var other=new UUID(42,8192);var proof="C"+new UUID(43,12288);
        var legacy=new PrinterRecovery.Seal(BuildPrinter.Kind.ORBIT,20,-4106,u,other,1,proof,"f".repeat(64));
        var compact=new PrinterRecovery.Seal(BuildPrinter.Kind.ORBIT,30,-4106,u,other,1,proof,"f".repeat(64));
        var dir=Files.createTempDirectory("va-recovery-seal-check-");
        Path p=dir.resolve("site.pending");
        try{
            check(PrinterRecovery.Seal.parse(legacy.line()).equals(legacy),"canonical old layout survives");
            check(PrinterRecovery.Seal.parse(compact.line()).equals(compact),"canonical compact layout survives");
            check(!legacy.line().equals(compact.line()),"templates produce different clean records");
            check(!PrinterRecovery.endsIn(p,legacy),"missing journal cannot claim clean");
            Files.writeString(p,"BEGIN ORBIT 20\nINTENT one block\nPLACED one block\n");
            check(!PrinterRecovery.endsIn(p,legacy),"settled running placement is not clean");
            Files.writeString(p,legacy.line(),StandardCharsets.UTF_8,StandardOpenOption.APPEND);
            check(!PrinterRecovery.endsIn(p,legacy),"partial/torn checkpoint refused");
            Files.writeString(p,"\n",StandardCharsets.UTF_8,StandardOpenOption.APPEND);
            check(PrinterRecovery.endsIn(p,legacy),"explicit line at end only");
            check(!PrinterRecovery.endsIn(p,compact),"V2 tail never admits V3");
            Files.writeString(p,"RESUME2 "+other+"\n",StandardCharsets.UTF_8,StandardOpenOption.APPEND);
            check(!PrinterRecovery.endsIn(p,legacy),"consumed checkpoint cannot be replayed");
            check(PrinterRecovery.Seal.parse(legacy.line()+" ")==null,"trailing data rejected");
            check(PrinterRecovery.Seal.parse(legacy.line().replace(" 20 "," 020 "))==null,"noncanonical parsing rejected");
            check(PrinterRecovery.Seal.parse(legacy.line().replace(" 1 C"," -1 C"))==null,"negative count refused");
            check(PrinterRecovery.Seal.parse(legacy.line().replace(" 1 C"," 4097 C"))==null,"over-limit count refused");
            check(PrinterRecovery.Seal.parse(legacy.line().replace("C"+new UUID(43,12288),"X"+new UUID(43,12288)))==null,
                "unrecognized witness rejected");
            System.out.println("VA RECOVERY SEAL PASS assertions="+assertions);
        }finally{Files.deleteIfExists(p);Files.deleteIfExists(dir);}
    }
}
