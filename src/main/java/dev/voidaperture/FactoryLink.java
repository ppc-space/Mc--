package dev.voidaperture;

import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.entity.*;

final class FactoryLink {
    static final String[] LABEL={"普通","折光能","物品","统储"};
    record End(ServerLevel world,Anchor anchor){
        ApertureManager data(){return ApertureManager.get(world);}
        boolean valid(){return !data().locked()&&data().find(anchor.id)==anchor&&data().ready(world,anchor);}
        String address(){return world.dimension().location().getPath()+" "+anchor.wall.pos().toShortString();}
        R2Device machine(){return FactoryIO.core(world,anchor.wall.pos());}
        BaseContainerBlockEntity node(){return FactoryIO.node(world,anchor.wall.pos());}
        boolean may(ServerPlayer p){return valid()&&p.mayBuild()&&p.getUUID().equals(anchor.owner)&&world.mayInteract(p,anchor.wall.pos())
            &&(machine()==null||machine().line.edit(p))&&anchor.peer==null&&!anchor.worm()&&!anchor.stocked()&&anchor.mode==SupplyMode.BUFFER;}
    }
    record Draft(End from,End to,int kind,long until,long version,long targetVersion){}
    static final Map<ServerPlayer,Draft> drafts=new WeakHashMap<>();
    static End lookup(ServerLevel w,Anchor a){
        if(a.channel==0){
            var b=ApertureManager.get(w).peer(a);return b==null?null:new End(w,b);
        }
        for(var l:w.getServer().getAllLevels())if(l.dimension().location().toString().equals(a.dimension)){
            var b=ApertureManager.get(l).find(a.remote);
            if(b!=null&&a.id.equals(b.remote)&&a.channel==b.channel&&b.source!=a.source&&Objects.equals(a.owner,b.owner))return new End(l,b);
        }
        return null;
    }
    static End other(ServerLevel w,Anchor a){
        if(a.paused)return null;
        var b=lookup(w,a);return b!=null&&!b.anchor.paused&&b.valid()?b:null;
    }
    static boolean compatible(End from,End to,int kind){
        if(from.anchor==to.anchor||from.node()==null||to.node()==null||from.node()==to.node())return false;
        var s=from.machine();var t=to.machine();
        if(kind==1)return s!=null&&(s.producer()||s.battery())&&FactoryIO.pair(s,t)
            &&s.line.powerFace(from.anchor.wall.face())&&t.line.powerFace(to.anchor.wall.face());
        if(kind==3)return s!=null&&s.id().equals("vault")&&FactoryIO.storage(to.node())&&(t==null||!t.id().equals("vault"));
        boolean a=FactoryIO.storage(from.node()),b=FactoryIO.storage(to.node());
        return !(a&&b)&&(a||Set.of(2,3).contains(s.line.mode(from.anchor.wall.face())))&&(b||t.line.mode(to.anchor.wall.face())==1);
    }
    static void set(End x,End y,int kind,boolean source){
        var a=x.anchor;a.channel=kind;a.remote=y==null?null:y.anchor.id;
        a.dimension=y==null?"":y.world.dimension().location().toString();a.source=source;a.paused=false;
        x.data().changed(a,null);
    }
    static void edit(ServerPlayer p,Anchor a,int action){
        var here=new End(p.serverLevel(),a);long now=p.server.overworld().getGameTime();
        if(!here.may(p)){Gate.note(p,"需要经洞和设备权限 · 请先清空普通经洞并解链");return;}
        if(a.channel!=0){
            var b=lookup(here.world,a);
            if(action==17&&a.paused&&b==null){set(here,null,0,false);Gate.note(p,"失效线路已清除");return;}
            if(b==null||!b.may(p)){
                if(action==15){a.paused=true;here.data().changed(a,null);}
                Gate.note(p,"目标未加载或权限不足 · 本端可暂停");return;
            }
            if(action==15){
                a.paused=b.anchor.paused=!(a.paused||b.anchor.paused);
            }else if(action==17&&a.paused){
                set(here,null,0,false);set(b,null,0,false);Gate.note(p,"工业线路已解绑");return;
            }else if(action==16&&a.paused&&compatible(a.source?b:here,a.source?here:b,a.channel)){
                a.source=!a.source;b.anchor.source=!b.anchor.source;
            }else {Gate.note(p,LABEL[a.channel]+" · "+b.address()+" · 换向需暂停且端口匹配");return;}
            here.data().changed(a,null);b.data().changed(b.anchor,null);Gate.note(p,a.paused?"已暂停":"已恢复");return;
        }
        if(action>=10&&action<=12){
            drafts.put(p,new Draft(here,null,action-9,now+1200,a.revision,0));
            Gate.note(p,LABEL[action-9]+" · 已选发送端，60 秒内到对端点接收");return;
        }
        if(action==17){drafts.remove(p);Gate.note(p,"已取消配对");return;}
        var draft=drafts.get(p);
        if(draft==null||now>draft.until||!draft.from.may(p)||draft.from.anchor.channel!=0||draft.from.anchor.revision!=draft.version){
            drafts.remove(p);Gate.note(p,"请重新在发送端选用途");return;
        }
        if(!compatible(draft.from,here,draft.kind)){Gate.note(p,"端口不匹配 · 检查进出方向或中枢位置");return;}
        if(action==13){
            drafts.put(p,new Draft(draft.from,here,draft.kind,draft.until,draft.version,a.revision));
            Gate.note(p,LABEL[draft.kind]+" "+draft.from.address()+" → "+here.address()+" · "+(draft.kind==2?"普通免费 / 加速 2 LE":"直连免费")+" · 点确认");return;
        }
        if(action==14&&draft.to!=null&&draft.to.anchor==a&&a.revision==draft.targetVersion){
            set(draft.from,here,draft.kind,true);set(here,draft.from,draft.kind,false);drafts.remove(p);
            Gate.note(p,LABEL[draft.kind]+" · 两端探测成功");return;
        }
        Gate.note(p,"先点接收预览连接");
    }
    static void transfer(ServerLevel w,Anchor a){
        if(a.channel!=2||a.paused||!a.source)return;
        a.lastTransfer=0;
        var b=other(w,a);var from=new End(w,a);
        if(b==null||!compatible(from,b,2))return;
        var m=from.machine();
        a.lastTransfer=FactoryIO.move(w,from.node(),b.node(),m==null?2:m.line.mode(a.wall.face()),false);
        b.anchor.lastTransfer=a.lastTransfer;
    }
}
