package studio.nexttake;

import java.util.*;

final class DialStops {
    static final int[] ISO={50,64,80,100,125,160,200,250,320,400,500,640,800,1000,1250,1600,2000,2500,3200,4000,5000,6400,8000,10000,12800,16000,20000,25600,32000,40000,51200,64000,80000,102400};
    static final int[] SPEED={24,25,30,40,48,50,60,80,100,120,125,160,200,240,250,320,400,500,640,800,1000,1250,1600,2000,2500,3200,4000,5000,6400,8000,10000,16000,32000};
    static final int[] RATES={24,25,30,48,50,60};
    static final String[] ASSIST={"Clean preview","Zebra stripes","False color","Focus peaking"};

    static List<Integer> supported(int[] stops,int low,int high,int start){
        TreeSet<Integer> values=new TreeSet<>();
        if(low<=high){
            values.add(low);values.add(high);
            for(int v:stops)if(v>=low && v<=high)values.add(v);
            if(start>=low && start<=high)values.add(start);
        }
        return new ArrayList<>(values);
    }
}
