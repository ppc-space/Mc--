package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

final class FactoryScreen extends AbstractContainerScreen<FactoryMenu>{
    static final int TEXT=0xffe2f3ff,DIM=0xffa3b6d0,CYAN=0xff64eed9,GOLD=0xffffcc7a;
    static final String[] DIR={"下","上","北","南","西","东"};
    final Map<Integer,Button> keys=new LinkedHashMap<>();
    int tab,side=-1;
    FactoryScreen(FactoryMenu m,Inventory i,Component title){super(m,i,title);imageWidth=304;imageHeight=228;}
    String id(){var key=ForgeRegistries.ITEMS.getKey(Item.byId(menu.value(22)));return key==null?"":key.getPath();}
    void button(int op,int x,int y,int width){
        keys.put(op,addRenderableWidget(DaylightButton.make(Component.empty(),b->{
            if(op<0){tab=-1-op;side=-1;return;}
            if(op>=10&&op<=15){side=side==op-10?-1:op-10;return;}
            if(op>=FactoryMenu.PORT_PICK){
                int mode=op-FactoryMenu.PORT_PICK;
                if(side>=0&&mode<Production.PORT.length&&minecraft.gameMode!=null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId,FactoryMenu.portChoice(side,mode));
                side=-1;
            }else if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,op);
        }).bounds(leftPos+x,topPos+y,width,16).build()));
    }
    @Override protected void init(){
        super.init();keys.clear();
        for(int i=0;i<3;i++)button(-1-i,180+39*i,7,38);
        for(int i=0;i<5;i++)button(i,181,31+i*19,114);
        for(int i=0;i<6;i++)button(10+i,181+i%2*58,31+i/2*19,56);
        for(int i=0;i<=Production.PORT.length;i++)button(FactoryMenu.PORT_PICK+i,181+i%2*58,106+i/2*20,56);
        for(int i=0;i<3;i++)button(16+i,181,88+i*19,114);
        button(8,181,201,55);button(9,239,201,56);button(19,181,145,114);
        button(20,181,174,114);button(21,181,164,114);button(24,181,164,114);
    }
    int v(int i){return menu.value(i);}
    String flag(int bit){return (v(29)&bit)!=0?"开":"关";}
    String label(int i){
        if(i<0)return new String[]{"生产","接面","用途"}[-1-i];
        if(i>=FactoryMenu.PORT_PICK)return i-FactoryMenu.PORT_PICK==Production.PORT.length?"返回":Production.PORT[i-FactoryMenu.PORT_PICK];
        if(i>=10&&i<16){int m=v(16+i-10);return DIR[i-10]+(m>=10?"·":" ")+Production.PORT[m%10];}
        return switch(i){
            case 0->"启动单批";case 1->"连续生产";case 2->v(12)>0?"继续":"暂停";
            case 3->"红石 "+new String[]{"有信号停","忽略","高电平"}[v(11)];
            case 4->id().equals("parallel")?"解除校准":"取消本批";
            case 8->"试送";case 9->"定位";case 16->"保留 "+v(14)+" 件";
            case 17->"发送 "+new String[]{"全部产物","主产物","副产物"}[v(15)];
            case 18->"接面 "+DIR[v(102)]+" · 旋转";
            case 19->switch(id()){
                case "abyss"->"保护 "+flag(1);case "well"->"基准光 "+flag(2);
                case "polar"->"留一频基 "+flag(8);case "spectrum"->"扫描 "+flag(16);default->"允许吸收 "+flag(4);};
            case 20->v(108)==0?"副手设过滤":font.plainSubstrByWidth("筛 "+new ItemStack(Item.byId(v(108))).getHoverName().getString(),102);
            case 21->"范围吸收 "+flag(32);case 24->"强行退火";default->"";
        };
    }
    @Override protected void renderBg(GuiGraphics g,float t,int x,int y){
        int a=leftPos,b=topPos;
        g.fill(a,b,a+304,b+228,0xff101b2b);g.fill(a,b,a+304,b+2,CYAN);
        g.fill(a+176,b+3,a+302,b+226,0xff17263b);
        for(var s:menu.slots){
            int c=s.index>=9?0xff34475c:s.index>=7?0xff86603a:s.index<4?0xff285767:0xff273044;
            g.fill(a+s.x-1,b+s.y-1,a+s.x+17,b+s.y+17,c);
            g.fill(a+s.x,b+s.y,a+s.x+16,b+s.y+16,0xff09131f);
            int n=s.index<3?v(23+s.index):s.index==8?v(26):s.index==7?v(27):0;
            if(n>0&&!s.hasItem()){
                g.renderItem(new ItemStack(Item.byId(n)),a+s.x,b+s.y);
                g.fill(a+s.x,b+s.y,a+s.x+16,b+s.y+16,200,0x9909131f);
            }
        }
        g.fill(a+9,b+69,a+170,b+74,0xff020911);
        g.fill(a+9,b+69,a+9+Math.min(161,161*v(8)/Math.max(1,v(9))),b+74,CYAN);
    }
    void line(GuiGraphics g,String s,int y,int color){g.drawString(font,font.plainSubstrByWidth(s,162),9,y,color,false);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        line(g,title.getString(),9,TEXT);
        line(g,R2Device.le(menu.number(0))+" / "+R2Device.le(menu.number(2))+" LE",23,CYAN);
        line(g,"输入                    →   产物",35,DIM);
        line(g,v(9)>0?v(8)+"/"+v(9)+" t   ×"+v(10)+"   "+R2Device.le(v(28))+" LE/t":"流量 "+R2Device.le(menu.number(4))+" LE/t",80,TEXT);
        String status=menu.text(30,36);
        if(status.startsWith("检查第 "))for(int i=0;i<3;i++)if(status.startsWith("检查第 "+(i+1))&&v(23+i)>0){
            status="第 "+(i+1)+" 格需要"+new ItemStack(Item.byId(v(23+i))).getHoverName().getString();break;
        }
        line(g,status,94,GOLD);line(g,menu.text(66,36),108,DIM);
        line(g,(v(12)>0?"暂停":v(13)>0?"连续":"单批")+"  已完成 "+v(105)+" 批",124,TEXT);
        if(tab==2){
            int y0=33;
            for(var s:font.split(Component.literal(Journey.tip(id())+"\n\n青框进料，金框出料。带点的接面按接面方向分配，旋转不移动结构。点击接面可指定用途。"),109)){
                g.drawString(font,s,183,y0,TEXT,false);if((y0+=12)>188)break;
            }
        }else if(tab==0){
            boolean regional=id().equals("anneal")||id().equals("spectrum")||id().equals("logic");
            String info=menu.number(6)>0?"余燃 "+menu.number(6):regional?"预计还需 "+R2Device.le(v(28)*v(106))+" LE":
                v(9)>0?"本批 "+R2Device.le(v(28)*v(9))+" LE":"点击接面配置";
            if(v(9)>0&&!id().equals("abyss")&&!id().equals("anneal")){
                String eta=v(8)==0&&!menu.getSlot(0).hasItem()?"等待投料":(regional?"预计余时 ":"额定余时 ")+((v(106)+19)/20)+" 秒";
                g.drawString(font,eta,183,180,DIM,false);
            }
            g.drawString(font,info,183,129,DIM,false);
            if(id().equals("abyss"))g.drawString(font,"保护储备 "+menu.number(0)/40000+" 秒",183,184,DIM,false);
        }else if(side>=0)g.drawString(font,"选择"+DIR[side]+"面用途",183,91,CYAN,false);
        else g.drawString(font,"· 自动分配  点面选用途",183,157,DIM,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float t){
        for(var entry:keys.entrySet()){
            int i=entry.getKey();var b=entry.getValue();
            b.visible=i<0||i==8||i==9||(tab==1&&(i>=10&&i<=18||i==20))||(tab==0&&(i<=4||i==19&&Set.of("well","polar","abyss","spectrum","grow","forge","kettle","energy02","energy12","energy22").contains(id())||i==21&&id().equals("abyss")||i==24&&id().equals("anneal")));
            if(tab==1&&i>=16)b.visible=side<0?i<FactoryMenu.PORT_PICK:i>=FactoryMenu.PORT_PICK;
            int mode=side<0?-1:v(16+side);
            ((DaylightButton)b).selected(i==-tab-1||side>=0&&(i==10+side||i==FactoryMenu.PORT_PICK+(mode>=10?0:mode)));
            b.active=i!=-tab-1;b.setMessage(Component.literal(label(i)));
        }
        renderBackground(g);super.render(g,x,y,t);renderTooltip(g,x,y);
        if(hoveredSlot!=null&&!hoveredSlot.hasItem()){
            int i=hoveredSlot.index,n=i<3?v(23+i):i==8?v(26):i==7?v(27):0;
            if(n>0)g.renderTooltip(font,new ItemStack(Item.byId(n)),x,y);
        }
    }
}
