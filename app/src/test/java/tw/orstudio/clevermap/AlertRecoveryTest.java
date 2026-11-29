package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class AlertRecoveryTest {
    private final Hit hit=new Hit(new Camera("public",new Point(25,121),"","",60),2000,0);
    private AlertPolicy.Notice update(AlertPolicy p,double remaining,long now,boolean tones) {
        return p.update(1,true,2000-remaining,List.of(hit),k->new int[]{800,400,150},now,20,(h,s,t)->3,true,false,tones,.45);
    }
    @Test public void startedSpeechIsNotCompletionAndInterruptedSpeechRecovers() {
        var p=new AlertPolicy();var n=update(p,850,0,false);p.started(n,1150);
        assertTrue(p.ready(n,1,1160));assertTrue(p.retry(n,1000));
        assertNull(update(p,820,1500,false));
        var r=update(p,800,2001,false);assertEquals(AlertPolicy.Mode.RECOVERY,r.mode());
        p.started(r,1200);p.finished(r,1250,3000);
        assertNull(update(p,740,3100,false));assertFalse(p.ready(r,1,1260));
    }
    @Test public void repeatedInterruptionsStopAfterThreeFailuresButLaterStageStillRuns() {
        var p=new AlertPolicy();var n=update(p,850,0,false);
        assertTrue(p.retry(n,0));n=update(p,820,1000,false);
        assertTrue(p.retry(n,1000));n=update(p,790,2000,false);
        assertFalse(p.retry(n,2000));assertNull(update(p,760,3000,false));
        assertEquals(1,update(p,420,4000,false).stage());
    }
    @Test public void newestCrossedStageSupersedesOldInterruptedText() {
        var p=new AlertPolicy();var n=update(p,850,0,false);p.started(n,1150);p.retry(n,0);
        var next=update(p,360,1000,false);assertEquals(1,next.stage());assertEquals(AlertPolicy.Mode.RECOVERY,next.mode());
    }
    @Test public void startingInsideThirdWindowStillHasAnAlarm() {
        var p=new AlertPolicy();assertEquals(AlertPolicy.Mode.RECOVERY,update(p,120,0,false).mode());
        assertEquals(AlertPolicy.Mode.CHIME,update(new AlertPolicy(),80,0,true).mode());
    }
    @Test public void zeroStagesOrDisabledCategoryNeverProduceFallbackTones() {
        var p=new AlertPolicy();assertNull(p.update(1,true,1920,List.of(hit),k->new int[0],0,20,(h,s,t)->3,true,false,true,.45));
    }
    @Test public void customThirdInsideHundredDoesNotLeaveAnUnprotectedGap() {
        var p=new AlertPolicy();
        assertEquals(AlertPolicy.Mode.CHIME,p.update(1,true,1920,List.of(hit),k->new int[]{800,400,50},0,20,(h,s,t)->3,true,false,true,.45).mode());
    }
    @Test public void shortTimeBudgetUsesCompactMessageWithoutConsumingOrInventingSpeed() {
        assertTrue(SpeechTiming.compact(100,20));assertFalse(SpeechTiming.compact(100,10));
        for(double speed:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})assertFalse(SpeechTiming.compact(100,speed));
        var p=new AlertPolicy();var original=update(p,180,0,false);var compact=p.compact(original);
        assertEquals(AlertPolicy.Mode.RECOVERY,compact.mode());assertEquals(0,compact.target(),0);
        assertTrue(p.valid(compact,1,1820,100));assertEquals(AlertPolicy.Mode.RECOVERY,update(p,170,200,false).mode());
        p.started(compact,1820);assertTrue(p.ready(compact,1,1820));p.finished(compact,1850,1000);assertFalse(p.ready(compact,1,1860));
    }
    @Test public void thirdCancelledAndRetryBudgetExhaustedStillAllowsTones() {
        var p=new AlertPolicy();var n=update(p,180,0,true);p.started(n,1820);
        p.retry(n,100);p.retry(n,1100);p.retry(n,2100);
        assertEquals(AlertPolicy.Mode.CHIME,update(p,90,3100,true).mode());
    }
    @Test public void noVoiceInsertedIntoChimeGaps() {
        var p=new AlertPolicy();var n=update(p,90,0,true);p.started(n,1910);p.finished(n,1920,500);
        assertNull(update(p,79,600,true));
    }
    @Test public void noCompletionOrRecoveryFromOldRouteAndNoReplayAfterPassing() {
        var p=new AlertPolicy();var n=update(p,180,0,true);p.reset(2);
        p.started(n,1820);p.finished(n,1830,1000);assertFalse(p.retry(n,1000));
        p=new AlertPolicy();update(p,80,0,true);assertNull(update(p,-1,1000,true));assertNull(update(p,20,2000,true));
    }
    @Test public void recoveryRefreshesStateAndNeverSpeaksOutdatedDistance() {
        var c=hit.camera();String over=AlertMessage.recovery(c,20,0,0,Locale.TAIWAN,false);
        assertEquals("前方測速照相，速限60，超速",over);
        assertEquals("前方測速照相，速限60",AlertMessage.recovery(c,10,1000,1000,Locale.TAIWAN,false));
        assertEquals("前方測速照相",AlertMessage.recovery(c,20,0,3001,Locale.TAIWAN,true));
        assertNull(AlertMessage.recovery(c,20,0,0,Locale.JAPAN,false));
    }
    @Test public void recoveryDoesNotInventTechnologySpeedLimitOrZoneExit() {
        var c=new Camera("t",new Point(25,121),"","",60,Kind.TECHNOLOGY,Position.POINT,"闖紅燈","public");
        assertEquals("前方科技執法",AlertMessage.recovery(c,30,0,0,Locale.TAIWAN,false));
        c=new Camera("s",new Point(25,121),"","",0,Kind.SECTION,Position.REFERENCE,"","public");
        assertEquals("Average speed enforcement reference",AlertMessage.recovery(c,30,0,0,Locale.US,false));
    }
}
