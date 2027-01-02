package dev.voidaperture.hollow;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;

@GameTestHolder("void_aperture")
@PrefixGameTestTemplate(false)
public final class RelicTests {
    public static net.minecraft.world.item.ItemStack receipt(net.minecraft.server.level.ServerLevel w,UUID owner){
        var finder=new FakePlayer(w,new GameProfile(owner,"CitySupplier"));
        if(HollowLedger.get(w).award(finder,ShardGenerator.FIRST)!=HollowGate.Result.FOUND)throw new AssertionError("relic");
        return finder.getInventory().removeItemNoUpdate(0);
    }
    @GameTest(template="va_empty",timeoutTicks=100)
    public static void independentRewards(GameTestHelper h){
        var w=h.getLevel().getServer().getLevel(HollowGate.KEY);
        var site=ShardGenerator.FIRST;
        var a=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"VisitorA"));
        var b=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"VisitorB"));
        var ledger=HollowLedger.get(w);
        h.assertTrue(!ledger.qualified(a.getUUID()),"fresh player");
        h.assertTrue(ledger.award(a,site)==HollowGate.Result.FOUND,"first claim");
        h.assertTrue(ledger.award(a,site)==HollowGate.Result.VISITED,"single claim per player");
        h.assertTrue(ledger.qualified(a.getUUID())&&!ledger.qualified(b.getUUID()),"personal scanner unlock");
        h.assertTrue(!ShardGenerator.available(w,a.getUUID(),site),"invalidate claimed target");
        h.assertTrue(!site.equals(ShardGenerator.nearest(w,site,a.getUUID())),"skip claimed site");
        h.assertTrue(site.equals(ShardGenerator.nearest(w,site,b.getUUID())),"second player still guided");
        h.assertTrue(ledger.award(b,site)==HollowGate.Result.FOUND,"independent second claim");
        h.assertTrue(!a.getInventory().getItem(0).getTag().equals(b.getInventory().getItem(0).getTag()),"unique receipts");
        h.succeed();
    }
}
