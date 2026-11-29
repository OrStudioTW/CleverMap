package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class ApproachMotionTest {
    @Test public void pollingDoesNotTurnOneNativeProgressUpdateIntoManySamples() {
        var motion=new ApproachMotion();motion.update(1,true,0,1000,1000);
        for(long now=1100;now<3000;now+=100)motion.update(1,true,40,1000,now);
        assertEquals(0,motion.velocity(0),0);
        motion.update(1,true,40,3000,3000);assertEquals(20,motion.velocity(0),0);
        motion.update(1,true,40,3000,6001);assertEquals(0,motion.velocity(0),0);
    }
    @Test public void continuousProgressCorrectsLaggingNativeSpeedWithoutChangingSpokenSpeed() {
        var motion=new ApproachMotion();motion.update(1,true,0,0);motion.update(1,true,40,2000);
        assertEquals(20,motion.velocity(10),.01);assertEquals(25,motion.velocity(25),.01);
        motion.update(1,true,60,3000);assertEquals(20,motion.velocity(10),.01);
    }
    @Test public void jumpsReroutesAndStopsClearOldVelocity() {
        var motion=new ApproachMotion();motion.update(1,true,0,0);motion.update(1,true,40,2000);
        motion.update(1,true,400,2500);assertEquals(0,motion.velocity(0),0);
        motion.update(1,true,440,4500);assertEquals(20,motion.velocity(0),0);
        motion.update(2,true,50,4600);assertEquals(0,motion.velocity(0),0);
        motion.update(2,false,50,4700);assertEquals(0,motion.velocity(0),0);
    }
    @Test public void stationaryAndStaleWindowsDoNotInventMovement() {
        var motion=new ApproachMotion();motion.update(1,true,10,0);motion.update(1,true,10,2000);
        assertEquals(0,motion.velocity(0),0);motion.update(1,true,80,7000);assertEquals(0,motion.velocity(0),0);
    }
    @Test public void preparedAudioMustFitBeforeTarget() {
        assertTrue(SpeechTiming.fits(200,100,20,5));
        assertFalse(SpeechTiming.fits(1040,1000,20,7.128));
        assertFalse(SpeechTiming.fits(110,100,20,2));
        assertTrue(SpeechTiming.fits(1104,1000,16.2,7.128));
        assertTrue(SpeechTiming.fits(200,100,20,5.5));
        assertTrue(SpeechTiming.fits(200,100,0,5));
    }
    @Test public void missedStageDoesNotReplayOrStartCountdownAndOldMissDoesNotAffectNewRoute() {
        var hit=new Hit(new Camera("public",new Point(25,121),"公告","",60),2000,0);
        java.util.function.Function<Kind,int[]> stages=k->new int[]{800,400,150};
        var p=new AlertPolicy();var n=p.update(1,true,1850,List.of(hit),stages,0,10,(h,s,t)->2,true,false);
        p.miss(n);assertFalse(p.ready(n,1,1850));
        assertNull(p.update(1,true,1870,List.of(hit),stages,3000,10,(h,s,t)->2,true,false));
        var next=p.update(2,true,1850,List.of(hit),stages,4000,10,(h,s,t)->2,true,false);
        p.miss(n);assertTrue(p.ready(next,2,1850));
    }
}
