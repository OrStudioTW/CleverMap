package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
public class HeightEvidenceTest {
    @Test public void endingObservationClearsEphemeralPositionAndHeight() {
        var fixes=new LocationFixes();
        fixes.accept(new LocationFixes.Fix(1000000000,1001000000,3,false,new HeightEvidence.Observation(true,32,false,Double.NaN,1,Float.NaN,new HeightEvidence.Position(25,121))));
        assertTrue(fixes.snapshot(1002000000).height().position().valid());fixes.clearHeight();
        assertFalse(fixes.snapshot(1003000000).height().position().valid());assertFalse(fixes.snapshot(1003000000).height().hasAny());
    }
    @Test public void nonfiniteAndMissingFlagsNeverManufactureHeightOrAccuracy() {
        var h=new HeightEvidence.Observation(true,Double.POSITIVE_INFINITY,true,Double.NaN,-1,Float.POSITIVE_INFINITY);
        assertFalse(h.hasAny());assertTrue(Double.isNaN(h.altitudeMeters()));assertTrue(Double.isNaN(h.mslAltitudeMeters()));
        assertTrue(Float.isNaN(h.verticalAccuracyMeters()));assertTrue(Float.isNaN(h.mslAccuracyMeters()));
        h=new HeightEvidence.Observation(false,50,false,40,2,3);
        assertFalse(h.hasAny());assertTrue(Float.isNaN(h.verticalAccuracyMeters()));assertTrue(Float.isNaN(h.mslAccuracyMeters()));
    }
    @Test public void negativeAltitudeAndZeroEstimatedAccuracyAreValidButNotRoadProof() {
        var h=new HeightEvidence.Observation(true,-12,true,-32,0,31);
        assertEquals(-12,h.altitudeMeters(),0);assertEquals(-32,h.mslAltitudeMeters(),0);
        assertEquals(0,h.verticalAccuracyMeters(),0);assertEquals(31,h.mslAccuracyMeters(),0);
    }
    @Test public void horizontalQualityDoesNotCertifyHeightAndAgeAloneExpiresIt() {
        var h=new HeightEvidence.Observation(true,100,false,Double.NaN,Float.NaN,Float.NaN);
        assertEquals(HeightEvidence.Status.ELLIPSOID_ONLY,HeightEvidence.status(new LocationFixes.Snapshot(1,0,0,0,3000,Float.NaN,-1,-1,0,false,LocationFixes.Quality.UNKNOWN,h)));
        assertEquals(HeightEvidence.Status.STALE,HeightEvidence.status(new LocationFixes.Snapshot(1,0,0,0,3001,3,-1,-1,0,false,LocationFixes.Quality.GOOD,h)));
    }
    @Test public void mockWithoutHeightRemainsExplicitlyMock() {
        assertEquals(HeightEvidence.Status.MOCK,HeightEvidence.status(new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,true,LocationFixes.Quality.GOOD)));
    }
    @Test public void noFixWhenNoAcceptedFix() {
        assertEquals(HeightEvidence.Status.NO_FIX, HeightEvidence.status(new LocationFixes.Snapshot(0,0,0,0,-1,Float.NaN,-1,-1,0,false,LocationFixes.Quality.UNKNOWN)));
    }
    @Test public void missingHeightWhenNoHeight() {
        var s=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,false,LocationFixes.Quality.GOOD);
        assertEquals(HeightEvidence.Status.MISSING_HEIGHT, HeightEvidence.status(s));
    }
    @Test public void staleBeforeMockAndBoth() {
        var h=new HeightEvidence.Observation(true,100,true,90,2,1);
        var s=new LocationFixes.Snapshot(1,0,0,0,4000,3,-1,-1,0,false,LocationFixes.Quality.STALE,h);
        assertEquals(HeightEvidence.Status.STALE, HeightEvidence.status(s));
    }
    @Test public void mockBeforeBoth() {
        var h=new HeightEvidence.Observation(true,100,true,90,2,1);
        var s=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,true,LocationFixes.Quality.GOOD,h);
        assertEquals(HeightEvidence.Status.MOCK, HeightEvidence.status(s));
    }
    @Test public void bothEllipsoidMsl() {
        var h=new HeightEvidence.Observation(true,100,true,90,2,1);
        var s=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
        assertEquals(HeightEvidence.Status.BOTH, HeightEvidence.status(s));
    }
    @Test public void mslOnly() {
        var h=new HeightEvidence.Observation(false,Double.NaN,true,90,2,1);
        var s=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
        assertEquals(HeightEvidence.Status.MSL_ONLY, HeightEvidence.status(s));
    }
    @Test public void ellipsoidOnly() {
        var h=new HeightEvidence.Observation(true,100,false,Double.NaN,Float.NaN,1);
        var s=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
        assertEquals(HeightEvidence.Status.ELLIPSOID_ONLY, HeightEvidence.status(s));
    }
    @Test public void toStringRedactsAbsoluteAltitudes() {
        var h=new HeightEvidence.Observation(true,123.456,true,987.654,2,1);
        assertFalse(h.toString().contains("123.456"));
        assertFalse(h.toString().contains("987.654"));
        var s=new LocationFixes.Snapshot(1,0,0,0,0,3,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
        assertFalse(s.toString().contains("123.456"));
        assertFalse(s.toString().contains("987.654"));
    }
}
