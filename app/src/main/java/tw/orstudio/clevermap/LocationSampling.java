package tw.orstudio.clevermap;

import android.location.*;
import android.os.Build;

/** Platform request/metadata boundary, independently testable without a host process. */
final class LocationSampling {
    static LocationFixes.Fix metadata(Location location,long receivedNanos) {
        if(!LocationManager.GPS_PROVIDER.equals(location.getProvider()))return null;
        boolean hasAltitude=location.hasAltitude();
        double altitude=hasAltitude?location.getAltitude():Double.NaN;
        boolean hasMsl=false;double msl=Double.NaN;float verticalAccuracy=Float.NaN;float mslAccuracy=Float.NaN;
        if(location.hasVerticalAccuracy()) verticalAccuracy=location.getVerticalAccuracyMeters();
        if(Build.VERSION.SDK_INT>=34) {
            hasMsl=location.hasMslAltitude();
            if(hasMsl) msl=location.getMslAltitudeMeters();
            if(location.hasMslAltitudeAccuracy()) mslAccuracy=location.getMslAltitudeAccuracyMeters();
        }
        HeightEvidence.Observation height=new HeightEvidence.Observation(hasAltitude,altitude,hasMsl,msl,verticalAccuracy,mslAccuracy,
                new HeightEvidence.Position(location.getLatitude(),location.getLongitude()));
        return new LocationFixes.Fix(location.getElapsedRealtimeNanos(),receivedNanos,location.hasAccuracy()?location.getAccuracy():Float.NaN,location.isMock(),height);
    }
    static LocationRequest request(long interval,long duration) {
        return new LocationRequest.Builder(interval).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                .setMinUpdateIntervalMillis(Math.min(250,interval)).setMinUpdateDistanceMeters(0)
                .setMaxUpdateDelayMillis(0).setDurationMillis(duration).build();
    }
}
