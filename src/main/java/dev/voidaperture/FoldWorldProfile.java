package dev.voidaperture;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** World-scoped recipe and metering selection. Never infer an upgrade from an old level. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class FoldWorldProfile {
    public static final int ENERGY=1,PROCESS=2,STRUCTURES=4,GENERATOR=8,SURVIVAL=16;
    private static final int WIRED=ENERGY|PROCESS|STRUCTURES;
    private static final int INDUSTRIAL=WIRED|GENERATOR|SURVIVAL;
    public static boolean industry(ServerLevel level){
        var s=level==null?null:WORLDS.get(level.getServer());
        if(s==null||s.decision.action()!=FoldProfilePricing.Action.KEEP)return false;
        var p=s.decision.profile();
        return p!=null&&p.mode()==FoldProfilePricing.Mode.FORMAL && p.flags()==INDUSTRIAL;
    }
    private static FoldProfilePricing.Profile industrialProfile(){
        return new FoldProfilePricing.Profile(FoldProfilePricing.Mode.FORMAL,INDUSTRIAL,FoldProfilePricing.DEFAULT_PRICE);
    }
    private static final Map<MinecraftServer,State> WORLDS=new ConcurrentHashMap<>();
    private record Options(int bits,int price) {}
    private record Approval(String actor,String token,long expiry,FoldProfileStore.Read expected,FoldProfilePricing.Profile next) {}
    private static final class State{
        final Path root;
        final FoldProfilePricing.Origin origin;
        final Options requested;
        volatile FoldProfileStore.Read bytes;
        volatile FoldProfilePricing.Decision decision;
        volatile boolean sealed;
        Approval approval; // server thread only
        State(Path root,FoldProfileStore.Read bytes,FoldProfilePricing.Origin origin,Options requested){
            this.root=root;this.bytes=bytes;this.origin=origin;this.requested=requested;
            decide(bytes);
        }
        void decide(FoldProfileStore.Read current){
            bytes=current;
            sealed|=FoldProfileStore.meterSealPresent(root);
            // Only prepare() can initialize a positively identified fresh level.
            decision=FoldProfilePricing.decideInstalled(current.bytes(),current.kind()!=FoldProfileStore.Kind.MISSING,
                    sealed,!sealed || FoldProfileStore.meterSealValid(root));
        }
    }
    private FoldWorldProfile() {}
    private static Options launchOptions(){
        int bits=(Boolean.getBoolean("va.foldEnergy")?ENERGY:0) |
                (Boolean.getBoolean("va.experimentalProcess")?PROCESS:0) |
                (Boolean.getBoolean("va.experimentalStructurePower")?STRUCTURES:0) |
                (Boolean.getBoolean("va.experimentalGenerator")?GENERATOR:0) |
                (Boolean.getBoolean("va.foldSurvival")?SURVIVAL:0);
        int liquid=Integer.getInteger("va.orbitFluidBatchCost",0);
        if(liquid<0||liquid>FoldProfilePricing.MAX_PRICE)liquid=0;
        return new Options(bits,liquid);
    }
    @SubscribeEvent public static void prepare(ServerAboutToStartEvent event){
        var server=event.getServer();
        var root=server.getWorldPath(LevelResource.ROOT).normalize();
        var read=FoldProfileStore.read(root);
        var origin=FoldWorldOrigin.from(server.getWorldData(),root);
        var state=new State(root,read,origin,launchOptions());
        WORLDS.put(server,state);
        if(state.decision.action()==FoldProfilePricing.Action.ADD_MISSING_PRICE){
            save(state,state.decision.profile());
        }else if(state.decision.action()==FoldProfilePricing.Action.KEEP_LEGACY
                && origin==FoldProfilePricing.Origin.PROVED_FRESH && read.kind()==FoldProfileStore.Kind.MISSING
                && state.requested.bits()==0 && !Boolean.getBoolean("va.legacyRecipes")){
            save(state,industrialProfile());
        }else if(state.decision.action()==FoldProfilePricing.Action.KEEP_LEGACY
                && origin==FoldProfilePricing.Origin.PROVED_FRESH && read.kind()==FoldProfileStore.Kind.MISSING
                && state.requested.bits()!=0){
            // Explicit legacy test flags once, and only for positively fresh world. Cool reboots retain the exact profile.
            save(state,new FoldProfilePricing.Profile(FoldProfilePricing.Mode.TRIAL,state.requested.bits(),state.requested.price()));
        }else if(state.decision.action()==FoldProfilePricing.Action.KEEP && state.decision.profile().flags()!=0 && !state.sealed){
            save(state,state.decision.profile());
        }
        VoidAperture.LOG.info("Fold profile initialized; policy={} origin={} {}",
                state.decision.action(),state.origin,shortDescription(state));
    }
    @SubscribeEvent public static void unload(ServerStoppedEvent event){WORLDS.remove(event.getServer());}
    private static boolean save(State state,FoldProfilePricing.Profile next){
        try{
            state.decide(FoldProfileStore.write(state.root,state.bytes,next));
            return state.decision.action()==FoldProfilePricing.Action.KEEP;
        }catch(IOException|RuntimeException skipped){
            state.bytes=FoldProfileStore.read(state.root);
            state.sealed|=FoldProfileStore.meterSealPresent(state.root);
            state.decision=new FoldProfilePricing.Decision(FoldProfilePricing.Action.PROTECTED,null);
            VoidAperture.LOG.warn("Fold profile save refused or interrupted; not changing an uncertain permission",skipped);
            return false;
        }
    }
    public static boolean active(ServerLevel level,int capability) {
        return level!=null && active(level.getServer(),capability);
    }
    static boolean active(MinecraftServer server,int capability){
        if(server==null || (capability&~WIRED)!=0 || capability==0)return false;
        var state=WORLDS.get(server);
        if(state==null || state.decision.action()!=FoldProfilePricing.Action.KEEP)return false;
        var profile=state.decision.profile();
        return profile!=null && (profile.flags()&ENERGY)!=0 && (profile.flags()&capability)==capability;
    }
    static boolean requested(ServerLevel level,int capability){
        if(level==null)return false;
        var state=WORLDS.get(level.getServer());
        if(state==null||state.decision.action()!=FoldProfilePricing.Action.KEEP)return false;
        var p=state.decision.profile();
        return p!=null&&(p.flags()&capability)==capability;
    }
    static int orbitFluidPrice(ServerLevel level){
        var state=level==null?null:WORLDS.get(level.getServer());
        var profile=state==null?null:state.decision.profile();
        return profile!=null&&state.decision.action()==FoldProfilePricing.Action.KEEP?profile.price():0;
    }
    /** If past survival activity is recorded, switching off launch flags cannot restore free outputs. */
    static boolean forbidUnmetered(ServerLevel level){
        var state=level==null?null:WORLDS.get(level.getServer());
        if(state==null || state.decision.action()==FoldProfilePricing.Action.PROTECTED
                || state.decision.action()==FoldProfilePricing.Action.ADD_MISSING_PRICE)return true;
        return state.sealed || requested(level,SURVIVAL);
    }
    private static String shortDescription(State s){
        var profile=s.decision.profile();
        return profile==null ? s.decision.action().name().toLowerCase(Locale.ROOT)
                : profile.mode().name().toLowerCase(Locale.ROOT)+" / flags "+profile.flags()+" / "+profile.price()+" Fold / 250mB";
    }
    private static String actor(CommandSourceStack source){
        return source.getEntity()==null?"console:"+source.getTextName():source.getEntity().getUUID().toString();
    }
    private static int note(CommandSourceStack s,String message){
        s.sendSuccess(()->Component.literal(message),false);return 1;
    }
    private static int preview(CommandSourceStack source,boolean trial){
        var world=WORLDS.get(source.getServer());
        if(world==null||!source.getServer().isSameThread())return 0;
        // Re-read exact original before showing the opt-in. Do not resume using an out-of-band edit.
        if(!world.bytes.same(FoldProfileStore.read(world.root)))return note(source,"配置已变化；请先正常重启验证。");
        FoldProfilePricing.Profile target=null;
        if(trial){
            if(world.decision.action()==FoldProfilePricing.Action.KEEP_LEGACY && world.requested.bits()!=0)
                target=new FoldProfilePricing.Profile(FoldProfilePricing.Mode.TRIAL,world.requested.bits(),world.requested.price());
        }else{
            var existing=world.decision.profile();
            var step=FoldProfilePricing.explicitUpgrade(world.decision,true,WIRED|(existing==null?0:existing.flags()));
            if(step.action()==FoldProfilePricing.Action.INITIALIZE_FORMAL)target=step.profile();
        }
        if(target==null)return note(source,"当前配置不允许这次转换，保持原状。已保存的试验档不能重选参数。");
        var a=new Approval(actor(source),UUID.randomUUID().toString(),source.getServer().getTickCount()+1200L,world.bytes,target);
        world.approval=a;
        return note(source,"预览："+target.mode()+" · 能源功能 "+target.flags()+" · "+target.price()+" 折向能/250mB。发电与燃芯仍受单独限制。确认：/va energy confirm "+a.token());
    }
    private static int industrialPreview(CommandSourceStack source){
        State s=WORLDS.get(source.getServer());
        if(s==null||s.decision.action()==FoldProfilePricing.Action.PROTECTED
                ||!s.bytes.same(FoldProfileStore.read(s.root)))return note(source,"配置异常或已变化，未修改。");
        if(industry(source.getLevel()))return note(source,"当前世界已启用工业模式。");
        var a=new Approval(actor(source),UUID.randomUUID().toString(),source.getServer().getTickCount()+1200L,s.bytes,industrialProfile());
        s.approval=a;
        return note(source,"将切换本世界至工业配方，并开启结构计费、调质与发电，流体每 250 mB 收 30 点。请先备份。60 秒内确认 /va energy confirm "+a.token());
    }
    private static int confirm(CommandSourceStack source,String token){
        var world=WORLDS.get(source.getServer());
        if(world==null||!source.getServer().isSameThread())return 0;
        var a=world.approval;
        if(a==null||!a.actor().equals(actor(source))||!a.token().equals(token)
                ||source.getServer().getTickCount()>a.expiry())return note(source,"确认无效或已超时；没有修改存档。");
        world.approval=null;
        if(!a.expected().same(world.bytes)||!a.expected().same(FoldProfileStore.read(world.root)))
            return note(source,"预览后文件有变化；为保护存档未修改。");
        boolean done=save(world,a.next());
        FoldProfileWire.refresh(source.getServer());
        return note(source,done?"已保留并确认世界折向能配置："+shortDescription(world)
                :"未能保存安全配置；禁止未计费产出，请检查本世界文件。");
    }
    static void commands(LiteralArgumentBuilder<CommandSourceStack> va){
        va.then(literal("energy").requires(s->s.hasPermission(2))
                .then(literal("status").executes(c->{
                    var state=WORLDS.get(c.getSource().getServer());
                    return state==null?0:note(c.getSource(),"折向能："+shortDescription(state)+(industry(c.getSource().getLevel())?" · 工业模式":" · 旧版配方，可用 /va energy industry 预览升级"));
                }))
                .then(literal("industry").executes(c->industrialPreview(c.getSource())))
                .then(literal("migrate").executes(c->preview(c.getSource(),false)))
                .then(literal("trial").executes(c->preview(c.getSource(),true)))
                .then(literal("confirm").then(argument("id",StringArgumentType.word())
                        .executes(c->confirm(c.getSource(),StringArgumentType.getString(c,"id"))))));
    }
}
