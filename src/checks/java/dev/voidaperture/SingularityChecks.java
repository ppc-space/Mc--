package dev.voidaperture;

import java.util.*;
import static dev.voidaperture.SingularityShape.*;

public final class SingularityChecks {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("check "+n);n++;}
    public static void main(String... args) {
        // At 60 display frames/s every PixelFX frame must appear twice in four seconds.
        for(int i=0;i<240;i++){
            long tick=i/3;
            float partial=(i%3)/3f;
            int slot=HorizonAnimation.frame(tick,partial);
            check(slot==i/2);
            check(slot==HorizonAnimation.frame(tick+8000000000L,partial));
            var uv=HorizonAnimation.FRAMES[slot];
            check((int)(uv.left()*10)==slot%10&&(int)(uv.right()*10)==slot%10);
            check((int)(uv.top()*12)==slot/10&&(int)(uv.bottom()*12)==slot/10);
        }
        check(HorizonAnimation.frame(79,1)==0);
        check(HorizonAnimation.visibility(0)==0&&HorizonAnimation.visibility(2)==1);
        check(HorizonAnimation.visibility(44)==.5f&&HorizonAnimation.visibility(48)==0);
        for(int f=0;f<4;f++) {
            var cells=rotated(f);
            check(cells.size()==53);
            var unique=new HashSet<List<Integer>>();
            for(Cell c:cells){
                check(unique.add(List.of(c.x(),c.y(),c.z())));
                if(c.type()=='L'){
                    var mid=cells.stream().filter(x->x.center()).findFirst().orElseThrow();
                    check(c.x()+2*DX[c.facing()]==mid.x() && c.z()+2*DZ[c.facing()]==mid.z());
                }
                if(c.type()=='C')check(c.x()==0 && c.y()==0 && c.z()==0);
                if(c.type()=='I'||c.type()=='O')check(c.facing()==((f+(c.type()=='I'?1:3))&3));
            }
            for(var e:Map.of('F',41,'L',4,'+',5,'C',1,'I',1,'O',1).entrySet())
                check(cells.stream().filter(c->c.type()==e.getKey()).count()==e.getValue());
            check(cells.stream().filter(Cell::center).count()==1);
            var center=cells.stream().filter(Cell::center).findFirst().orElseThrow();
            check(center.x()==-2*DX[f]&&center.z()==-2*DZ[f]&&center.y()==2);
            for(Cell missing:cells){
                check(firstFailure(cells,x->x!=missing).equals(missing));
            }
            check(firstFailure(cells,x->true)==null);
        }
        var north=rotated(0);
        check(north.contains(new Cell(2,0,2,'I',1,false)));
        check(north.contains(new Cell(-2,0,2,'O',3,false)));
        var line=new Line();
        for(int i=0;i<199;i++)check(line.calculate(200));
        check(!line.stable(200));
        check(line.calculate(200)&&line.stable(200)&&!line.calculate(200));
        for(int i=0;i<60;i++)line.produce(20);
        check(line.count==3&&line.progress==0);
        for(int i=0;i<20000;i++)line.produce(20);
        check(line.count==576 && line.progress==0);
        check(line.extract(9,1,true)==0 && line.extract(8,1,true)==1 && line.count==576);
        check(line.extract(8,1,false)==1 && line.count==575);
        for(int i=0;i<19;i++)line.produce(20);
        check(line.count==575 && line.progress==19);
        line.stop();check(line.progress==0 && line.count==575);
        System.out.println("VA SINGULARITY PASS checks="+n);
    }
}
