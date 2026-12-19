package dev.voidaperture;

/** Bits 0..5 follow Direction.get3DDataValue(), bit 6 is independent of the selected faces. */
final class OutputSettings {
    static final int FACES=63, ON=64, DEFAULT=ON|FACES;
    private int bits=DEFAULT;
    private int cursor;

    int bits(){return bits;}
    void restore(int saved){bits=saved&DEFAULT;}
    int enabled(){return (bits&ON)==0?0:bits&FACES;}
    void toggle(int bit){if(bit>=0&&bit<=6)bits^=1<<bit;}
    /** A simulated fit is only a ceiling. Debit what the destination actually accepted. */
    static int transfer(int available,java.util.function.IntUnaryOperator simulate,java.util.function.IntUnaryOperator execute){
        if(available<=0)return 0;
        int proposed=simulate.applyAsInt(available);
        if(proposed<=0||proposed>available)return 0;
        int actual=execute.applyAsInt(proposed);
        return actual>=0&&actual<=proposed?actual:0;
    }

    int next(java.util.function.IntPredicate send){
        for(int i=0;i<6;i++){
            int side=(cursor+i)%6;
            if((enabled()&(1<<side))!=0&&send.test(side)){
                cursor=(side+1)%6;
                return side;
            }
        }
        return -1;
    }
}
