package dev.voidaperture;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import static dev.voidaperture.FoldProfilePricing.*;

public final class FoldProfileStoreCheck {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("case "+checks);checks++;}
    private static void refused(Path root,FoldProfileStore.Read snapshot,Profile next)throws IOException {
        try{FoldProfileStore.write(root,snapshot,next);}catch(IOException expected){checks++;return;}
        throw new AssertionError("unsafe file published");
    }
    private static byte[] data(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static Path make(Path base,String name)throws IOException{return Files.createDirectory(base.resolve(name));}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("prepare-only-fold-config-");
        try{
            Path unmarked=make(root,"unmarked");
            check(FoldWorldOrigin.inspect(false,unmarked)==Origin.EXISTING_OR_AMBIGUOUS);
            check(FoldWorldOrigin.inspect(true,unmarked)==Origin.PROVED_FRESH);
            Files.writeString(unmarked.resolve("level.dat"),"test-only stand in");
            Path empty=make(unmarked,"playerdata");
            check(FoldWorldOrigin.inspect(true,unmarked)==Origin.PROVED_FRESH);
            Files.writeString(empty.resolve("test-data"),"old payload");
            check(FoldWorldOrigin.inspect(true,unmarked)==Origin.EXISTING_OR_AMBIGUOUS);
            Files.delete(empty.resolve("test-data"));
            Files.createDirectory(unmarked.resolve("level.dat_old"));
            check(FoldWorldOrigin.inspect(true,unmarked)==Origin.EXISTING_OR_AMBIGUOUS);

            Path stage=make(root,"stage");
            var missing=FoldProfileStore.read(stage);
            check(missing.kind()==FoldProfileStore.Kind.MISSING&&!FoldProfileStore.meterSealPresent(stage));
            check(decideInstalled(null,false,false,true).action()==Action.KEEP_LEGACY);
            var manual=new Profile(Mode.TRIAL,3,0);
            var paid=new Profile(Mode.FORMAL,7,21);
            var zero=FoldProfileStore.write(stage,missing,manual);
            check(FoldProfileStore.meterSealPresent(stage)&&FoldProfileStore.meterSealValid(stage));
            var file=stage.resolve(FoldProfileStore.NAME);
            check(Arrays.equals(zero.bytes(),encode(manual))&&Arrays.equals(zero.bytes(),Files.readAllBytes(file)));
            byte[] external=zero.bytes();
            external[0]=0;
            check(Arrays.equals(zero.bytes(),encode(manual)));
            refused(stage,missing,paid);
            var restoredZero=decideInstalled(FoldProfileStore.read(stage).bytes(),true,true,true);
            check(restoredZero.action()==Action.KEEP&&restoredZero.profile().price()==0&&restoredZero.profile().flags()==3);
            var next=FoldProfileStore.write(stage,zero,paid);
            check(Arrays.equals(next.bytes(),encode(paid)));
            try(var children=Files.list(stage)){
                var backups=children.filter(x->x.getFileName().toString().contains(".before-")).toList();
                check(backups.size()==1&&Arrays.equals(Files.readAllBytes(backups.get(0)),encode(manual)));
            }
            refused(stage,zero,manual);
            byte[] corrupt=data("version=1\nmode=trial\nflags=3\norbitFluidBatch=1\norbitFluidBatch=22\n");
            Files.write(file,corrupt);
            var suspicious=FoldProfileStore.read(stage);
            check(decideInstalled(suspicious.bytes(),true,true,true).action()==Action.PROTECTED);
            refused(stage,suspicious,paid);
            check(Arrays.equals(Files.readAllBytes(file),corrupt));
            Files.delete(file);
            check(FoldProfileStore.read(stage).kind()==FoldProfileStore.Kind.MISSING&&FoldProfileStore.meterSealPresent(stage));
            check(decideInstalled(null,false,true,true).action()==Action.PROTECTED);
            refused(stage,FoldProfileStore.read(stage),manual);
            check(FoldProfileStore.read(stage).kind()==FoldProfileStore.Kind.MISSING);
            check(decideInstalled(encode(manual),true,true,false).action()==Action.PROTECTED);

            Path linked=make(root,"link-to-unrelated");
            Path unrelated=Files.writeString(root.resolve("not-a-world-file"),"keep me");
            Files.createSymbolicLink(linked.resolve(FoldProfileStore.NAME),unrelated);
            check(FoldProfileStore.read(linked).kind()==FoldProfileStore.Kind.PROTECTED);
            refused(linked,FoldProfileStore.read(linked),manual);
            check(Files.readString(unrelated).equals("keep me"));
            Path oversized=make(root,"oversized");
            Files.write(oversized.resolve(FoldProfileStore.NAME),new byte[8192]);
            check(FoldProfileStore.read(oversized).kind()==FoldProfileStore.Kind.PROTECTED);
            refused(oversized,FoldProfileStore.read(oversized),manual);
            check(Files.size(oversized.resolve(FoldProfileStore.NAME))==8192L);
            System.out.println("Temporary-file atomic profile, backup, legacy evidence and anti-downgrade seal: "+checks+" checks");
        }finally{
            try(var paths=Files.walk(root)){
                for(Path p:paths.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);
            }
        }
    }
}
