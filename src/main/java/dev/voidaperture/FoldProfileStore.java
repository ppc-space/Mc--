package dev.voidaperture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

/** Small compare-and-publish store. Malformed source, uncertain access and non-atomic filesystems are never overwritten. */
final class FoldProfileStore {
    static final String NAME="void-aperture-fold-recovery-profile.properties";

    private static final String LOCK_MARKER="void-aperture-fold-metering-required";
    private static final byte[] LOCK_BYTES="fold-metering:1\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    enum Kind { MISSING, READABLE, PROTECTED }
    record Read(Kind kind,byte[] bytes){
        Read {bytes=bytes==null?null:bytes.clone();}
        @Override public byte[] bytes(){return bytes==null?null:bytes.clone();}
        boolean same(Read r){return kind==r.kind&&Arrays.equals(bytes,r.bytes);}
    }
    private static final int MAX_BYTES=4096;
    private FoldProfileStore() {}
    static Read read(Path world) {
        Path file=world.resolve(NAME);
        if(!Files.isDirectory(world,LinkOption.NOFOLLOW_LINKS))return new Read(Kind.PROTECTED,null);
        try{
            if(!Files.exists(file,LinkOption.NOFOLLOW_LINKS))
                return new Read(Files.notExists(file,LinkOption.NOFOLLOW_LINKS)?Kind.MISSING:Kind.PROTECTED,null);
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return new Read(Kind.PROTECTED,null);
            try(var channel=FileChannel.open(file,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);
                var input=Channels.newInputStream(channel)){
                byte[] bytes=input.readNBytes(MAX_BYTES+1);
                return bytes.length>MAX_BYTES?new Read(Kind.PROTECTED,null):new Read(Kind.READABLE,bytes);
            }
        }catch(IOException|SecurityException failure){return new Read(Kind.PROTECTED,null);}
    }
    private static Path writeStage(Path world,byte[] newBytes)throws IOException{
        Path stage=Files.createTempFile(world,".fold-profile-",".staged");
        try{
            try(var tx=FileChannel.open(stage,StandardOpenOption.WRITE)){
                ByteBuffer view=ByteBuffer.wrap(newBytes);
                while(view.hasRemaining())tx.write(view);
                tx.force(true);
            }
            return stage;
        }catch(IOException|RuntimeException problem){dropStage(stage);throw problem;}
    }
    private static String sha(byte[] bytes){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static void exactBackup(Path world,Read expected) throws IOException{
        var saved=expected.bytes();
        var path=world.resolve(NAME+".before-"+sha(saved));
        if(Files.notExists(path,LinkOption.NOFOLLOW_LINKS)){
            Path stage=writeStage(world,saved);
            try{Files.createLink(path,stage);}finally{dropStage(stage);}
        }
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)
                || Files.size(path)!=saved.length || !Arrays.equals(Files.readAllBytes(path),saved))
            throw new IOException("Fold profile backup collision");
    }
    static boolean meterSealPresent(Path world){
        return !Files.notExists(world.resolve(LOCK_MARKER),LinkOption.NOFOLLOW_LINKS);
    }
    static boolean meterSealValid(Path world){
        var lock=world.resolve(LOCK_MARKER);
        try{
            return Files.isRegularFile(lock,LinkOption.NOFOLLOW_LINKS)&&Files.size(lock)==LOCK_BYTES.length
                    &&Arrays.equals(Files.readAllBytes(lock),LOCK_BYTES);
        }catch(IOException|SecurityException denied){return false;}
    }
    private static void ensureMeterSeal(Path world) throws IOException {
        var lock=world.resolve(LOCK_MARKER);
        if(!meterSealPresent(world)){
            var stage=writeStage(world,LOCK_BYTES);
            try{Files.createLink(lock,stage);}finally{dropStage(stage);}
        }
        if(!meterSealValid(world))
            throw new IOException("Fold metering seal cannot be verified");
    }
    /** Stage and fsync actual bytes first. An existing unknown file is never a permissible compare target. */
    static synchronized Read write(Path world,Read expected,FoldProfilePricing.Profile profile)throws IOException{
        if(expected.kind()==Kind.PROTECTED||expected.kind()==Kind.MISSING&&meterSealPresent(world)||!expected.same(read(world)))throw new IOException("Fold profile state changed or is protected");
        if(expected.kind()==Kind.READABLE && FoldProfilePricing.decide(expected.bytes(),true,
                FoldProfilePricing.Origin.EXISTING_OR_AMBIGUOUS,0).action()==FoldProfilePricing.Action.PROTECTED)
            throw new IOException("Invalid original Fold profile, preserving bytes");
        byte[] body=FoldProfilePricing.encode(profile);
        Path stage=writeStage(world,body);
        Path marker=world.resolve(NAME);
        try{
            if(expected.kind()==Kind.READABLE)exactBackup(world,expected);
            if(profile.flags()!=0 || meterSealPresent(world))ensureMeterSeal(world);
            if(!expected.same(read(world)))throw new IOException("Fold profile changed during publish");
            if(expected.kind()==Kind.MISSING){
                // A hard link is a one-step, no-clobber publish from the staged local inode.
                Files.createLink(marker,stage);
            }else{
                Files.move(stage,marker,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }
            // Directory durability on providers that support forcing directory metadata.
            try(var directory=FileChannel.open(world,StandardOpenOption.READ)){directory.force(true);}
            catch(IOException|UnsupportedOperationException unavailable){ /* relation still atomically published */ }
            var verified=read(world);
            if(!new Read(Kind.READABLE,body).same(verified))throw new IOException("Fold profile post-publish validation failed");
            return verified;
        }finally{dropStage(stage);}
    }
    private static void dropStage(Path stage){
        try{Files.deleteIfExists(stage);}catch(IOException|SecurityException retained){/* staged data never activates */}
    }
}
