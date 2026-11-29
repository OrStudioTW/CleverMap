package tw.orstudio.clevermap;

/** Pure, conservative height evidence. Unknown is never converted or treated as reliable. */
final class HeightEvidence {
    /** Coordinates stay in memory, attached to the same GPS observation as the height. */
    record Position(double latitude,double longitude) {
        static final Position UNKNOWN=new Position(Double.NaN,Double.NaN);
        boolean valid(){return Double.isFinite(latitude)&&Double.isFinite(longitude)&&Math.abs(latitude)<=90&&Math.abs(longitude)<=180;}
        @Override public String toString(){return "Position[available="+valid()+"]";}
    }
    record Observation(boolean hasAltitude,double altitudeMeters,
                       boolean hasMslAltitude,double mslAltitudeMeters,
                       float verticalAccuracyMeters,float mslAccuracyMeters,Position position) {
        Observation(boolean hasAltitude,double altitudeMeters,boolean hasMslAltitude,double mslAltitudeMeters,float verticalAccuracyMeters,float mslAccuracyMeters) {
            this(hasAltitude,altitudeMeters,hasMslAltitude,mslAltitudeMeters,verticalAccuracyMeters,mslAccuracyMeters,Position.UNKNOWN);
        }
        Observation {
            if(position==null||!position.valid())position=Position.UNKNOWN;
            hasAltitude=hasAltitude&&Double.isFinite(altitudeMeters);
            hasMslAltitude=hasMslAltitude&&Double.isFinite(mslAltitudeMeters);
            if(!hasAltitude)altitudeMeters=Double.NaN;
            if(!hasMslAltitude)mslAltitudeMeters=Double.NaN;
            if(!hasAltitude||!Float.isFinite(verticalAccuracyMeters)||verticalAccuracyMeters<0)verticalAccuracyMeters=Float.NaN;
            if(!hasMslAltitude||!Float.isFinite(mslAccuracyMeters)||mslAccuracyMeters<0)mslAccuracyMeters=Float.NaN;
        }
        static final Observation UNKNOWN=new Observation(false,Double.NaN,false,Double.NaN,Float.NaN,Float.NaN);
        boolean hasAny(){return hasAltitude||hasMslAltitude;}
        @Override public String toString() {
            return "Observation[hasAltitude="+hasAltitude+", hasMslAltitude="+hasMslAltitude
                    +", verticalAccuracyMeters="+verticalAccuracyMeters+", mslAccuracyMeters="+mslAccuracyMeters+"]";
        }
    }
    enum Status { NO_FIX, MISSING_HEIGHT, STALE, MOCK, ELLIPSOID_ONLY, MSL_ONLY, BOTH }
    static Status status(LocationFixes.Snapshot snapshot) {
        if(snapshot==null || snapshot.unique()<=0 || snapshot.ageMillis()<0) return Status.NO_FIX;
        Observation h=snapshot.height();
        if(snapshot.ageMillis()>3000) return Status.STALE;
        if(snapshot.mocked()) return Status.MOCK;
        if(h==null || !h.hasAny()) return Status.MISSING_HEIGHT;
        if(h.hasAltitude() && h.hasMslAltitude()) return Status.BOTH;
        if(h.hasMslAltitude()) return Status.MSL_ONLY;
        return Status.ELLIPSOID_ONLY;
    }
}
