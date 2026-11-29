package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class JunctionMessageTest {
    private Camera camera(Kind kind,String description,String source){return new Camera("public",new Point(25,121),"中華北路與文賢路口","北向",60,kind,Position.POINT,description,source);}
    private String say(Camera c,int stage,boolean junction,float speed){return AlertMessage.staged(c,stage==0?1000:stage==1?300:150,speed,0,0,Locale.TAIWAN,true,true,stage,AlertPolicy.Mode.APPROACH,junction);}
    @Test public void onlyConfirmedIntersectionsReplaceFirstStageDistance() {
        assertEquals("前方路口有測速照相，速限60公里",say(camera(Kind.SPEED,"","test"),0,true,10));
        assertEquals("前方1公里測速照相，速限60公里",say(camera(Kind.SPEED,"","test"),0,false,10));
        assertEquals("前方路口有科技執法，取締闖紅燈",say(camera(Kind.TECHNOLOGY,"闖紅燈","aegis:3"),0,true,30));
        assertEquals("前方1公里科技執法，取締闖紅燈",say(camera(Kind.TECHNOLOGY,"闖紅燈","aegis:3"),0,false,30));
    }
    @Test public void stageTwoAndThreeKeepTheirOwnEnforcementType() {
        for(boolean junction:new boolean[]{true,false})for(int stage:new int[]{1,2})for(Kind kind:List.of(Kind.SPEED,Kind.TECHNOLOGY)) {
            var c=camera(kind,kind==Kind.TECHNOLOGY?"闖紅燈、超速":"","test");int distance=stage==1?300:150;
            String prefix=distance+"公尺"+(kind==Kind.SPEED?"固定式":"科技執法");
            assertEquals(prefix,say(c,stage,junction,10));
            assertEquals(prefix+"，超速",say(c,stage,junction,20));
        }
    }
    @Test public void nativeMixedApproachUsesExactlyTheIndependentStageWording() {
        for(Kind kind:List.of(Kind.SPEED,Kind.TECHNOLOGY))for(int stage:new int[]{0,1,2})for(boolean junction:new boolean[]{false,true}) {
            var c=camera(kind,"超速、闖紅燈","test");int distance=stage==0?1000:stage==1?300:150;
            assertEquals(say(c,stage,junction,20),AlertMessage.mixed(c,stage,AlertPolicy.Mode.APPROACH,distance,20,0,0,Locale.TAIWAN,true,true,false,junction));
        }
    }
    @Test public void nonSpeedTechnologyNeverInventsInstantaneousSpeeding() {
        var c=camera(Kind.TECHNOLOGY,"闖紅燈","aegis:3");
        for(int stage:new int[]{1,2})assertEquals((stage==1?300:150)+"公尺科技執法",say(c,stage,true,40));
    }
    @Test public void interruptedRetryRemainsCompactWithoutReusingAnOldDistance() {
        for(Kind kind:List.of(Kind.SPEED,Kind.TECHNOLOGY))for(int stage:new int[]{0,1,2}) {
            var c=camera(kind,"闖紅燈","test");String result=AlertMessage.mixed(c,stage,AlertPolicy.Mode.RECOVERY,0,10,0,0,Locale.TAIWAN,true,true,false,true);
            assertTrue(result.startsWith("前方路口有"));assertFalse(result.contains("公尺"));assertFalse(result.contains("1公里"));
            if(stage==0)assertEquals(AlertMessage.recovery(c,10,0,0,Locale.TAIWAN,false,true),result);
            if(stage>0)assertTrue(result.contains(kind==Kind.SPEED?"固定式":"科技執法"));
        }
    }
    @Test public void timingUsesTheActualJunctionPhraseAndStillReservesOverLimitWords() {
        var c=camera(Kind.SPEED,"","test");
        assertEquals("前方路口有測速照相，速限60公里，超速",AlertMessage.timingText(c,1000,10,0,0,Locale.TAIWAN,true,true,0,AlertPolicy.Mode.APPROACH,true));
        assertNull(AlertMessage.staged(c,1000,10,0,0,Locale.JAPAN,true,true,0,AlertPolicy.Mode.APPROACH,true));
    }
    @Test public void intervalAndPassedContentRemainUnchanged() {
        var c=camera(Kind.SECTION,"","test");assertEquals("前方1公里區間測速參考點",say(c,0,true,20));
        assertEquals("通過",AlertMessage.staged(c,0,20,0,0,Locale.TAIWAN,true,true,2,AlertPolicy.Mode.PASSED,true));
    }
}
