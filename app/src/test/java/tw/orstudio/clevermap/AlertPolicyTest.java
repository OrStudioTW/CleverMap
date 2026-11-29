package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class AlertPolicyTest {
    private Hit hit(String id,double distance){return new Hit(new Camera(id,new Point(25,121),"公開公告","北向",60),distance,0);}
    private final java.util.function.Function<Kind,int[]> stages=k->new int[]{800,400,150};
    @Test public void crossedStagesCollapseAndDoNotReplay() {
        var p=new AlertPolicy();var hits=List.of(hit("a",1000));
        assertNull(p.update(1,true,0,hits,stages,0));
        var first=p.update(1,true,250,hits,stages,1000);assertEquals(0,first.stage());p.consume(first);
        assertNull(p.update(1,true,300,hits,stages,1100));
        var jumped=p.update(1,true,900,hits,stages,2000);assertEquals(2,jumped.stage());p.consume(jumped);
        assertNull(p.update(1,true,1001,hits,stages,2100));
    }
    @Test public void disabledAndDuplicateStagesNeverAddExtraReminders() {
        assertArrayEquals(new int[]{800,150},AlertPolicy.thresholds(150,800,800,0,-10));
        assertArrayEquals(new int[]{2000,500,100},AlertPolicy.thresholds(2001,2000,500,100,50));
        var p=new AlertPolicy();assertNull(p.update(1,true,400,List.of(hit("a",500)),k->new int[0],0));
    }
    @Test public void pendingNoticeExpiresOrStopsAtPoint() {
        var p=new AlertPolicy();var hits=List.of(hit("a",500));var notice=p.update(1,true,0,hits,stages,0);
        assertTrue(p.valid(notice,1,100,100));assertFalse(p.valid(notice,1,100,8001));
        assertFalse(p.valid(notice,1,500,500));assertNull(p.update(1,false,100,hits,stages,1000));
        assertFalse(p.valid(notice,1,100,1000));
    }
    @Test public void rerouteInvalidatesOldNotice() {
        var p=new AlertPolicy();var h=List.of(hit("a",600));var old=p.update(1,true,0,h,stages,0);
        p.update(2,true,0,h,stages,10);assertFalse(p.valid(old,2,0,20));
    }
    @Test public void repeatedPassesAreDistinctButGpsBacktrackingDoesNotReplay() {
        var p=new AlertPolicy();var hits=List.of(hit("a",500),hit("a",2500));
        var first=p.update(1,true,450,hits,stages,0);p.consume(first);
        assertNull(p.update(1,true,400,hits,stages,100));
        var second=p.update(1,true,2400,hits,stages,200);assertEquals(2500,second.hit().fromStartMeters(),0);
    }
    @Test public void nearestAnnouncementOwnsSinglePendingSlot() {
        var p=new AlertPolicy();var n=p.update(1,true,0,List.of(hit("far",700),hit("near",600)),stages,0);
        assertEquals("near",n.hit().camera().id());
    }
    @Test public void speedUnitsAndBoundaryUseRawMetersPerSecond() {
        assertEquals(AlertPolicy.SpeedState.WITHIN,AlertPolicy.speed(60/3.6f,0,0,60));
        assertEquals(AlertPolicy.SpeedState.OVER,AlertPolicy.speed(60.2f/3.6f,0,0,60));
        assertEquals(AlertPolicy.SpeedState.WITHIN,AlertPolicy.speed(0,0,0,60));
    }
    @Test public void unknownLimitInvalidNegativeAndStaleSpeedStayUnknown() {
        for(float speed:new float[]{-1,Float.NaN,Float.POSITIVE_INFINITY})assertEquals(AlertPolicy.SpeedState.UNKNOWN,AlertPolicy.speed(speed,0,0,60));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,AlertPolicy.speed(10,0,3001,60));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,AlertPolicy.speed(10,0,0,0));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,AlertPolicy.speed(10,-1,0,60));
        assertEquals(AlertPolicy.SpeedState.UNKNOWN,AlertPolicy.speed(10,1,0,60));
    }
    @Test public void normalMovementDoesNotRequireIdenticalRoundedSpeechText() {
        assertTrue(AlertPolicy.freshPlayback(1500,780,758,AlertPolicy.SpeedState.WITHIN,AlertPolicy.SpeedState.WITHIN));
        assertFalse(AlertPolicy.freshPlayback(1500,780,758,AlertPolicy.SpeedState.WITHIN,AlertPolicy.SpeedState.OVER));
        assertFalse(AlertPolicy.freshPlayback(13000,780,758,AlertPolicy.SpeedState.WITHIN,AlertPolicy.SpeedState.WITHIN));
        assertFalse(AlertPolicy.freshPlayback(5000,150,40,AlertPolicy.SpeedState.WITHIN,AlertPolicy.SpeedState.WITHIN));
        assertFalse(AlertPolicy.freshPlayback(1000,150,-1,AlertPolicy.SpeedState.WITHIN,AlertPolicy.SpeedState.WITHIN));
    }
    @Test public void latePlaybackFromOldRouteDoesNotConsumeNewRouteNotice() {
        var p=new AlertPolicy();var h=List.of(hit("a",600));
        var old=p.update(1,true,0,h,stages,0);
        var current=p.update(2,true,0,h,stages,100);
        p.consume(old);
        assertTrue(p.ready(current,2,0));assertFalse(p.ready(old,2,0));
        p.consume(current);assertFalse(p.ready(current,2,0));
    }
    @Test public void queuedNoticeMayRemainPlayableAfterPendingSelectionExpires() {
        var p=new AlertPolicy();var h=List.of(hit("a",600));
        var queued=p.update(1,true,0,h,stages,0);
        p.update(1,true,100,h,stages,8001);
        assertFalse(p.valid(queued,1,100,8001));
        assertTrue(p.ready(queued,1,100));
        assertFalse(p.ready(queued,1,600));
    }
}
