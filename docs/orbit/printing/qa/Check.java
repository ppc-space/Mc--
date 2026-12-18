import dev.voidaperture.orbitprint.Blueprint;
import java.util.*;
import static dev.voidaperture.orbitprint.Blueprint.*;
class Check {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  Set<String> coords=new HashSet<>();int prev=-1;
  for(Cell c:PLAN){
   check(c.y()>=prev&&c.y()<=32&&Math.abs(c.x())<=14&&Math.abs(c.z())<=14);
   check(coords.add(c.x()+","+c.y()+","+c.z()));prev=c.y();
   System.out.println(c.x()+","+c.y()+","+c.z()+","+c.material().ordinal());
  }
  check(!coords.contains("0,0,14")&&coords.size()==722);
  for(int r=0;r<4;r++){
   Set<String> placed=new HashSet<>();
   for(Cell c:PLAN){
    int x=rotatedX(r,c.x(),c.z()-14),z=rotatedZ(r,c.x(),c.z()-14);
    check(placed.add(x+","+c.y()+","+z));
    check(c.y()!=0||x!=0||z!=0);
    check(rotatedX(-r,x,z)==c.x()&&rotatedZ(-r,x,z)==c.z()-14);
   }
   for(var v:VOLUME){
    int x=rotatedX(r,v.x(),v.z()-14),z=rotatedZ(r,v.x(),v.z()-14);
    check(Math.abs(v.x())<=14&&Math.abs(v.z())<=14&&v.y()>=0&&v.y()<=31);
    check(placed.add(x+","+v.y()+","+z));
    check(v.y()!=0||x!=0||z!=0);
   }
   check(placed.size()==TOTAL&&TOTAL==2022);
   check(PLAN.get(CONSOLE).equals(new Cell(0,2,14,Material.FRAME)));
   check(rotatedX(r,0,0)==0&&rotatedZ(r,0,0)==0&&skin(CONSOLE,r,true)==15);
   check(!placed.contains(rotatedX(r,3,0)+",1,"+rotatedZ(r,3,0)));
   for(int i=0;i<TOTAL;i++)check(skin(i,r,true)>0&&skin(i,r,true)<=15);
   check(rotatedX(r,0,-14)==new int[]{0,14,0,-14}[r]);
   check(rotatedZ(r,0,-14)==new int[]{-14,0,14,0}[r]);
  }
  BitSet done=new BitSet();int[] stock=remaining(done);
  check(Arrays.equals(stock,new int[]{686,32,4}));
  for(int k=0;k<3;k++){stock[k]--;check(!enough(remaining(done),stock));stock[k]++;}
  for(int i=0;i<SIZE;i++){
    check(enough(remaining(done),stock));stock[PLAN.get(i).material().ordinal()]--;done.set(i);
    check(BitSet.valueOf(done.toLongArray()).equals(done));
  }
  check(Arrays.equals(stock,new int[3])&&done.nextClearBit(0)==722);
  for(int i=0;i<SIZE;i++){done.clear(i);check(remaining(done)[PLAN.get(i).material().ordinal()]==1);done.set(i);}
  if(args.length>0)try(var out=new java.io.PrintWriter(args[0])){
   for(int i=0;i<SIZE;i++){var c=PLAN.get(i);out.println(c.x()+","+c.y()+","+c.z()+","+skin(i,0,true));}
   for(var v:VOLUME)out.println(v.x()+","+v.y()+","+v.z()+","+v.skin());
  }catch(java.io.IOException e){throw new RuntimeException(e);}
  System.err.println("PASS four orientations x "+TOTAL+" collision cells / inventory shortages / resume / all single-slot repairs");
 }
}
