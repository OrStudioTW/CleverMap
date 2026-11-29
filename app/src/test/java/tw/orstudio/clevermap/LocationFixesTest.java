package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
public class LocationFixesTest {
    @Test public void onlyNewAcceptedFixCanReplaceHeightAndMissingDoesNotReuseIt(){
        var f=new LocationFixes();var h=new HeightEvidence.Observation(true,12345.625,true,10000.125,31,32);
        f.accept(new LocationFixes.Fix(1000_000000L,1001_000000L,3,false,h));
        assertFalse(f.accept(new LocationFixes.Fix(1000_000000L,2000_000000L,3,false)));
        assertFalse(f.accept(new LocationFixes.Fix(900_000000L,2000_000000L,3,false)));
        assertFalse(f.accept(new LocationFixes.Fix(3000_000000L,2000_000000L,3,false)));
        assertEquals(h,f.snapshot(2000_000000L).height());
        assertEquals(HeightEvidence.Status.BOTH,HeightEvidence.status(f.snapshot(2000_000000L)));
        assertFalse(f.snapshot(2000_000000L).toString().contains("12345.625"));
        f.accept(new LocationFixes.Fix(2000_000000L,2001_000000L,3,false));
        assertFalse(f.snapshot(2001_000000L).height().hasAny());
        assertEquals(HeightEvidence.Status.MISSING_HEIGHT,HeightEvidence.status(f.snapshot(2001_000000L)));
        assertEquals(1000,f.snapshot(2001_000000L).meanFixMillis(),0);
        assertEquals(LocationFixes.Quality.GOOD,f.snapshot(2001_000000L).quality());
    }
    private LocationFixes.Fix fix(long stamp,long received,float accuracy){return new LocationFixes.Fix(stamp*1000000,received*1000000,accuracy,true);}
    @Test public void duplicatePassiveAndOwnedCallbackIsOneFixAndDoesNotRefreshAge(){
        var fixes=new LocationFixes();assertTrue(fixes.accept(fix(1000,1010,3)));assertFalse(fixes.accept(fix(1000,2000,3)));
        var s=fixes.snapshot(4010_000000L);assertEquals(1,s.unique());assertEquals(1,s.duplicates());assertEquals(3010,s.ageMillis());assertEquals(LocationFixes.Quality.STALE,s.quality());
    }
    @Test public void oldFutureAndMissingTimestampsNeverReplaceLatest(){
        var f=new LocationFixes();f.accept(fix(1000,1010,3));assertFalse(f.accept(fix(900,1100,3)));assertFalse(f.accept(fix(2000,1100,3)));assertFalse(f.accept(fix(0,1200,3)));
        var s=f.snapshot(1200_000000L);assertEquals(1,s.unique());assertEquals(1,s.outOfOrder());assertEquals(2,s.invalid());assertEquals(200,s.ageMillis());
    }
    @Test public void actualFixTimeAndDeliveryDelayAreSeparate(){
        var f=new LocationFixes();f.accept(fix(1000,2000,3));f.accept(fix(1250,2001,3));f.accept(fix(1500,2002,3));
        var s=f.snapshot(2002_000000L);assertEquals(250,s.meanFixMillis(),0);assertEquals(1,s.meanDeliveryMillis(),0);assertEquals(502,s.ageMillis());assertEquals(2,s.intervals());
    }
    @Test public void accuracyIsAQualityEstimateNotARequiredCoordinate(){
        var f=new LocationFixes();f.accept(fix(1000,1001,Float.NaN));assertEquals(LocationFixes.Quality.UNKNOWN,f.snapshot(1001_000000L).quality());
        f.accept(fix(2000,2001,80));assertEquals(LocationFixes.Quality.LOW,f.snapshot(2001_000000L).quality());
        f.accept(fix(3000,3001,3));assertEquals(LocationFixes.Quality.GOOD,f.snapshot(6000_000000L).quality());assertTrue(f.snapshot(6000_000000L).mocked());
        assertEquals(LocationFixes.Quality.STALE,f.snapshot(6001_000000L).quality());
    }
    @Test public void longOutageDropsOldRateAndWindowIsBounded(){
        var f=new LocationFixes();for(int i=1;i<=50;i++)f.accept(fix(i*250,i*250,3));assertEquals(8,f.snapshot(12500_000000L).intervals());
        f.accept(fix(30000,30000,3));assertEquals(0,f.snapshot(30000_000000L).intervals());assertEquals(-1,f.snapshot(30000_000000L).meanFixMillis(),0);
    }
}
