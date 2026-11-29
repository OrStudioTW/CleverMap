package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class StagedPolicyTest {
    private final Hit hit=new Hit(new Camera("public",new Point(25,121),"公告","",60),2000,0);
    private final java.util.function.Function<Kind,int[]> stages=k->new int[]{800,400,150};
    private AlertPolicy.Notice update(AlertPolicy p,double remaining,long now,boolean passed) {
        return p.update(1,true,2000-remaining,List.of(hit),stages,now,10,(h,s,t)->2,true,passed);
    }
    @Test public void contentAndSpeedStartBeforeTargetRatherThanAtThreshold() {
        var p=new AlertPolicy();var n=p.update(1,true,1040,List.of(hit),stages,0,20,(h,s,t)->s==0?8:2,true,false);
        assertEquals(0,n.stage());assertEquals(800,n.target(),0);p.consume(n);
        n=p.update(1,true,1560,List.of(hit),stages,1000,20,(h,s,t)->2,true,false);
        assertEquals(1,n.stage());assertEquals(400,n.target(),0);
    }
    @Test public void missedEndTargetBecomesCompactRecoveryInsteadOfDisappearing() {
        var p=new AlertPolicy();assertNotNull(update(p,420,0,false));
        assertEquals(AlertPolicy.Mode.RECOVERY,update(p,350,1000,false).mode());
    }
    @Test public void thirdUserDistanceRemainsThenFixedHundredAndFiftyOnly() {
        var p=new AlertPolicy();var third=update(p,170,0,false);assertEquals(2,third.stage());assertEquals(150,third.target(),0);p.consume(third);
        assertNull(update(p,160,1000,false));p.finished(third,1850,1000);
        assertNull(update(p,140,1100,false));
        var hundred=update(p,120,1200,false);assertEquals(AlertPolicy.Mode.COUNTDOWN,hundred.mode());assertEquals(100,hundred.target(),0);
        p.consume(hundred);assertFalse(p.ready(hundred,1,1880));p.finished(hundred,1900,3000);
        assertNull(update(p,90,3100,false));
        var fifty=update(p,70,3200,false);assertEquals(2,fifty.cycle());assertEquals(50,fifty.target(),0);
        p.consume(fifty);p.finished(fifty,1950,5000);assertNull(update(p,30,5200,false));
    }
    @Test public void customThirdDistanceAndDuplicateHundredArePreserved() {
        var p=new AlertPolicy();java.util.function.Function<Kind,int[]> custom=k->new int[]{1000,500,300};
        var third=p.update(1,true,1700,List.of(hit),custom,0,10,(h,s,t)->2,true,false);
        assertEquals(300,third.target(),0);p.consume(third);p.finished(third,1700,1000);
        var hundred=p.update(1,true,1880,List.of(hit),custom,2000,10,(h,s,t)->2,true,false);assertEquals(100,hundred.target(),0);
        p=new AlertPolicy();custom=k->new int[]{800,400,100};
        third=p.update(1,true,1900,List.of(hit),custom,0,10,(h,s,t)->2,true,false);p.consume(third);p.finished(third,1900,1000);
        var fifty=p.update(1,true,1930,List.of(hit),custom,2000,10,(h,s,t)->2,true,false);assertEquals(50,fifty.target(),0);
    }
    @Test public void missedHundredDoesNotReplayAndFiftyCanStillRun() {
        var p=new AlertPolicy();var third=update(p,150,0,false);p.consume(third);p.finished(third,1850,1000);
        var hundred=update(p,120,1200,false);p.miss(hundred);
        var fifty=update(p,70,1400,false);assertEquals(50,fifty.target(),0);assertFalse(p.ready(hundred,1,1930));
    }
    @Test public void noCountdownWithoutRoomToFinishBeforePoint() {
        var p=new AlertPolicy();var n=update(p,150,0,false);p.consume(n);p.finished(n,1990,1000);
        assertNull(update(p,5,5000,false));
    }
    @Test public void passedRequiresObservedCrossingAndOnlyOnce() {
        var p=new AlertPolicy();update(p,20,0,true);var n=update(p,-20,1000,true);
        assertEquals(AlertPolicy.Mode.PASSED,n.mode());p.consume(n);
        assertNull(update(p,-30,2000,true));assertFalse(p.ready(n,1,2030));
    }
    @Test public void disabledPassedNeverReplaysCrossingAfterEnabling() {
        var p=new AlertPolicy();update(p,20,0,false);assertNull(update(p,-20,1000,false));assertNull(update(p,-30,2000,true));
    }
    @Test public void startingAfterPointJumpAndOldRouteDoNotAnnouncePassed() {
        var p=new AlertPolicy();assertNull(update(p,-20,0,true));
        p=new AlertPolicy();update(p,200,0,true);assertNull(update(p,-20,1000,true));
        p=new AlertPolicy();update(p,20,0,true);var n=update(p,-20,1000,true);
        p.reset(2);assertFalse(p.ready(n,2,2020));p.consume(n);
    }
    @Test public void oldPassedExpiresAndUnknownSpeedDoesNotInventAdvance() {
        var p=new AlertPolicy();update(p,20,0,true);var n=update(p,-20,1000,true);assertNotNull(n);
        assertNull(update(p,-30,9001,true));
        p=new AlertPolicy();assertNull(p.update(1,true,1190,List.of(hit),stages,0,0,(h,s,t)->20,true,false));
    }
}
