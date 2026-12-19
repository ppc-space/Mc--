package dev.voidaperture;

/** Missing mode in older saves means the original two local buffers. */
enum SupplyMode {
    BUFFER("仓储"), FEED("供料"), POWER("折能");

    final String label;
    SupplyMode(String label){this.label=label;}
    static final int BANK_BATCH=160;
    static final int CAPACITY=800;

    static SupplyMode preferred(boolean supply,boolean consumer,boolean acceptsItems){
        if(supply&&consumer)return POWER;
        return acceptsItems?FEED:BUFFER;
    }
    SupplyMode next(boolean power,boolean feed){
        if(this==BUFFER&&feed)return FEED;
        if(this!=POWER&&power)return POWER;
        return BUFFER;
    }
    static int request(int perOrder,int orders,boolean continuous,int present,int limit){
        if(perOrder<=0||present<0||limit<=0)return 0;
        int target=continuous?64:perOrder*Math.max(0,Math.min(orders,64));
        return Math.max(0,Math.min(limit,Math.min(64,target)-present));
    }
}
