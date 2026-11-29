package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class ProximityPolicyTest {
    private final Hit hit=new Hit(new Camera("public",new Point(25,121),"","",60),2000,0);
    private final java.util.function.Function<Kind,int[]> stages=k->new int[]{1000,300,150};
    private AlertPolicy.Notice update(AlertPolicy p,double remaining,long now) {
        return p.update(1,true,2000-remaining,List.of(hit),stages,now,10,(h,s,t)->2,true,false,true,1.071);
    }
    private AlertPolicy preparedThird() {
        var p=new AlertPolicy();var third=update(p,170,0);assertEquals(150,third.target(),0);
        p.consume(third,1830);p.finished(third,1850,2000);return p;
    }
    @Test public void thirdDistanceRemainsButUnfinishedThirdDoesNotBlockHundredMeterTone() {
        var p=new AlertPolicy();var third=update(p,170,0);p.consume(third,1830);
        assertEquals(AlertPolicy.Mode.CHIME,update(p,100,2000).mode());
        p.finished(third,1900,2000);
        var n=update(p,98,2200);assertEquals(AlertPolicy.Mode.CHIME,n.mode());assertEquals(1,n.cycle());
        p=preparedThird();assertNull(update(p,101,3000));assertEquals(AlertPolicy.Mode.CHIME,update(p,100,3100).mode());
    }
    @Test public void noOverlapAndRepeatRequiresGapAndActualForwardMovement() {
        var p=preparedThird();var n=update(p,100,3000);p.consume(n,1900);
        assertNull(update(p,90,4000)); // first native audio is still playing
        p.finished(n,1910,4100);assertNull(update(p,80,4200));
        assertNull(update(p,90,8000)); // stationary
        var next=update(p,80,8100);assertEquals(2,next.cycle());
        p.consume(next,1920);assertFalse(p.ready(n,1,1920));
    }
    @Test public void passedBacktrackRerouteAndLateAudioCannotKeepOldChime() {
        var p=preparedThird();var n=update(p,100,3000);assertNotNull(n);
        assertNull(update(p,5,3100));assertFalse(p.valid(n,1,1995,3100));
        assertNull(update(p,-1,3200));assertFalse(p.ready(n,1,2001));
        p=preparedThird();n=update(p,100,3000);assertNull(update(p,180,3100));assertFalse(p.ready(n,1,1820));
        p=preparedThird();n=update(p,100,3000);p.reset(2);assertFalse(p.ready(n,2,1900));
    }
    @Test public void stationaryDoesNotGenerateChimesButDisabledThirdDoesNotDisableThem() {
        var p=preparedThird();assertNull(p.update(1,true,1900,List.of(hit),stages,3000,0,(h,s,t)->2,true,false,true,1.071));
        p=new AlertPolicy();java.util.function.Function<Kind,int[]> two=k->new int[]{1000,300};
        assertEquals(AlertPolicy.Mode.CHIME,p.update(1,true,1900,List.of(hit),two,3000,10,(h,s,t)->2,true,false,true,1.071).mode());
    }
    @Test public void passingClosesChimesEvenWhenGpsDriftsBackAndPassedSpeechIsDisabled() {
        var p=preparedThird();var n=update(p,100,3000);p.consume(n,1900);p.finished(n,1910,4000);
        assertNull(update(p,-1,5000));
        assertNull(update(p,20,6000));assertFalse(p.ready(n,1,1980));
    }
    @Test public void configuredThirdHundredRetainsItsTargetAndDoesNotGateTones() {
        var p=new AlertPolicy();java.util.function.Function<Kind,int[]> custom=k->new int[]{1000,300,100};
        var third=p.update(1,true,1880,List.of(hit),custom,0,10,(h,s,t)->2,true,false,true,1.071);
        assertEquals(AlertPolicy.Mode.APPROACH,third.mode());assertEquals(100,third.target(),0);p.consume(third,1880);
        assertEquals(AlertPolicy.Mode.CHIME,p.update(1,true,1900,List.of(hit),custom,1000,10,(h,s,t)->2,true,false,true,1.071).mode());
        p.finished(third,1900,1000);
        assertEquals(AlertPolicy.Mode.CHIME,p.update(1,true,1910,List.of(hit),custom,2000,10,(h,s,t)->2,true,false,true,1.071).mode());
    }
    @Test public void technologyRemainsSpokenAndDoesNotBecomeSpeedCameraChime() {
        var tech=new Hit(new Camera("tech",new Point(25,121),"","",0,Kind.TECHNOLOGY,Position.POINT,"闖紅燈","public"),2000,0);
        var p=new AlertPolicy();var third=p.update(1,true,1830,List.of(tech),stages,0,10,(h,s,t)->2,true,false,true,1.071);
        p.consume(third,1830);p.finished(third,1850,2000);
        var n=p.update(1,true,1880,List.of(tech),stages,3000,10,(h,s,t)->2,true,false,true,1.071);
        assertEquals(AlertPolicy.Mode.COUNTDOWN,n.mode());
    }
}
