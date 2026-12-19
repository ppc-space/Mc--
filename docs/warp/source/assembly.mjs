// Render the in-game assembly layout offline, substituting AWT text and small schematic part glyphs.
import fs from 'node:fs';
import {execFileSync} from 'node:child_process';
const java='src/main/java/dev/voidaperture/orbitprint/';
const read=name=>fs.readFileSync(java+name+'.java','utf8');
const panel=read('WarpScreen'), plan=read('WarpUpgrade');
const slice=(s,a,b)=>s.slice(s.indexOf(a),s.indexOf(b,s.indexOf(a)));
const source=`import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
class AssemblyProof {
    static final BufferedImage frame=new BufferedImage(888,684,BufferedImage.TYPE_INT_RGB);
    static final Graphics2D canvas=frame.createGraphics();
    static final Font face=new Font("Microsoft YaHei",Font.PLAIN,24);
    static final GuiGraphics g=new GuiGraphics();
    static class Type {
        int width(String s){return Math.round(canvas.getFontMetrics().stringWidth(s)/3f);}
    }
    static final Type font=new Type();
    static class GuiGraphics {
        void fill(int x,int y,int u,int v,int color){
            canvas.setColor(new Color(color));canvas.fillRect(x*3,y*3,(u-x)*3,(v-y)*3);
        }
        void drawString(Type f,String s,int x,int y,int color,boolean shadow){
            canvas.setColor(new Color(color));canvas.drawString(s,x*3,3*y+22);
        }
        void renderItem(ItemStack stack,int x,int y){
            fill(x+1,y+4,x+15,y+13,0xff24343e);fill(x+1,y+3,x+15,y+6,0xff859399);
            if(stack.id==0){fill(x+3,y+1,x+13,y+5,0xff465866);fill(x+4,y+7,x+9,y+12,0xffcad1d2);}
            else {fill(x+1,y+7,x+15,y+8,0xff36afda);for(int j=0;j<4;j++)fill(x+3+j*3,y+1,x+4+j*3,y+5,0xff303c45);}
        }
    }
    record ItemStack(int id){}
    static class WarpPart {static final int[] BLOCKS={0,1,2,3,4,5};}
    static class WarpUpgrade {
       ${slice(plan,'static final String[] NAMES','static String hint')}
       record Cell(int tier,int x,int y,int z,int part){}
       ${slice(plan,'static final List<Cell> PLAN','static int filled')}
       ${slice(plan,'static int complete','static boolean permits')}
    }
    enum WarpKind {
        A("折距货栈"),B("界流中继阵"),C("临界试验环"),D("拟似黑洞"),E("穹轨折向阵");
        String title;
        WarpKind(String title){this.title=title;}
        int tier(){return ordinal()+1;}
        static WarpKind fromIndex(int i){return values()[i];}
    }
    static final int RANK=0;
    AssemblyProof menu=this;
    int value(int key){return 0;}
    int mask(){return 0b01101111;}
    ${slice(panel,'private static final int MINT','private int coord')}
    public static void main(String[] args)throws Exception {
        canvas.setFont(face);
        canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.fill(0,0,296,228,0xff273b48);g.fill(1,1,295,227,PAPER);
        new AssemblyProof().upgrade(g);
        g.fill(6,3,49,23,0xff84959d);g.fill(7,4,48,22,0xfff4f6f5);
        g.drawString(font,"目录",19,9,INK,false);
        g.fill(222,3,286,23,0xff84959d);g.fill(223,4,285,22,0xfff4f6f5);
        g.drawString(font,"显示范围",238,9,INK,false);
        g.fill(10,198,286,218,0xffc2cbce);g.fill(11,199,285,217,0xffdde2e3);
        g.drawString(font,"组装一级折跃站",148-font.width("组装一级折跃站")/2,204,0xff51616a,false);
        ImageIO.write(frame,"png",new File("docs/warp/assembly.png"));
    }
}`;
fs.mkdirSync('build',{recursive:true});
fs.writeFileSync('build/AssemblyProof.java',source);
execFileSync('java',['-Dfile.encoding=UTF-8','-Djava.awt.headless=true','build/AssemblyProof.java'],{stdio:'inherit'});
