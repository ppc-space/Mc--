package dev.voidaperture;

import com.mojang.datafixers.DataFixer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.WorldData;

/** Positive new-level evidence; inability to prove it always means existing/ambiguous. */
final class FoldWorldOrigin {
    private static final String[] HISTORY={"level.dat_old","region","entities","poi","DIM-1","DIM1","dimensions","data","playerdata","advancements","stats"};
    private static final Field PRIMARY_FIXER=field();
    private FoldWorldOrigin() {}
    private static Field field(){
        try{
            var found=Arrays.stream(PrimaryLevelData.class.getDeclaredFields()).filter(f->f.getType()==DataFixer.class).toList();
            if(found.size()==1 && found.get(0).trySetAccessible())return found.get(0);
        }catch(RuntimeException denied){ /* do not infer a fresh level */ }
        return null;
    }
    static FoldProfilePricing.Origin from(WorldData world,Path root) {
        boolean proven=false;
        if(world instanceof PrimaryLevelData level && !level.isInitialized() && PRIMARY_FIXER!=null)
            try{proven=PRIMARY_FIXER.get(level)==null;}catch(ReflectiveOperationException|RuntimeException denied){ /* protected */ }
        return inspect(proven,root);
    }
    static FoldProfilePricing.Origin inspect(boolean positiveConstructor,Path root){
        if(!positiveConstructor||!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))return FoldProfilePricing.Origin.EXISTING_OR_AMBIGUOUS;
        for(String name:HISTORY){
            var p=root.resolve(name);
            if(Files.notExists(p,LinkOption.NOFOLLOW_LINKS))continue;
            // Empty internal directories may already have been created by the boot sequence.
            if(name.equals("level.dat_old") || !Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))return FoldProfilePricing.Origin.EXISTING_OR_AMBIGUOUS;
            try(var files=Files.list(p)){if(files.findAny().isPresent())return FoldProfilePricing.Origin.EXISTING_OR_AMBIGUOUS;}
            catch(IOException|SecurityException denied){return FoldProfilePricing.Origin.EXISTING_OR_AMBIGUOUS;}
        }
        return FoldProfilePricing.Origin.PROVED_FRESH;
    }
}
