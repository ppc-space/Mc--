package dev.voidaperture;

import net.minecraft.server.level.*;
import net.minecraft.network.chat.Component;
import java.util.*;

final class Journey {
    static String tip(String k){return switch(k){
        case "harvester"->"紧贴亮度至少 10 的发光方块。首片玻璃需累计 80 LE，约 200 秒。";
        case "well"->"棱镜送相位推演阵列。光口朝向同高度星轨，距离不超过 32 格。每束另耗 0.02 LE/t。";
        case "grow"->"晶片和相位载体成对送到空腔的相位推演阵列。";
        case "kettle"->"频基送偏振微格，频谱导基送星轨。";
        case "forge"->"相钨用于装备，空间稳定基体用于退火。";
        case "polar"->"一枚微分波谱频基释放 1600 LE，峰值 8 LE/t。";
        case "parallel"->"前四格放矿石。校准耗 100 LE，之后每 1200 刻产出。暂停清空产物后解除校准。";
        case "abyss"->"首格放湮虚子点火。保护每刻耗 2 LE。第二格放下界之星并确认后，吸收同主授权设备。";
        case "spectrum"->"使用频谱导基，右面接光。扫描 1200 刻取晶体，放置者领过碑奖则副产间隙物质，否则副产钻石。";
        case "anneal"->"三期物流可从星轨或已加入的折距货栈配送有效间隙物质，仅限空腔内运输。";
        case "logic"->"仅在空腔加工。三项核心构件用于合成阵列启动凭证。";
        case "merge"->"紧贴物品发送端，超出 4 件时扣 2 LE，一次最多运 16 件。";
        default->k.endsWith("2")?"玻璃加工后送锁光井。升级增加批量，尾单自动缩短时间。":k.endsWith("0")?"首格投入燃烧值至少 200 的燃料。每 40 点释放 1 LE，煤炭每块 40 LE。":"相邻或经洞供电。电池不互充，先供保护和生产。";
    };}
    static void deliver(ServerLevel w,R2Device d){
        if(d.line.owner==null)return;
        var owner=w.getServer().getPlayerList().getPlayer(d.line.owner);
        if(owner==null)return;
        for(var p:w.getServer().getPlayerList().getPlayers())if(p==owner||owner.isAlliedTo(p)){
            String key="VA_First_"+d.id();
            if(p.getPersistentData().getBoolean(key))continue;
            p.getPersistentData().putBoolean(key,true);
            p.sendSystemMessage(Component.literal("§b[虚空孔隙] §f").append(d.getDisplayName()).append(" · "+tip(d.id())));
        }
    }
}
