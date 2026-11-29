package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.util.function.Consumer;
public class AdaptiveLocationSessionTest {
    @Test public void rerouteAndOffCannotReuseHeightFromAnOldListener(){
        var b=new Backend();var s=new AdaptiveLocationSession(b,()->{});warm(s,b);var old=b.passive;
        var h=new HeightEvidence.Observation(true,100,true,80,31,32);
        old.accept(new LocationFixes.Fix(4000_000000L,4000_000000L,3,false,h));
        assertEquals(h,s.refresh(in(1,true,"a",30,4000),4000_000000L).fixes().height());
        var rerouted=s.refresh(in(2,true,"b",0,5000),5000_000000L);assertFalse(rerouted.fixes().height().hasAny());
        old.accept(new LocationFixes.Fix(6000_000000L,6000_000000L,3,false,h));
        assertEquals(0,s.refresh(in(2,true,"b",0,6000),6000_000000L).fixes().unique());
        var current=b.passive;s.refresh(in(2,false,"b",0,7000),7000_000000L);
        current.accept(new LocationFixes.Fix(8000_000000L,8000_000000L,3,false,h));
        assertEquals(0,s.refresh(in(2,false,"b",0,8000),8000_000000L).fixes().unique());
        assertTrue(b.durations.stream().allMatch(d->d==15000));
    }
    static class Backend implements AdaptiveLocationSession.Backend {
        boolean permission=true,enabled=true,throwRequest,throwRemoveOnce,throwPassive,throwPassiveRemoveOnce;
        Consumer<LocationFixes.Fix> passive,gps;
        List<String> events=new ArrayList<>();List<Long> requests=new ArrayList<>(),durations=new ArrayList<>();
        public boolean permitted(){return permission;}public boolean gpsEnabled(){return enabled;}
        public void passive(Consumer<LocationFixes.Fix> c){passive=c;events.add("passive+");if(throwPassive)throw new SecurityException();}
        public void gps(long interval,long duration,Consumer<LocationFixes.Fix> c){gps=c;requests.add(interval);durations.add(duration);events.add("gps+"+interval);if(throwRequest)throw new SecurityException();}
        public void removePassive(){if(throwPassiveRemoveOnce){throwPassiveRemoveOnce=false;throw new IllegalStateException();}passive=null;events.add("passive-");}
        public void removeGps(){if(throwRemoveOnce){throwRemoveOnce=false;throw new IllegalStateException();}gps=null;events.add("gps-");}
        void fix(long at){passive.accept(new LocationFixes.Fix(at*1000000,at*1000000,3,true));}
    }
    static AdaptiveLocationPolicy.Input in(long gen,boolean active,String target,double progress,long at){return new AdaptiveLocationPolicy.Input(gen,active,target,500-progress,progress,at,10,at);}
    static AdaptiveLocationSession.Status warm(AdaptiveLocationSession s,Backend b) {
        for(long at=1000;at<=3000;at+=1000){s.refresh(in(1,true,"a",(at-1000)/100,at),at*1000000);b.fix(at);}
        return s.refresh(in(1,true,"a",20,3000),3000_000000L);
    }
    @Test public void observeBeforeDemandThenChangeOnlyOwnedRequestNearTarget(){
        var b=new Backend();var s=new AdaptiveLocationSession(b,()->{});
        assertEquals(500,warm(s,b).requestedMillis());assertEquals(List.of(500L),b.requests);
        b.fix(4000);var status=s.refresh(in(1,true,"a",360,4000),4000_000000L);assertEquals(0,status.requestedMillis()); // jump resets closing
        b.fix(5000);status=s.refresh(in(1,true,"a",370,5000),5000_000000L);assertEquals(250,status.requestedMillis());
        assertEquals(List.of(500L,250L),b.requests);assertTrue(b.events.indexOf("gps-")<b.events.indexOf("gps+250"));
    }
    @Test public void duplicateOwnedAndPassiveCallbacksDoNotCountTwice(){
        var b=new Backend();int[] wakes={0};var s=new AdaptiveLocationSession(b,()->wakes[0]++);warm(s,b);
        var fix=new LocationFixes.Fix(4000_000000L,4000_000000L,3,true);b.passive.accept(fix);b.gps.accept(fix);
        var status=s.refresh(in(1,true,"a",30,4000),4000_000000L);assertEquals(4,status.fixes().unique());assertEquals(1,status.fixes().duplicates());assertEquals(4,wakes[0]);
    }
    @Test public void offRemovesBothAndIgnoresLateCallbacks(){
        var b=new Backend();int[] wakes={0};var s=new AdaptiveLocationSession(b,()->wakes[0]++);warm(s,b);var passive=b.passive;var gps=b.gps;
        var off=s.refresh(in(1,false,"a",30,4000),4000_000000L);assertEquals(0,off.requestedMillis());assertFalse(off.observing());assertNull(b.gps);assertNull(b.passive);
        passive.accept(new LocationFixes.Fix(5000_000000L,5000_000000L,3,true));gps.accept(new LocationFixes.Fix(5000_000000L,5000_000000L,3,true));assertEquals(3,wakes[0]);
    }
    @Test public void rerouteResetsRateAndOldListenerEpoch(){
        var b=new Backend();var s=new AdaptiveLocationSession(b,()->{});warm(s,b);var old=b.passive;
        var state=s.refresh(in(2,true,"b",0,4000),4000_000000L);assertEquals(0,state.fixes().unique());assertEquals(0,state.requestedMillis());
        old.accept(new LocationFixes.Fix(5000_000000L,5000_000000L,3,true));b.fix(5000);state=s.refresh(in(2,true,"b",10,5000),5000_000000L);assertEquals(1,state.fixes().unique());
    }
    @Test public void permissionAndDisabledProviderDoNotChangeOriginalLocationRequests(){
        var b=new Backend();b.permission=false;var s=new AdaptiveLocationSession(b,()->{});var status=s.refresh(in(1,true,"a",0,1000),1000_000000L);
        assertFalse(status.observing());assertEquals("PERMISSION",status.reason());assertTrue(b.events.isEmpty());
        b.permission=true;b.enabled=false;warm(s,b);assertTrue(b.requests.isEmpty());assertNotNull(b.passive);
    }
    @Test public void leaseRenewalIsBoundedAndDoesNotReregisterEveryPoll(){
        var b=new Backend();var s=new AdaptiveLocationSession(b,()->{});warm(s,b);
        for(long at=4000;at<=16000;at+=1000){b.fix(at);s.refresh(in(1,true,"a",(at-1000)/100,at),at*1000000);}
        assertEquals(List.of(500L,500L),b.requests);assertEquals(List.of(15000L,15000L),b.durations);
    }
    @Test public void registrationFailureCleansPotentialListenerAndReportsFallback(){
        var b=new Backend();b.throwRequest=true;var s=new AdaptiveLocationSession(b,()->{});var state=warm(s,b);
        assertEquals(0,state.requestedMillis());assertNull(b.gps);assertEquals("REQUEST_UNAVAILABLE",state.reason());assertEquals(1,b.requests.size());
    }
    @Test public void failedRemovalIsRetriedWithoutClaimingCleanupSucceeded(){
        var b=new Backend();var s=new AdaptiveLocationSession(b,()->{});warm(s,b);b.throwRemoveOnce=true;
        var state=s.refresh(in(1,false,"a",20,4000),4000_000000L);assertEquals(500,state.requestedMillis());
        state=s.refresh(in(1,false,"a",20,5000),5000_000000L);assertEquals(0,state.requestedMillis());assertFalse(state.observing());
    }
    @Test public void uncertainPassiveRegistrationNeverBoostsAndRetriedListenerHasANewIdentity(){
        var b=new Backend();b.throwPassive=true;b.throwPassiveRemoveOnce=true;int[] wakes={0};var s=new AdaptiveLocationSession(b,()->wakes[0]++);
        var state=s.refresh(in(1,true,"a",0,1000),1000_000000L);assertTrue(state.observing());assertEquals(0,state.requestedMillis());var old=b.passive;
        old.accept(new LocationFixes.Fix(2000_000000L,2000_000000L,3,true));assertEquals(0,wakes[0]);
        state=s.refresh(in(1,true,"a",10,2000),2000_000000L);assertFalse(state.observing());assertTrue(b.requests.isEmpty());
        b.throwPassive=false;s.refresh(in(1,true,"a",20,6000),6000_000000L);old.accept(new LocationFixes.Fix(6000_000000L,6000_000000L,3,true));assertEquals(0,wakes[0]);
        b.fix(6000);assertEquals(1,wakes[0]);
    }
}
