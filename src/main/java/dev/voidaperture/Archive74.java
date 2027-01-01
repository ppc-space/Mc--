package dev.voidaperture;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;

/** Per-world research, keyed by player identity rather than a particular item or player entity. */
public final class Archive74 extends SavedData {
    private static final String KEY="void_aperture_ruin_archive";
    private record Page(String name,String site,String cost,String effect){}
    // Index is also the on-disk bit number. Append new pages without reordering.
    private static final Page[] PAGES={
        new Page("谐振塔","研究船舰桥","2 枚折光晶片","光谐振星轨扫描提速 25%"),
        new Page("退火工坊","天衡遗城高层档案室","4 枚隙铁锭","空间应力退火炉节能 25%"),
        new Page("导航阵列","天环东接驳站或观测塔","2 枚紫水晶碎片","持光导器潜行右击空气返回盆地入口")
    };
    private final Map<UUID,Integer> pages=new HashMap<>();
    private Archive74(){}

    private static Archive74 get(ServerPlayer p){
        return p.serverLevel().getServer().overworld().getDataStorage()
            .computeIfAbsent(Archive74::read,Archive74::new,KEY);
    }
    private static Archive74 read(CompoundTag root){
        var book=new Archive74();
        for(Tag tag:root.getList("Players",Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)tag;
            if(entry.hasUUID("Id"))book.pages.merge(entry.getUUID("Id"),entry.getInt("Pages"),(a,b)->a|b);
        }
        return book;
    }
    @Override public CompoundTag save(CompoundTag root){
        var list=new ListTag();
        pages.forEach((id,mask)->{
            var entry=new CompoundTag();
            entry.putUUID("Id",id);
            entry.putInt("Pages",mask);
            list.add(entry);
        });
        root.put("Players",list);
        return root;
    }
    public static boolean knows(ServerPlayer p,int kind){
        return kind>=0&&kind<PAGES.length&&(get(p).pages.getOrDefault(p.getUUID(),0)&(1<<kind))!=0;
    }
    public static void learn(ServerPlayer p,int kind){
        if(kind<0||kind>=PAGES.length)return;
        var book=get(p);
        UUID id=p.getUUID();
        int mask=book.pages.getOrDefault(id,0),bit=1<<kind;
        boolean fresh=(mask&bit)==0;
        if(fresh){
            book.pages.put(id,mask|bit);
            book.setDirty();
            p.playNotifySound(SoundEvents.PLAYER_LEVELUP,SoundSource.PLAYERS,.45f,1.45f);
        }
        Page page=PAGES[kind];
        p.sendSystemMessage(Component.literal((fresh?"§b新收录图纸 · ":"§7已收录图纸 · ")+page.name));
        p.sendSystemMessage(Component.literal("主手持 §e"+page.cost+"§r 右击已点亮的遗迹空间锚。"));
        p.sendSystemMessage(Component.literal("§b半径 32 格内§r · "+page.effect));
        if(fresh&&EyeCore.qualified(p))p.sendSystemMessage(Component.literal("§d三张图纸已集齐 · 在空腔手持物质蓝图追踪空腔之眼，携带三枚折光晶体。"));
        if(fresh)p.sendSystemMessage(Component.literal("§7手持物质蓝图对空右击可查看个人图鉴。"));
    }
    public static void journal(ServerPlayer p){
        if(EyeCore.qualified(p))p.sendSystemMessage(Component.literal("§d手持蓝图追踪空腔之眼 · 天衡遗城北侧阶梯通往深层。三镜各需一枚折光晶体，超时不退。"));
        if(EyeCore.qualified(p))p.sendSystemMessage(Component.literal("§b工业基地 · 在同一座锚修复三项设施。物质蓝图右击锚预览重建，示波器查看总览。建成四期轨道接驳港后用光导器连接穹轨。"));
        int mask=get(p).pages.getOrDefault(p.getUUID(),0)&((1<<PAGES.length)-1);
        p.sendSystemMessage(Component.literal("§b遗迹图鉴  "+Integer.bitCount(mask)+" / "+PAGES.length+"  §7共享半径 32 格"));
        for(int i=0;i<PAGES.length;i++){
            Page page=PAGES[i];
            String status=(mask&(1<<i))!=0?"§a已收录":"§7待探索";
            p.sendSystemMessage(Component.literal(status+" §f"+page.name+" §7· "+page.site));
            p.sendSystemMessage(Component.literal("  §e"+page.cost+" §7· §f"+page.effect));
        }
        p.sendSystemMessage(Component.literal("§7收录后，主手持对应材料右击已点亮的遗迹空间锚即可修复。"));
    }
}
