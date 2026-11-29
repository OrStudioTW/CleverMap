package tw.orstudio.clevermap;

import java.util.ArrayDeque;

/** Metadata only. Never holds a coordinate, route, wall-clock time or a Location object. */
final class LocationFixes {
    record Fix(long stampNanos,long receivedNanos,float accuracyMeters,boolean mocked,HeightEvidence.Observation height) {
        Fix(long stampNanos,long receivedNanos,float accuracyMeters,boolean mocked) { this(stampNanos,receivedNanos,accuracyMeters,mocked,HeightEvidence.Observation.UNKNOWN); }
    }
    enum Quality { UNKNOWN, GOOD, LOW, STALE }
    record Snapshot(long unique,long duplicates,long outOfOrder,long invalid,long ageMillis,float accuracyMeters,
                    double meanFixMillis,double meanDeliveryMillis,int intervals,boolean mocked,Quality quality,HeightEvidence.Observation height) {
        boolean fresh(){return quality==Quality.GOOD||quality==Quality.LOW;}
        Snapshot(long unique,long duplicates,long outOfOrder,long invalid,long ageMillis,float accuracyMeters,
                 double meanFixMillis,double meanDeliveryMillis,int intervals,boolean mocked,Quality quality) {
            this(unique,duplicates,outOfOrder,invalid,ageMillis,accuracyMeters,meanFixMillis,meanDeliveryMillis,intervals,mocked,quality,HeightEvidence.Observation.UNKNOWN);
        }
    }
    private final ArrayDeque<Double> fixIntervals=new ArrayDeque<>(),deliveryIntervals=new ArrayDeque<>();
    private long stamp=-1,received=-1,unique,duplicates,outOfOrder,invalid;
    private float accuracy=Float.NaN;
    private boolean mocked;
    private HeightEvidence.Observation height=HeightEvidence.Observation.UNKNOWN;
    void clearHeight(){height=HeightEvidence.Observation.UNKNOWN;}
    boolean accept(Fix fix) {
        if(fix.stampNanos()<=0 || fix.receivedNanos()<fix.stampNanos() || received>fix.receivedNanos()){invalid++;return false;}
        if(fix.stampNanos()==stamp){duplicates++;return false;}
        if(fix.stampNanos()<stamp){outOfOrder++;return false;}
        if(stamp>0) {
            double delta=(fix.stampNanos()-stamp)/1e6;
            if(delta>10000){fixIntervals.clear();deliveryIntervals.clear();}
            else {add(fixIntervals,delta);add(deliveryIntervals,(fix.receivedNanos()-received)/1e6);}
        }
        stamp=fix.stampNanos();received=fix.receivedNanos();accuracy=fix.accuracyMeters();mocked=fix.mocked();
        height=fix.height()==null?HeightEvidence.Observation.UNKNOWN:fix.height();unique++;return true;
    }
    private static void add(ArrayDeque<Double> window,double value){window.addLast(value);while(window.size()>8)window.removeFirst();}
    private static double mean(ArrayDeque<Double> window){return window.isEmpty()?-1:window.stream().mapToDouble(v->v).average().orElse(-1);}
    Snapshot snapshot(long nowNanos) {
        long age=stamp<=0||nowNanos<stamp?-1:(nowNanos-stamp)/1000000;
        Quality quality=age<0?Quality.UNKNOWN:age>3000?Quality.STALE:!Float.isFinite(accuracy)||accuracy<0?Quality.UNKNOWN:accuracy<=25?Quality.GOOD:Quality.LOW;
        return new Snapshot(unique,duplicates,outOfOrder,invalid,age,accuracy,mean(fixIntervals),mean(deliveryIntervals),fixIntervals.size(),mocked,quality,height);
    }
}
