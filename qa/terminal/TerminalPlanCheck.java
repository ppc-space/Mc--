package dev.voidaperture.terminal;

import java.util.*;

public final class TerminalPlanCheck {
    static int cases;
    static void check(boolean state){cases++;if(!state)throw new AssertionError(cases);}
    static void reject(String s){
        try{TerminalPlan.parse(List.of(s));throw new AssertionError(s);}
        catch(IllegalArgumentException ex){cases++;}
    }
    public static void main(String[] argv){
        for(int host=-1025;host<=1025;host++){
            int c=Math.floorDiv(host,16);
            int first=TerminalPlan.coordinate(host,-32);
            int last=TerminalPlan.coordinate(host,47);
            check(last-first==79);
            check((first>>4)==c-2);
            check((last>>4)==c+2);
            for(int delta=-32;delta<=47;delta++){
                int addr=TerminalPlan.coordinate(host,delta);
                check((addr>>4)==c+Math.floorDiv(delta,16));
            }
        }
        var v=TerminalPlan.parse(List.of(" -32 -64 47 glass\r\n 47 319 -32 stone","\n 0 255 0 amethyst_block\n"));
        check(v.size()==3&&v.get(0).material()==TerminalPlan.Material.GLASS);
        check(v.get(0).y()==-64&&v.get(1).y()==319);
        for(String s:List.of("","0 10","0 10 0 terminal_spatial_matter","33 a 0 stone","-33 64 0 stone",
                "48 64 0 stone","0 2048 0 stone","48 64 0 glass","0 64 -33 copper_block",
                "0 64 0 stone\n0 64 0 glass","0 64 0 minecraft:stone"))reject(s);
        var rows=new ArrayList<String>(); for(int i=0;i<32;i++)rows.add(i+" 64 0 stone");
        check(TerminalPlan.parse(List.of(String.join("\n",rows))).size()==32);
        rows.add("32 64 0 stone");reject(String.join("\n",rows));
        reject(" ".repeat(1025));
        try{TerminalPlan.parse(Collections.nCopies(9,"0 0 0 stone"));throw new AssertionError();}
        catch(IllegalArgumentException ex){cases++;}
        try{v.add(new TerminalPlan.Cell(1,64,1,TerminalPlan.Material.STONE));throw new AssertionError();}
        catch(UnsupportedOperationException ex){cases++;}
        System.out.println("terminal planner: "+cases+" assertions");
    }
}
