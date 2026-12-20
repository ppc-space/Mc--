package dev.voidaperture.orbitprint;

import java.util.*;

/** Immutable bill and allowed transitions. Quantities are always in units, never stacks. */
final class WarpOrder {
    record Ingredient(String id,String name,int required){}
    static final List<Ingredient> BILL=List.of(
        new Ingredient("minecraft:copper_ingot","铜锭",400),
        new Ingredient("minecraft:iron_ingot","铁锭",370),
        new Ingredient("void_aperture:rift_iron_ingot","隙铁锭",36),
        new Ingredient("void_aperture:phase_tungsten_ingot","相钨锭",16),
        new Ingredient("void_aperture:raw_refraction","折光原晶",26),
        new Ingredient("minecraft:obsidian","黑曜石",90),
        new Ingredient("minecraft:glass","玻璃",44),
        new Ingredient("minecraft:amethyst_shard","紫水晶碎片",22),
        new Ingredient("minecraft:amethyst_block","紫水晶块",8),
        new Ingredient("minecraft:quartz","下界石英",8),
        new Ingredient("minecraft:gold_ingot","金锭",7),
        new Ingredient("minecraft:redstone","红石粉",18),
        new Ingredient("minecraft:polished_deepslate","磨制深板岩",4),
        new Ingredient("minecraft:beacon","原版信标",4),
        new Ingredient("minecraft:lodestone","磁石",1),
        new Ingredient("minecraft:comparator","红石比较器",1));
    enum Stage { MATERIALS, DEPLOYED, SEALED }
    final Stage stage;
    final WarpKind kind;
    final UUID owner,identity;
    private final int[] held;
    WarpOrder(UUID owner,UUID identity,Stage stage,int[] quantities){
        this(owner,identity,stage,quantities,WarpKind.ORBIT);
    }
    WarpOrder(UUID owner,UUID identity,Stage stage,int[] quantities,WarpKind kind){
        this.kind=Objects.requireNonNull(kind);
        this.owner=Objects.requireNonNull(owner);this.identity=Objects.requireNonNull(identity);
        this.stage=Objects.requireNonNull(stage);
        if(quantities.length!=BILL.size())throw new IllegalArgumentException("bill length");
        held=quantities.clone();
        for(int i=0;i<held.length;i++)
            if(held[i]<0||held[i]>kind.required(i)||stage!=Stage.MATERIALS&&held[i]!=0)
                throw new IllegalArgumentException("invalid escrow");
    }
    static WarpOrder fresh(UUID owner){return fresh(owner,WarpKind.ORBIT);}
    static WarpOrder fresh(UUID owner,WarpKind kind){return new WarpOrder(owner,UUID.randomUUID(),Stage.MATERIALS,new int[BILL.size()],kind);}
    int[] amounts(){return held.clone();}
    int count(int i){return held[i];}
    boolean empty(){return stage==Stage.MATERIALS&&Arrays.stream(held).allMatch(n->n==0);}
    int cost(){return switch(stage){case MATERIALS->kind.cost;case SEALED->kind.move;case DEPLOYED->0;};}
    boolean ready(){
        if(stage!=Stage.MATERIALS)return stage==Stage.SEALED;
        for(int i=0;i<held.length;i++)if(held[i]!=kind.required(i))return false;
        return true;
    }
    WarpOrder submit(int[] available){
        if(stage!=Stage.MATERIALS||available.length!=held.length)throw new IllegalStateException();
        int[] next=amounts();
        for(int i=0;i<held.length;i++){
            if(available[i]<0)throw new IllegalArgumentException();
            next[i]+=Math.min(available[i],kind.required(i)-held[i]);
        }
        return new WarpOrder(owner,identity,stage,next,kind);
    }
    WarpOrder deploy(){return deploy(owner);}
    WarpOrder deploy(UUID operator){
        if(!ready())throw new IllegalStateException();
        return new WarpOrder(operator,identity,Stage.DEPLOYED,new int[held.length],kind);
    }
    WarpOrder recover(){
        if(stage!=Stage.DEPLOYED)throw new IllegalStateException();
        return new WarpOrder(owner,identity,Stage.SEALED,new int[held.length],kind);
    }
}
