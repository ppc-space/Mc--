package dev.voidaperture;

/** Missing mode in older saves means the original two local buffers. */
enum SupplyMode {
    BUFFER("物品"), FEED("供料"), POWER("传能"), EXPRESS("快运");

    static final int EXPRESS_COST=4, EXPRESS_BATCH=32;
    boolean freight(){return this==BUFFER||this==EXPRESS;}

    final String label;
    SupplyMode(String label){this.label=label;}
    static final int BANK_BATCH=160;
    static final int CAPACITY=800;

    // EXPRESS is a speed setting of the item aperture, not a separate physical item.
    SupplyMode kind(){return freight()?BUFFER:this;}
    boolean compatible(SupplyMode other){return kind()==other.kind();}
    SupplyMode toggle(){return freight()?(this==BUFFER?EXPRESS:BUFFER):this;}
    static int request(int perOrder,int orders,boolean continuous,int present,int limit){
        if(perOrder<=0||present<0||limit<=0)return 0;
        int target=continuous?64:perOrder*Math.max(0,Math.min(orders,64));
        return Math.max(0,Math.min(limit,Math.min(64,target)-present));
    }
}
