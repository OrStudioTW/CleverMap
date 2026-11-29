package tw.orstudio.clevermap;

import java.util.function.Consumer;

/** Owns only its two listeners. Backend callbacks are serialized by the Android main executor. */
final class AdaptiveLocationSession {
    interface Backend {
        boolean permitted();boolean gpsEnabled();
        void passive(Consumer<LocationFixes.Fix> callback);
        void gps(long interval,long duration,Consumer<LocationFixes.Fix> callback);
        void removePassive();void removeGps();
    }
    record Status(AdaptiveLocationPolicy.Decision decision,LocationFixes.Snapshot fixes,boolean observing,long requestedMillis,String reason) {}
    private final Backend backend;
    private final Runnable wake;
    private LocationFixes fixes=new LocationFixes();
    private AdaptiveLocationPolicy policy=new AdaptiveLocationPolicy();
    private long generation=Long.MIN_VALUE,epoch,requestEpoch,passiveEpoch,period,leaseEnds,retryAfter;
    private String target="";
    private boolean observing,passiveReady,active;
    AdaptiveLocationSession(Backend backend,Runnable wake){this.backend=backend;this.wake=wake;}
    private void accept(long expected,long request,LocationFixes.Fix fix) {
        if(!active || epoch!=expected || (request>=0?requestEpoch!=request:passiveEpoch!=-request-1))return;
        if(fixes.accept(fix))wake.run();
    }
    Status refresh(AdaptiveLocationPolicy.Input input,long nowNanos) {
        long now=nowNanos/1000000;
        if(generation!=input.generation() || !input.active()) {
            active=false;epoch++;requestEpoch++;release();generation=input.generation();target="";
            policy=new AdaptiveLocationPolicy();if(input.active())fixes=new LocationFixes();retryAfter=0;
        }
        active=input.active();
        String reason="OK";
        if(active && !backend.permitted()){active=false;epoch++;requestEpoch++;release();reason="PERMISSION";}
        if(!active) {
            fixes.clearHeight();
            var off=policy.update(new AdaptiveLocationPolicy.Input(input.generation(),false,"",0,0,-1,-1,-1),fixes.snapshot(nowNanos),now);
            return new Status(off,fixes.snapshot(nowNanos),observing,period,period!=0||observing?"CLEANUP_RETRY":reason);
        }
        if(observing&&!passiveReady)try{removePassive();}catch(RuntimeException error){reason="CLEANUP_RETRY";}
        if(active && !observing && now>=retryAfter)try {
            long token=epoch,listener=++passiveEpoch;observing=true;passiveReady=false;
            backend.passive(f->accept(token,-listener-1,f));passiveReady=true;
        }catch(RuntimeException error){try{removePassive();}catch(RuntimeException ignored){}retryAfter=now+5000;reason="PASSIVE_UNAVAILABLE";}
        var decision=policy.update(active?input:new AdaptiveLocationPolicy.Input(input.generation(),false,"",0,0,-1,-1,-1),fixes.snapshot(nowNanos),now);
        long desired=active&&observing&&passiveReady&&backend.gpsEnabled()?decision.requestMillis():0;
        if(!input.target().equals(target)) {
            try{removeGps();}catch(RuntimeException error){reason="CLEANUP_RETRY";}
            target=input.target();
        }
        if(period!=desired || period!=0&&now>=leaseEnds-2000) {
            try {
                removeGps();
                if(desired>0 && now>=retryAfter) {
                    long token=epoch,request=++requestEpoch;
                    // The platform lease is a final bound even if the host stops sending events.
                    period=desired;leaseEnds=now+15000;backend.gps(desired,15000,f->accept(token,request,f));
                }
            }catch(RuntimeException error){reason="REQUEST_UNAVAILABLE";retryAfter=now+5000;try{removeGps();}catch(RuntimeException ignored){}}
        }
        return new Status(decision,fixes.snapshot(nowNanos),observing,period,reason);
    }
    private void removeGps(){if(period!=0){requestEpoch++;backend.removeGps();period=0;leaseEnds=0;}}
    private void removePassive(){passiveReady=false;passiveEpoch++;backend.removePassive();observing=false;}
    private void release() {
        try{removeGps();}catch(RuntimeException ignored){/* lease expires within15s; retry next refresh */}
        if(observing)try{removePassive();}catch(RuntimeException ignored){/* retry next refresh */}
    }
}
