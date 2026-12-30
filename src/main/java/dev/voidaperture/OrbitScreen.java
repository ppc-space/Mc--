package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class OrbitScreen extends AbstractContainerScreen<OrbitMenu> {
    private Button layers,orderPage,connectAll,grant,priority,more,repeat;
    private final Button[] orderControls=new Button[15];
    private final EditBox[] orderInput=new EditBox[4];
    private boolean advanced,orders,lend,guarantee,confirmPreset;
    private int preset;
    private static final String[] INPUT_LABELS={"目标量","折能预算","补库低位","补库高位"};
    private static final String[] INPUT_DEFAULTS={"6","180","0","0"};
    private final int[] draftSample={-1,-1,-1,-1};
    private int chosen;
    private final String[][] draft=new String[4][];
    private String sampleName(int arm){
        int id=menu.orderValue(49+arm)&65535;
        return id==0?"":font.plainSubstrByWidth(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Item.byId(id)).getHoverName().getString(),48);
    }
    private boolean canOrder(){return menu.orderValue(25)!=0||(menu.orderValue(75)&1)!=0;}
    private void saveDraft(){
        if(draftSample[chosen]>=0)
            draft[chosen]=java.util.Arrays.stream(orderInput).map(EditBox::getValue).toArray(String[]::new);
    }
    private void choose(int id){
        if(orders)saveDraft();
        loadDraft(id);
    }
    private void loadDraft(int id){
        chosen=id;
        int flags=menu.orderValue(31+4*id);
        lend=(flags&1)!=0;guarantee=(flags&2)!=0;
        if(orders){
            int sample=menu.orderValue(49+id)&65535;
            if(draftSample[id]!=sample||draft[id]==null){
                int qty=menu.orderValue(28+4*id),budget=budget(id),high=menu.orderValue(68+2*id);
                boolean fresh=qty==0&&high==0&&budget==0;
                draft[id]=new String[]{fresh?(fluid(id)?"1000":"6"):""+qty,fresh?"180":""+budget,
                    ""+menu.orderValue(67+2*id),""+high};
                draftSample[id]=sample;
            }
            for(int i=0;i<4;i++)orderInput[i].setValue(draft[id][i]);
        }
        confirmPreset=false;updateButtons();
    }
    private final Button[] eject=new Button[4];
    private int budget(int id){return menu.orderValue(58+id*2)|(menu.orderValue(59+id*2)<<15);}
    private boolean fluid(int id){return menu.value(id,2)==2;}
    private final Button[] operations=new Button[4];
    private static final String[] NAMES={"东臂","北臂","西臂","南臂"};
    private void send(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private void mainAction(int arm){
        if(!menu.command()||menu.value(arm,0)==0){send(arm);return;}
        choose(arm);
        if(menu.value(arm,2)==0)send(32+arm);
        else if(menu.value(arm,1)>0)send(36+arm);
        else send(40+arm);
    }
    private final Button[] controls=new Button[16];
    private static final String[] ARMS={"E","N","W","S"};
    OrbitScreen(OrbitMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=258;imageHeight=236;}
    @SubscribeEvent public static void register(FMLClientSetupEvent e){e.enqueueWork(()->MenuScreens.register(OrbitMenu.TYPE.get(),OrbitScreen::new));}
    @Override protected void init(){
        if(orders&&orderInput[0]!=null)saveDraft();
        super.init();for(int i=0;i<8;i++){
            int id=i;controls[i]=addRenderableWidget(OrbitButton.make(Component.translatable(i<4?"orbit.va.assemble":"orbit.va.pause"),b->{
                if(id<4)mainAction(id);else send(id);
            }).bounds(leftPos+(i<4?138:194),topPos+28+(i%4)*20,52,18).build());
        }
        for(int i=8;i<16;i++){
            int id=i;int j=i-8;
            var label=i<12?Component.literal(ARMS[j]):Component.translatable("orbit.va.printer."+i);
            controls[i]=addRenderableWidget(OrbitButton.make(label,b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+8+(j%4)*61,topPos+151+(j/4)*20,58,18).build());
        }
        layers=addRenderableWidget(OrbitButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null&&menu.layers())minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+182,topPos+188,67,18).build());
        for(int i=0;i<4;i++){
            int id=i;
            operations[i]=addRenderableWidget(OrbitButton.make(Component.empty(),b->choose(id))
                .bounds(leftPos+8,topPos+28+i*20,125,18).build());
        }
        connectAll=action("接入其余分臂",8,109,116,()->send(OrbitMenu.CONNECT_ALL));
        grant=action("授权出货",8,173,116,()->sendOrder(2));
        for(int i=0;i<4;i++){
            int id=i;
            eject[i]=action("弹出",8+61*i,210,58,()->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,44+(menu.command()?chosen:id));
            });
        }
        orderPage=action("工单管理",8,196,78,()->{
            if(orders){
                saveDraft();
                for(var box:orderInput)box.setFocused(false);
                orders=false;
                updateButtons();
            }else {
                advanced=false;
                orders=true;
                loadDraft(chosen);
            }
            confirmPreset=false;
        });
        for(int i=0;i<4;i++){
            int j=i;
            var box=new EditBox(font,leftPos+8+j*61,topPos+160,57,15,Component.literal(INPUT_LABELS[j]));
            box.setMaxLength(j==1?7:5);box.setFilter(v->v.matches("[0-9]*"));
            box.setValue(orders&&draft[chosen]!=null?draft[chosen][j]:INPUT_DEFAULTS[j]);orderInput[j]=addRenderableWidget(box);
        }
        more=action("高级设置",138,28,52,()->{advanced=!advanced;confirmPreset=false;updateButtons();});
        repeat=action("再做一单",8,109,116,()->sendOrder(14));
        orderControls[0]=action("开通工单",8,178,58,()->sendOrder(menu.orderValue(25)==0?1:14));
        orderControls[1]=action("提交／修改",69,178,58,()->sendOrder(menu.orderValue(25)==0?15:0));
        orderControls[2]=action("取消订单",130,178,58,()->sendOrder(6));
        orderControls[3]=action("地面出货",191,178,58,()->sendOrder(2));
        orderControls[4]=action("让轨",89,196,48,()->{lend=!lend;updateButtons();});
        orderControls[5]=action("保底",140,196,48,()->{guarantee=!guarantee;updateButtons();});
        orderControls[6]=action("放入基片",191,196,58,()->sendOrder(3));
        orderControls[7]=action("预设 1",8,214,58,()->{preset=(preset+1)%4;confirmPreset=false;updateButtons();});
        orderControls[8]=action("保存预设",69,214,58,()->sendOrder(4));
        orderControls[9]=action("换样预览",130,214,58,()->{sendOrder(confirmPreset?13:5);confirmPreset=!confirmPreset;updateButtons();});
        orderControls[10]=action("返回基片",191,214,58,()->sendOrder(8));
        orderControls[11]=action("封存拆迁",167,109,82,()->sendOrder(7));
        orderControls[12]=action("同时开工",8,130,58,()->sendOrder(11));
        orderControls[13]=action("首批优先",69,130,58,()->sendOrder(9));
        priority=action("整单优先",130,130,58,()->sendOrder(10));
        orderControls[14]=action("分批供货",191,130,58,()->sendOrder(12));
        updateButtons();
    }
    private Button action(String label,int x,int y,int w,Runnable action){
        return addRenderableWidget(OrbitButton.make(Component.literal(label),b->action.run()).bounds(leftPos+x,topPos+y,w,16).build());
    }
    private int input(int i){
        try{return Integer.parseInt(orderInput[i].getValue());}
        catch(NumberFormatException bad){return 0;}
    }
    private void sendOrder(int op){
        boolean submit=op==0||op==15;
        int quantity=(op==4||op==5||op==13)?preset:submit||op==9?input(0):0;
        OrbitOrdersWire.send(new OrbitOrdersWire.Edit(menu.containerId,op,chosen,quantity,submit?input(1):0,
            submit?input(2):0,submit?input(3):0,(lend?1:0)|(guarantee?2:0)));
    }
    private String problem(){
        if(menu.value(chosen,2)==0)return "请先在分臂行投入样本";
        if(menu.orderValue(29+4*chosen)>0)return "批次已开始，完成后可修改";
        for(var box:orderInput)if(box.getValue().isEmpty())return "请填完四项，不补库填 0";
        if(input(0)>32767||input(1)>1000000)return "目标上限 32767，预算上限 100 万";
        if(fluid(chosen)&&input(0)%1000!=0)return "目标量按 1000 mB 的倍数填写";
        if(input(3)>4000||(input(3)==0?input(2)!=0:input(2)>=input(3)))return "补库低位须小于高位，关闭均填 0";
        return "";
    }
    private void updateButtons(){
        boolean live=menu.command()&&menu.status()==1;
        if(!live)orders=false;
        boolean missing=false;
        for(int i=0;i<4;i++){
            missing|=menu.value(i,0)==0;
            var arm=(OrbitButton)operations[i];
            arm.visible=menu.command();
            arm.active=live&&menu.value(i,0)>0;
            arm.selected(arm.active&&chosen==i);
            var label=Component.literal(NAMES[i]+"  ").append(Component.translatable("orbit.va.arm."+menu.value(i,0)));
            if(menu.value(i,2)!=0)label.append(" "+sampleName(i)+" "+menu.value(i,1)+(fluid(i)?"mB":""));
            arm.setMessage(label);
        }
        connectAll.visible=live&&missing&&!orders;
        repeat.visible=live&&!orders&&!missing&&menu.orderValue(53+chosen)!=0;
        repeat.setMessage(Component.literal(NAMES[chosen]+"再做一单"));
        orderPage.visible=live;
        orderPage.setX(leftPos+(orders?8:130));
        orderPage.setY(topPos+(orders?(!advanced&&canOrder()?205:196):109));
        orderPage.setWidth(orders?(!advanced&&canOrder()?61:78):118);
        orderPage.setMessage(Component.literal(orders?"返回生产":NAMES[chosen]+(canOrder()?"工单与排程":"预设与拆迁")));
        boolean out=(menu.orderValue(27)&(1<<chosen))!=0;
        grant.visible=live&&!orders;
        grant.setMessage(Component.literal(NAMES[chosen]+(out?"撤回出货":"授权出货")));
        for(int i=0;i<4;i++){
            int arm=menu.command()?chosen:i;
            var b=eject[i];
            b.visible=menu.status()==1&&(!menu.command()||i==0&&!orders);
            boolean granted=!menu.command()||(menu.orderValue(27)&(1<<arm))!=0;
            b.active=granted&&menu.value(arm,0)>0;
            b.setX(leftPos+(menu.command()?130:8+61*i));
            b.setY(topPos+(menu.command()?173:210));
            b.setWidth(menu.command()?118:58);
            String state=(menu.orderValue(57)&(1<<arm))!=0?"开":"关";
            b.setMessage(Component.literal(menu.command()?granted?NAMES[arm]+"自动弹出 · "+state:"自动弹出需先授权":ARMS[i]+"弹出 "+state));
        }
        boolean owner=orders&&orderPage.visible,enabled=menu.orderValue(25)!=0;
        boolean work=owner&&canOrder(),extra=owner&&(advanced||!canOrder());
        more.visible=work;
        if(owner&&draftSample[chosen]!=(menu.orderValue(49+chosen)&65535)){
            draftSample[chosen]=-1;
            choose(chosen);
            return;
        }
        more.setMessage(Component.literal(advanced?"收起高级设置":"高级设置"));
        for(var box:orderInput){box.setVisible(work);box.setEditable(work);}
        for(int i=0;i<orderControls.length;i++){
            var b=orderControls[i];
            b.visible=switch(i){
                case 0,1,2,3 -> work;
                case 6 -> extra&&(menu.orderValue(75)&2)!=0;
                case 7,8,9,11 -> extra;
                case 10 -> extra&&menu.orderValue(26)>0;
                default -> work&&advanced;
            };
            b.active=b.visible;
        }
        orderControls[0].visible&=!enabled||menu.orderValue(53+chosen)!=0;
        orderControls[0].setMessage(Component.literal(enabled?"再做一单":"开通工单"));
        orderControls[0].active=owner&&(!enabled||menu.orderValue(53+chosen)!=0);
        orderControls[1].setMessage(Component.literal(enabled?"提交工单":"开通并提交"));
        orderControls[1].active=work&&problem().isEmpty();
        ((OrbitButton)orderControls[1]).selected(orderControls[1].active);
        orderControls[2].visible&=enabled&&(menu.orderValue(28+4*chosen)>0||menu.orderValue(68+chosen*2)>0||menu.orderValue(29+chosen*4)>0);
        orderControls[2].active=orderControls[2].visible;
        orderControls[3].setMessage(Component.literal((menu.orderValue(27)&(1<<chosen))!=0?"撤回出货":"授权出货"));
        orderControls[4].setMessage(Component.literal(lend?"让轨✓":"让轨×"));
        orderControls[5].setMessage(Component.literal(guarantee?"保底✓":"保底×"));
        orderControls[7].setMessage(Component.literal("预设 "+(preset+1)));
        orderControls[9].setMessage(Component.literal(confirmPreset?"确认换样":"换样预览"));
        orderControls[9].active=owner&&(menu.orderValue(47)&(1<<preset))!=0;
        priority.visible=work&&advanced;
        priority.active=orderControls[12].active=orderControls[13].active=owner&&enabled;
        orderControls[14].active=owner&&enabled;
        orderControls[14].setMessage(Component.literal((menu.orderValue(31+4*chosen)&4)!=0?"分批供货✓":"分批供货×"));
        orderControls[11].setMessage(Component.literal(menu.orderValue(66)!=0?"确认清空并拆迁":"封存拆迁"));
        layers.visible=menu.layers();layers.active=menu.layers();
        for(int i=8;i<16;i++){
            controls[i].visible=menu.printing();
            controls[i].active=menu.printing()&&(i<12?menu.status()<2:i==15?menu.registration():menu.printStatus()!=0);
            if(i<12)controls[i].setMessage(Component.literal((i-8==menu.selection()?"* ":"")+ARMS[i-8]));
        }
        for(int i=0;i<4;i++){
            int state=menu.value(i,0),kind=menu.value(i,2),stock=menu.value(i,1);
            boolean manual=live&&state!=0;
            boolean take=kind!=0&&stock>0,retire=kind!=0&&!take&&state==2;
            String label=!manual?(menu.status()==0&&i==0?"投产":"接入"):kind==0?"投入样本":
                take?"领取产物":retire?"退回样本":"待产出";
            controls[i].setMessage(menu.command()?Component.literal(label):Component.translatable("orbit.va.assemble"));
            controls[i].visible=!orders;
            controls[i].active=manual?kind==0||take&&(!fluid(i)||stock>=1000)||retire:
                (menu.status()==1||menu.status()==0&&i==0)&&state==0;
            ((OrbitButton)controls[i]).selected(manual&&controls[i].active&&!retire);
            controls[i+4].visible=!menu.command()||manual;
            controls[i+4].active=menu.status()==1&&menu.value(i,0)>0;
            controls[i+4].setMessage(Component.translatable(menu.value(i,0)==2?"orbit.va.resume":"orbit.va.pause"));
        }
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x+3,y-2,x+255,y+238,0xff58657d);
        g.fill(x-2,y+3,x+260,y+233,0xff58657d);
        g.fill(x,y,x+258,y+236,0xff100d1b);
        g.fill(x+3,y+2,x+255,y+26,0xff222339);
        g.fill(x+3,y+2,x+5,y+25,0xffd4af6a);
        for(int i=0;i<11;i++)
            g.fill(x+207+i*4,y+5,x+209+i*4,y+(i%5==0?11:8),i%5==0?0xffd4af6a:0xff65708b);
        for(int i=0;i<4;i++){
            int row=y+28+i*20;
            boolean selected=menu.command()&&chosen==i;
            int lamp=switch(menu.value(i,0)){
                case 1 -> menu.health(i)==0?0xff22d3ee:0xfff87171;
                case 2 -> 0xffd4af6a;
                case 3,4 -> 0xfff87171;
                default -> 0xff475569;
            };
            g.fill(x+8,row,x+133,row+18,selected?0xff342951:0xff1c1e31);
            g.fill(x+4,row+4,x+6,row+14,lamp);
            if(selected)g.fill(x+8,row,x+10,row+18,0xffa78bfa);
        }
        if(!menu.command()){
            g.fill(x+8,y+121,x+249,y+148,0xff090913);
            g.fill(x+4,y+121,x+6,y+148,0xff59617b);
        }
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(menu.command()&&(!orders||!advanced&&canOrder())&&PanelHotbar.select(x-leftPos-77,y-topPos-204,button))return true;
        return super.mouseClicked(x,y,button);
    }
    private void fitted(GuiGraphics g,String text,int x,int y,int width,int ink){
        float scale=Math.min(1f,(float)width/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x,y+4,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,-4,ink,false);
        g.pose().popPose();
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,5,0xffecf2ff,false);
        g.drawString(font,Component.translatable("orbit.va.status."+menu.status()),8,16,0xffb4a3ff,false);
        if(menu.command()&&menu.status()==1){
            String supply="折能 "+(menu.orderValue(48)&65535)+"  基片 "+menu.orderValue(26)+"/64";
            g.drawString(font,supply,248-font.width(supply),16,0xff67e8f9,false);
        }
        for(int i=0;i<4;i++){
            if(menu.command())break;
            var state=menu.value(i,0);var kind=menu.value(i,2);
            var label=Component.literal(ARMS[i]+"  ").append(Component.translatable("orbit.va.arm."+state));
            if(menu.status()==1&&state!=0&&menu.health(i)!=0)label.append(" !");
            if(kind!=0)label.append(" "+sampleName(i)+" "+menu.value(i,1)+(kind==2?"mB":""));
            fitted(g,label.getString(),12,33+i*20,118,0xffecf2ff);
        }
        if(menu.command()){
            if(orders&&menu.status()==1){
                if(canOrder())for(int arm=1;arm<4;arm++){
                    int remaining=menu.orderValue(28+4*arm);
                    if(remaining>0)fitted(g,"余 "+remaining,140,33+20*arm,50,0xffabc7de);
                }
                if(!canOrder()){
                    fitted(g,"此世界未启用工单，当前按样本自由生产。",9,120,238,0xffb4a3ff);
                    fitted(g,"下方可保存四臂预设，换样前先预览。",9,139,238,0xffabbad1);
                    return;
                }
                if(!advanced){
                    fitted(g,"补库两项填 0 即关闭，排程和预设见高级设置。",9,134,238,0xffabbad1);
                    PanelHotbar.draw(g,77,204);
                }
                int index=28+4*chosen;
                fitted(g,"未交付 "+menu.orderValue(index)+"  批次 "+menu.orderValue(index+1)+"/"+menu.orderValue(index+2),9,108,154,0xffb4a3ff);
                int budget=menu.orderValue(58+chosen*2)|(menu.orderValue(59+chosen*2)<<15);
                boolean empty=budget==0&&menu.orderValue(index)>0;
                String error=problem();
                String note=!error.isEmpty()?error:empty?"预算已用完，请修改工单":"余预算 "+budget+(fluid(chosen)?" · 单位 mB":" · 单位 件");
                fitted(g,note,9,119,154,empty||!error.isEmpty()?0xffff8989:0xffabbad1);
                for(int i=0;i<4;i++)g.drawString(font,INPUT_LABELS[i],8+61*i,149,0xffabbad1,false);
                return;
            }
            String hint=menu.status()==0?(menu.warped()?"五级折跃授权 · 空手点击投产":"主手持终极空间物质，点投产消耗 1 件"):
                menu.status()!=1?"等待主控同步":"点行内按钮投样或领取，点臂名切换下方设置";
            fitted(g,hint,9,132,239,0xffb4a3ff);
            if(menu.status()==1){
                fitted(g,"空手取物，单个空桶取液。暂停并清仓可退样。",9,145,238,0xffabbad1);
                int left=menu.orderValue(28+chosen*4);
                fitted(g,NAMES[chosen]+"  "+(menu.orderValue(25)==0?"自由生产":left>0?"待交付 "+left:
                    menu.orderValue(68+2*chosen)>0?"自动补库":"投样后点工单提交数量和预算"),9,158,238,0xff67e8f9);
            }
            g.drawString(font,"点击换主手",10,209,0xffabbad1,false);
            PanelHotbar.draw(g,77,204);
            return;
        }
        g.drawString(font,Component.translatable("orbit.va.hint1"),8,126,0xff67e8f9,false);
        g.drawString(font,Component.translatable("orbit.va.hint2"),8,138,0xff67e8f9,false);
        if(menu.printing())g.drawString(font,font.plainSubstrByWidth(Component.translatable("orbit.va.printer.state",menu.missing(),
            Component.translatable("orbit.va.printer.status."+menu.printStatus())).getString(),169),8,192,0xffb4a3ff,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){renderBackground(g);super.render(g,mx,my,partial);renderTooltip(g,mx,my);}
}
