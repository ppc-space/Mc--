package dev.voidaperture.orbitprint;

import java.util.List;

/** Shared packing rules; the caller stages in a copy and discards that copy on any failure. */
final class RefundPacking {
    private RefundPacking(){}
    interface Slots<T> {
        boolean empty(T value);
        boolean merge(T into,T sample);
        int count(T value);
        int cap(T value);
        T withCount(T value,int count);
    }
    static <T> boolean add(List<T> slots,T sample,int remaining,Slots<T> access){
        for(int i=0;i<slots.size()&&remaining>0;i++){
            var stack=slots.get(i);
            if(access.empty(stack)||!access.merge(stack,sample))continue;
            int n=Math.min(remaining,Math.max(0,access.cap(stack)-access.count(stack)));
            if(n>0)slots.set(i,access.withCount(stack,access.count(stack)+n));
            remaining-=n;
        }
        for(int i=0;i<slots.size()&&remaining>0;i++){
            if(!access.empty(slots.get(i)))continue;
            int n=Math.min(remaining,access.cap(sample));
            slots.set(i,access.withCount(sample,n));remaining-=n;
        }
        return remaining==0;
    }
}
