package dev.voidaperture.orbitprint;

import dev.voidaperture.ConsolePalette;
import java.util.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

/** The same solid cells used by the placement transaction, grouped by actual block. */
final class WarpDiagram {
    private static final int[] COLORS={0xff69d6c0,ConsolePalette.ACCENT,0xff83bcf4,0xffd2a4fa,0xfffe8187,ConsolePalette.VIOLET,0xffadc1cb};
    private record Tile(int x,int y,int z,int type){}
    private final List<Tile> tiles=new ArrayList<>();
    private final List<Block> types=new ArrayList<>();
    private final Map<Block,Integer> counts=new LinkedHashMap<>();
    private int minX,maxX,minZ,maxZ,clear;
    final WarpKind kind;
    WarpDiagram(WarpKind k){
        kind=k;
        if(k==WarpKind.ORBIT){
            var parts=WarpLayout.CELLS;
            for(int i=0;i<parts.length;i++){
                var c=parts[i];
                add(c.x(),c.y(),c.z(),i==Blueprint.TOTAL?OrbitPrint.core:OrbitPrint.surface(i,0,true).getBlock());
            }
        }else for(var piece:WarpPattern.of(k).pieces(BlockPos.ZERO,0)){
            if(piece.state()==null){clear++;continue;}
            var p=piece.at();
            add(p.getX(),p.getY(),p.getZ(),piece.state().getBlock());
        }
        tiles.sort(Comparator.comparingInt(t->t.x+t.z+2*t.y));
    }
    private void add(int x,int y,int z,Block block){
        if(!counts.containsKey(block))types.add(block);
        counts.merge(block,1,Integer::sum);
        tiles.add(new Tile(x,y,z,types.indexOf(block)));
        minX=Math.min(minX,x);maxX=Math.max(maxX,x);
        minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
    }
    private String name(Block b){
        if(b==OrbitPrint.part)return "打印结构外壳";
        if(b==OrbitPrint.core)return "穹轨打印核心";
        return b.getName().getString();
    }
    void hologram(GuiGraphics g,int x,int y,int turns,int layer){
        int w=maxX-minX+1,d=maxZ-minZ+1;
        double scale=Math.min(10,Math.min(103.0/(w+d),66.0/(kind.height+(w+d)*.5)));
        int r=Math.max(1,(int)scale);
        g.drawManaged(()->{
            for(var t:tiles){
                if(layer>=0&&t.y!=layer)continue;
                double a=t.x-(minX+maxX)*.5,b=t.z-(minZ+maxZ)*.5;
                for(int i=0;i<turns;i++){double tmp=a;a=-b;b=tmp;}
                int u=x+(int)Math.round((a-b)*scale),v=y+(int)Math.round(((a+b)*.5+(kind.height-1)*.5-t.y)*scale);
                int col=t.type%3==0?0xff22d3ee:t.type%3==1?0xffa78bfa:0xff86efff;
                g.fill(u-r,v,u+r,v+r,0xff414377);
                g.fill(u-r,v,u,v+r,0xff194a68);
                g.fill(u-r,v-r/2,u+r,v+1,col);
            }
        });
    }
    void draw(GuiGraphics g,Font font,int layer){
        int w=maxX-minX+1,d=maxZ-minZ+1,h=kind.height;
        g.fill(9,33,148,164,ConsolePalette.SLOT);
        g.drawString(font,layer<0?"整机预览":"俯视  ·  第 "+(layer+1)+" / "+h+" 层",16,40,0xffe0edf0,false);
        int step=Math.min(22,Math.min(128/w,102/d));
        double scale=Math.min(15,Math.min(127.0/(w+d),103.0/(h+(w+d)*.5)));
        g.drawManaged(()->{
        for(var t:tiles){
            int color=COLORS[t.type%COLORS.length];
            if(layer>=0){
                if(t.y!=layer)continue;
                int x=78-w*step/2+(t.x-minX)*step,y=105-d*step/2+(t.z-minZ)*step;
                g.fill(x,y,x+step-1,y+step-1,color);
            }else{
                double a=t.x-(minX+maxX)*.5,b=t.z-(minZ+maxZ)*.5;
                int x=78+(int)Math.round((a-b)*scale),y=105+(int)Math.round(((a+b)*.5+(h-1)*.5-t.y)*scale);
                int r=Math.max(1,(int)scale);
                for(int i=-r;i<r;i++){
                    int top=y-r+Math.abs(i)/2;
                    g.fill(x+i,top,x+i+1,y+r-Math.abs(i)/2,i<0?0xff000000|((color&0xfefefe)>>1):0xff000000|((color&0xfcfcfc)>>2)*3);
                    g.fill(x+i,top,x+i+1,y-Math.abs(i)/2,color);
                }
            }
        }
        });
        g.drawString(font,types.size()+" 种方块  /  "+tiles.size()+" 格",156,38,ConsolePalette.TEXT,false);
        for(int i=0;i<types.size();i++){
            Block b=types.get(i);int y=57+15*i;
            g.fill(156,y,164,y+8,COLORS[i%COLORS.length]);
            String amount="×"+counts.get(b);
            g.drawString(font,font.plainSubstrByWidth(name(b),112-font.width(amount)),169,y,ConsolePalette.MUTED,false);
            g.drawString(font,amount,286-font.width(amount),y,ConsolePalette.CYAN,false);
        }
        g.drawString(font,"宽 "+w+"  深 "+d+"  高 "+h+(clear>0?"    另需留空 "+clear+" 格":""),11,177,ConsolePalette.MUTED,false);
    }
}
