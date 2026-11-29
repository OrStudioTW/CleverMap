package tw.orstudio.clevermap;

import android.location.Location;
import android.os.Build;
import android.os.Bundle;

/** Synthetic Location objects exercise real platform flags. No GPS requests or road-level truth. */
final class HeightMetadataInstrumentation {
    private int checks;
    private void require(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    static Bundle verify(android.content.Context context){return new HeightMetadataInstrumentation().run(context);}
    private Bundle run(android.content.Context context) {
        Bundle result=new Bundle();
        try {
            Location location=new Location("gps");location.setElapsedRealtimeNanos(1_000_000_000L);location.setAccuracy(3);
            location.setLatitude(25.123456);location.setLongitude(121.987654);
            var fix=LocationSampling.metadata(location,1_001_000_000L);
            require(fix!=null&&!fix.height().hasAny(),"Missing height flags stay missing");
            require(fix.height().position().latitude()==25.123456&&fix.height().position().longitude()==121.987654,"Same platform observation supplies ephemeral position");
            require(!fix.toString().contains("25.123456")&&!fix.toString().contains("121.987654"),"Position redacted from diagnostics");
            require(Float.isNaN(fix.height().verticalAccuracyMeters()),"Missing vertical accuracy stays unknown");
            location.setAltitude(12345.625);location.setVerticalAccuracyMeters(31.25f);
            fix=LocationSampling.metadata(location,1_001_000_000L);
            require(fix.height().hasAltitude()&&fix.height().altitudeMeters()==12345.625,"WGS84 ellipsoid height extracted");
            require(fix.height().verticalAccuracyMeters()==31.25f,"Vertical68 distinct from horizontal3m");
            require(!fix.height().hasMslAltitude(),"Ellipsoid height does not manufacture MSL");
            require(!fix.toString().contains("12345.625"),"Record diagnostics redact absolute height");
            if(Build.VERSION.SDK_INT>=34) {
                location.setMslAltitudeMeters(-678.125);location.setMslAltitudeAccuracyMeters(42.5f);
                fix=LocationSampling.metadata(location,1_001_000_000L);
                require(fix.height().hasMslAltitude()&&fix.height().mslAltitudeMeters()==-678.125,"Independent MSL extracted");
                require(fix.height().mslAccuracyMeters()==42.5f&&fix.height().verticalAccuracyMeters()==31.25f,"Separate MSL and ellipsoid accuracies");
                require(!fix.toString().contains("-678.125"),"MSL value redacted");
                location.removeAltitude();location.removeVerticalAccuracy();
                fix=LocationSampling.metadata(location,1_001_000_000L);
                require(!fix.height().hasAltitude()&&fix.height().hasMslAltitude(),"MSL alone does not manufacture ellipsoid height");
                require(Float.isNaN(fix.height().verticalAccuracyMeters()),"MSL accuracy never replaces ellipsoid uncertainty");
                location.removeMslAltitude();location.removeMslAltitudeAccuracy();
                fix=LocationSampling.metadata(location,1_001_000_000L);
                require(!fix.height().hasAny()&&Float.isNaN(fix.height().mslAccuracyMeters()),"Removed platform flags clear metadata");
            }
            location.setAltitude(Double.NaN);location.setVerticalAccuracyMeters(Float.NaN);
            fix=LocationSampling.metadata(location,1_001_000_000L);
            require(!fix.height().hasAltitude()&&Float.isNaN(fix.height().verticalAccuracyMeters()),"Nonfinite values unavailable");
            location.setProvider("network");require(LocationSampling.metadata(location,1_001_000_000L)==null,"Network never inflates GPS cadence");
            for(long interval:new long[]{250,500}) {
                var request=LocationSampling.request(interval,15000);
                require(request.getIntervalMillis()==interval&&request.getDurationMillis()==15000,"Existing cadence and lease retained");
            }
            try(var in=context.getAssets().open("road-height-model.dat")) {
                var model=RoadHeightModel.read(in);
                require(model.triangleCount()>20000&&model.areaCount()>400,"Original public model loaded on device");
                require(!model.actualDatumVerified&&!model.qualityVerified&&!model.coverageComplete&&!model.publicationCoherent,"Research uncertainty gates retained");
                var position=new HeightEvidence.Position(25.0495,121.53685);
                var surfaces=model.query(position,3);
                require(surfaces.surfaces().size()>=2,"Both public road levels remain candidates");
                var h=new HeightEvidence.Observation(true,32,false,Double.NaN,.3f,Float.NaN,position);
                var snapshot=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
                var decision=new RoadHeightSession().evaluate(model,snapshot,null,1,0,1000,1000,null);
                require(decision.keepReminder()&&decision.reason()==RoadHeightAssessment.Reason.DATUM_UNVERIFIED,"Synthetic precise observation cannot certify current model");
                require(!decision.toString().contains("121.53685"),"Road decision diagnostic redacted");
            }
            result.putString("result","PASS");result.putInt("checks",checks);result.putBoolean("syntheticLocationOnly",true);
            result.putBoolean("gpsRequests",false);result.putBoolean("physicalRoadLevelTruth",false);return result;
        }catch(Throwable error){result.putString("error",error.toString());result.putInt("checks",checks);return result;}
    }
}
