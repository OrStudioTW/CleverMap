package tw.orstudio.clevermap;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import java.util.function.*;

/** Optional, owned Android GPS demand. Never modifies Maps requests or persists location. */
final class AdaptiveLocation {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Settings settings;
    private final ModuleEntry module;
    private final Supplier<AdaptiveLocationPolicy.Input> input;
    private final AdaptiveLocationSession session;
    private final Runnable tick=this::refresh;
    private volatile AdaptiveLocationSession.Status status;
    private String diagnostic="";
    private long diagnosticAt;
    private Runnable observer=()->{};
    void observer(Runnable observer){this.observer=observer;}
    AdaptiveLocation(Context context,Settings settings,ModuleEntry module,Supplier<AdaptiveLocationPolicy.Input> input,Runnable wakeAlerts) {
        this.settings=settings;this.module=module;this.input=input;
        Runnable wake=()->main.post(()->{refresh();wakeAlerts.run();});
        session=new AdaptiveLocationSession(new AndroidBackend(context,wake),wake);
        status=new AdaptiveLocationSession.Status(new AdaptiveLocationPolicy.Decision(AdaptiveLocationPolicy.Mode.OFF,0,250,"OFF"),new LocationFixes().snapshot(SystemClock.elapsedRealtimeNanos()),false,0,"OK");
    }
    AdaptiveLocationSession.Status status(){return status;}
    int reminderMillis(){return status.decision().reminderMillis();}
    void refresh() {
        main.removeCallbacks(tick);
        var current=input.get();long now=SystemClock.elapsedRealtime();
        status=session.refresh(current,SystemClock.elapsedRealtimeNanos());settings.refreshAdaptive(status);
        String key=status.decision().mode()+"/"+status.requestedMillis()+"/"+status.fixes().quality()+"/"+status.reason()+"/"+status.observing()+"/"+HeightEvidence.status(status.fixes());
        if(settings.debugging(DebugFeature.LOCATION) && (!key.equals(diagnostic)||now-diagnosticAt>=1000)) {
            diagnostic=key;diagnosticAt=now;var fix=status.fixes();
            module.debug(DebugFeature.LOCATION,"location mode="+status.decision().mode()+" requestedMs="+status.requestedMillis()+" checkMs="+status.decision().reminderMillis()
                    +" observing="+status.observing()+" unique="+fix.unique()+" duplicates="+fix.duplicates()+" outOfOrder="+fix.outOfOrder()+" invalid="+fix.invalid()
                    +" ageMs="+fix.ageMillis()+" accuracyM="+(Float.isFinite(fix.accuracyMeters())?Math.round(fix.accuracyMeters()):-1)
                    +" meanFixMs="+Math.round(fix.meanFixMillis())+" meanDeliveryMs="+Math.round(fix.meanDeliveryMillis())+" quality="+fix.quality()
                    +" mock="+fix.mocked()+" reason="+status.reason()+" policy="+status.decision().reason()
                    +" height="+HeightEvidence.status(fix)+" evidence="+fix.height()+" heightExclusion=false");
        }
        if(current.active()||status.observing()||status.requestedMillis()!=0)main.postDelayed(tick,1000);
        observer.run();
    }
    private static final class AndroidBackend implements AdaptiveLocationSession.Backend {
        private final Context context;
        private final LocationManager manager;
        private final Runnable wake;
        private LocationListener passive,gps;
        AndroidBackend(Context context,Runnable wake){this.context=context;manager=context.getSystemService(LocationManager.class);this.wake=wake;}
        public boolean permitted(){return manager!=null&&context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
        public boolean gpsEnabled(){try{return manager!=null&&manager.isLocationEnabled()&&manager.isProviderEnabled(LocationManager.GPS_PROVIDER);}catch(RuntimeException ignored){return false;}}
        private LocationListener listener(Consumer<LocationFixes.Fix> consumer) {
            return new LocationListener() {
                public void onLocationChanged(Location location){var fix=LocationSampling.metadata(location,SystemClock.elapsedRealtimeNanos());if(fix!=null)consumer.accept(fix);}
                public void onProviderDisabled(String provider){wake.run();}
                public void onProviderEnabled(String provider){wake.run();}
            };
        }
        // Executed with Maps' context/UID, not the standalone module manifest.
        // Check the host grant here as well as in the session, including revocation races.
        @android.annotation.SuppressLint("MissingPermission")
        public void passive(Consumer<LocationFixes.Fix> consumer) {
            if(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Host location permission unavailable");
            passive=listener(consumer);
            try{manager.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER,0,0,passive,Looper.getMainLooper());}
            catch(SecurityException error){throw new IllegalStateException("Passive location permission unavailable",error);}
        }
        @android.annotation.SuppressLint("MissingPermission")
        public void gps(long interval,long duration,Consumer<LocationFixes.Fix> consumer) {
            if(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Host location permission unavailable");
            gps=listener(consumer);
            try{manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,LocationSampling.request(interval,duration),context.getMainExecutor(),gps);}
            catch(SecurityException error){throw new IllegalStateException("GPS location permission unavailable",error);}
        }
        public void removePassive(){if(passive!=null){try{manager.removeUpdates(passive);passive=null;}catch(SecurityException error){throw new IllegalStateException("Passive cleanup unavailable",error);}}}
        public void removeGps(){if(gps!=null){try{manager.removeUpdates(gps);gps=null;}catch(SecurityException error){throw new IllegalStateException("GPS cleanup unavailable",error);}}}
    }
}
