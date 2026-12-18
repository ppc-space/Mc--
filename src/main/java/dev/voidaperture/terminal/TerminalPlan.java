package dev.voidaperture.terminal;

import java.util.*;

/** Inspectable, bounded, stack-free blueprint. Local coordinates use the centre chunk's NW corner. */
public final class TerminalPlan {
    private TerminalPlan() {}
    /** Do not reorder: existing saves store the marker block state's ordinal. */
    public enum Material {
        STONE, GLASS, AMETHYST_BLOCK, COPPER_BLOCK, POLISHED_DEEPSLATE, POLISHED_BLACKSTONE,
        BASALT, QUARTZ_BLOCK, IRON_BLOCK, GOLD_BLOCK, DARK_PRISMARINE, REDSTONE_LAMP
    }
    public static boolean inPlane(int x,int y,int z){return x>=-32&&x<=47&&z>=-32&&z<=47&&y>=-2048&&y<=2047;}
    public record Cell(int x,int y,int z,Material material) {}
    public static List<Cell> parse(List<String> pages){
        if(pages.size()>8)throw new IllegalArgumentException("pages");
        var cells=new ArrayList<Cell>();
        var used=new HashSet<List<Integer>>();
        for(String page:pages){
            if(page.length()>1024)throw new IllegalArgumentException("page");
            for(String line:page.split("\\R")){
                if(line.isBlank())continue;
                String[] parts=line.trim().split("\\s+");
                if(parts.length!=4||cells.size()>=32)throw new IllegalArgumentException("row");
                int x=Integer.parseInt(parts[0]),y=Integer.parseInt(parts[1]),z=Integer.parseInt(parts[2]);
                if(!inPlane(x,y,z)||!used.add(List.of(x,y,z)))throw new IllegalArgumentException("cell");
                Material m=Material.valueOf(parts[3].toUpperCase(Locale.ROOT));
                cells.add(new Cell(x,y,z,m));
            }
        }
        if(cells.isEmpty())throw new IllegalArgumentException("blank");
        return List.copyOf(cells);
    }
    public static int coordinate(int centre,int offset){return Math.addExact(Math.multiplyExact(Math.floorDiv(centre,16),16), offset);}
}
