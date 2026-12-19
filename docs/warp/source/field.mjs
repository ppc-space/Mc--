// Render the real horizontal outline with just a pair of stand-in block coordinates.
import fs from 'node:fs';
import {execFileSync} from 'node:child_process';
const read=n=>fs.readFileSync('src/main/java/dev/voidaperture/orbitprint/'+n+'.java','utf8');
const field=read('WarpField');
const source=`import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.io.File;
import javax.imageio.ImageIO;
class RangeProof{
    record BlockPos(int getX,int getZ){}
    static class WarpLayout { ${read('WarpLayout').match(/static boolean inRange[^\n]+/)[0]} }
    static ${field.slice(field.indexOf('final class WarpField'))}
    public static void main(String[] args)throws Exception{
        var img=new BufferedImage(1056,354,BufferedImage.TYPE_INT_RGB);
        var g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,18));
        g.setColor(new Color(0x14242e));g.fillRect(0,0,1056,354);
        var base=new BlockPos(0,0);
        var nodes=new ArrayList<BlockPos>();
        var cyan=new Color(0x48eadf);var amber=new Color(0xffb443);
        for(int i=0;i<3;i++){
            if(i==1)nodes.add(new BlockPos(30,0));
            if(i==2)nodes.add(new BlockPos(-22,-21));
            int cx=175+352*i,cy=184;
            g.setColor(new Color(0x1c303b));g.fillRect(cx-171,5,342,344);
            g.setStroke(new BasicStroke(1f));g.setColor(new Color(0x28404a));
            for(int d=-6;d<=6;d++){
                g.drawLine(cx+d*24,49,cx+d*24,332);
                g.drawLine(cx-155,cy+d*24,cx+155,cy+d*24);
            }
            g.setColor(new Color(0xeff7fc));
            String caption=i==0?"主站  /  32 格":"主站  +  "+i+" 颗水晶";
            g.drawString(caption,cx-g.getFontMetrics().stringWidth(caption)/2,33);
            for(int x=-56;x<=56;x++)for(int z=-56;z<=56;z++){
                int zone=WarpField.zone(base,nodes,x,z);
                if(zone==0)continue;
                g.setColor(new Color(zone==1?0x2938d4cd:0x35ffb443,true));
                g.fillRect(cx+x*3,cy+z*3,3,3);
            }
            g.setStroke(new BasicStroke(2f));
            for(var e:WarpField.outline(base,nodes)){
                int x=cx+3*e.x(),z=cy+3*e.z();
                g.setColor(e.extension()?amber:cyan);
                g.drawLine(x,z,x+3*e.dx(),z+3*e.dz());
            }
            g.setColor(cyan);g.drawRect(cx-6,cy-6,15,15);g.fillRect(cx-1,cy-1,5,5);
            g.setColor(amber);
            for(var c:nodes){
                int x=cx+3*c.getX()+1,y=cy+3*c.getZ()+1;
                g.fillPolygon(new int[]{x,x+7,x,x-7},new int[]{y-9,y,y+9,y},4);
            }
        }
        ImageIO.write(img,"png",new File("docs/warp/field.png"));
    }
}`;
fs.mkdirSync('build',{recursive:true});
fs.writeFileSync('build/RangeProof.java',source);
execFileSync('java',['-Dfile.encoding=UTF-8','-Djava.awt.headless=true','build/RangeProof.java'],{stdio:'inherit'});
