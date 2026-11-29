package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class SerialAlertTest {
    private Hit hit(String id,Kind kind,double position){return new Hit(new Camera(id,new Point(25,121),"公告","北向",60,kind,Position.POINT,"","test"),position,0);}
    private final Hit tech=hit("tech",Kind.TECHNOLOGY,1000),speed=hit("speed",Kind.SPEED,1400);
    private final List<Hit> hits=List.of(tech,speed);
    private final java.util.function.Function<Kind,int[]> stages=k->new int[]{800,400,150};
    private AlertPolicy.Notice at(AlertPolicy p,double progress,long now,boolean passed){return p.update(1,true,progress,hits,stages,now,10,(h,s,t)->2,true,passed);}
    @Test public void followingCameraCannotAnnounceOrPrefetchWhileTechnologyIsAhead() {
        var p=new AlertPolicy();assertNull(at(p,100,0,false));var first=at(p,250,1000,false);assertEquals(tech,first.hit());p.consume(first);
        var near=at(p,650,2000,false);assertEquals(tech,near.hit());p.consume(near);
        assertNull(p.anticipate(1,650,hits,stages,2001,10,(h,s,t)->2));
        var third=at(p,850,3000,false);assertEquals(tech,third.hit());p.consume(third);
        assertNull(at(p,950,4000,false));
    }
    @Test public void fullPassMarginReleasesFreshFullFirstInsteadOfSecondStage() {
        var p=new AlertPolicy();at(p,250,0,false);at(p,650,1000,false);at(p,950,2000,false);
        assertNull(at(p,1001,3000,false));assertNull(at(p,1014,4000,false));
        var next=at(p,1015,5000,false);assertEquals(speed,next.hit());assertEquals(0,next.stage());assertEquals(AlertPolicy.Mode.FIRST,next.mode());assertEquals(0,next.target(),0);
        String full=AlertMessage.staged(speed.camera(),380,10,5000,5000,Locale.TAIWAN,true,true,next.stage(),next.mode());
        assertEquals("前方380公尺測速照相，速限60公里",full);
    }
    @Test public void optionalPassedSpeechCompletesBeforeTheFollowingFullFirst() {
        var p=new AlertPolicy();at(p,950,0,true);at(p,995,1000,true);
        var passed=at(p,1015,2000,true);assertEquals(AlertPolicy.Mode.PASSED,passed.mode());assertEquals(tech,passed.hit());
        assertEquals(passed,at(p,1020,2200,true));p.finished(passed,1020,2500);
        assertEquals(AlertPolicy.Mode.FIRST,at(p,1025,2600,true).mode());
    }
    @Test public void passedSpeechStartsOnObservedCrossingAndDoesNotReplayAfterBacktrack() {
        var p=new AlertPolicy();at(p,950,0,true);
        var atPoint=at(p,1000,1000,true);
        assertTrue(atPoint==null || atPoint.mode()!=AlertPolicy.Mode.PASSED);
        var passed=at(p,1001,2000,true);assertEquals(AlertPolicy.Mode.PASSED,passed.mode());
        assertTrue(p.passedWindow(passed.hit(),1001));
        p.finished(passed,1001,2100);
        at(p,999,2200,true);
        var after=at(p,1002,2300,true);
        assertTrue(after==null || after.mode()!=AlertPolicy.Mode.PASSED);
    }
    @Test public void intervalPassedWindowUsesPassageEnd() {
        var p=new AlertPolicy();var interval=hit("interval",Kind.SECTION,1000);var intervalHits=List.of(interval);
        p.passages(Map.of(interval,1500.0));
        p.update(1,true,900,intervalHits,stages,0,10,(h,s,t)->0,false,true);
        assertFalse(p.passedWindow(interval,1500));
        for(int progress=990;progress<1499;progress+=90)
            p.update(1,true,progress,intervalHits,stages,progress*10L,10,(h,s,t)->0,false,true);
        p.update(1,true,1499,intervalHits,stages,14990,10,(h,s,t)->0,false,true);
        var passed=p.update(1,true,1501,intervalHits,stages,15010,10,(h,s,t)->0,false,true);
        assertEquals(AlertPolicy.Mode.PASSED,passed.mode());
        assertTrue(p.passedWindow(interval,1501));
        assertFalse(p.passedWindow(interval,1651));
    }
    @Test public void completedLateFirstSkipsAlreadyDueFollowupRatherThanBursting() {
        var p=new AlertPolicy();at(p,650,0,false);at(p,950,1000,false);var first=at(p,1015,2000,false);
        p.finished(first,1080,6000);assertNull(at(p,1080,6100,false));
        var third=at(p,1230,9000,false);assertEquals(2,third.stage());assertEquals(AlertPolicy.Mode.APPROACH,third.mode());
    }
    @Test public void lateFirstHasFiniteRetriesAndNeverStartsAfterPassing() {
        var p=new AlertPolicy();at(p,650,0,false);at(p,950,1000,false);var first=at(p,1015,2000,false);
        assertTrue(p.retry(first,2000));var second=at(p,1020,3000,false);assertEquals(AlertPolicy.Mode.FIRST,second.mode());assertTrue(p.retry(second,3000));
        var last=at(p,1030,4000,false);assertFalse(p.retry(last,4000));assertFalse(p.ready(first,1,1401));
    }
    @Test public void mutingDoesNotOpenTheFollowingPointPrematurelyAndRerouteResetsIt() {
        var p=new AlertPolicy();at(p,650,0,false);p.update(1,false,700,hits,stages,1000);
        assertEquals(tech,at(p,750,2000,false).hit());
        var replacement=p.update(2,true,650,List.of(speed),stages,3000);assertEquals(speed,replacement.hit());assertNotEquals(AlertPolicy.Mode.FIRST,replacement.mode());
    }
    @Test public void disabledCloserTypeAndUnsortedInputDoNotBlockEligiblePoints() {
        var p=new AlertPolicy();var n=p.update(1,true,650,List.of(speed,tech),k->k==Kind.TECHNOLOGY?new int[0]:stages.apply(k),0);assertEquals(speed,n.hit());
        p=new AlertPolicy();n=p.update(1,true,650,List.of(speed,tech),stages,0);assertEquals(tech,n.hit());
    }
    @Test public void completelySkippedPointsAreNeverCaughtUpBehindTheCar() {
        var p=new AlertPolicy();at(p,650,0,false);assertNull(at(p,1500,1000,false));
        assertFalse(p.ready(new AlertPolicy.Notice(speed,0,1,0,AlertPolicy.Mode.FIRST,0,0),1,1500));
    }
    @Test public void groupedIntersectionMustPassItsLastSourceMemberNotJustTheRepresentative() {
        var p=new AlertPolicy();p.passages(Map.of(tech,1035d,speed,1400d));at(p,650,0,false);at(p,990,1000,false);
        assertNull(at(p,1015,2000,false));assertNull(at(p,1049,3000,false));
        var next=at(p,1050,4000,false);assertEquals(speed,next.hit());assertEquals(AlertPolicy.Mode.FIRST,next.mode());
        assertTrue(p.releaseTag().contains("kind=TECHNOLOGY"));assertTrue(p.releaseTag().contains("endRemaining=-15"));
    }
}
