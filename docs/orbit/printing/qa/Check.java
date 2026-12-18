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
  BitSet done=new BitSet();int[] stock=remaining(done);
  check(Arrays.equals(stock,new int[]{686,32,4}));
  for(int k=0;k<3;k++){stock[k]--;check(!enough(remaining(done),stock));stock[k]++;}
  for(int i=0;i<SIZE;i++){
    check(enough(remaining(done),stock));stock[PLAN.get(i).material().ordinal()]--;done.set(i);
    check(BitSet.valueOf(done.toLongArray()).equals(done));
  }
  check(Arrays.equals(stock,new int[3])&&done.nextClearBit(0)==722);
  for(int i=0;i<SIZE;i++){done.clear(i);check(remaining(done)[PLAN.get(i).material().ordinal()]==1);done.set(i);}
  System.err.println("PASS 722 positions / inventory shortages / resume / all single-slot repairs");
 }
}
