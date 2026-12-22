package dev.voidaperture;

/** One server menu per viewer. A replaced station cannot inherit a prior click. */
final class MoveConfirmation {
    private Object target;
    private long started;
    boolean pending(Object station,long tick){
        if(station==null||target!=station||tick<started||tick-started>=100)clear();
        return target!=null;
    }
    boolean confirm(Object station,long tick){
        if(pending(station,tick)){clear();return true;}
        target=station;started=tick;return false;
    }
    void clear(){target=null;}
}
