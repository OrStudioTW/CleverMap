package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class StagedSpeechTest {
    private final Camera camera=new Camera("published",new Point(25,121),"公開公告","北向",60);
    private String say(int stage,AlertPolicy.Mode mode,float speed) {
        return AlertMessage.staged(camera,400,speed,0,0,Locale.TAIWAN,false,false,stage,mode);
    }
    @Test public void firstStageUsesWholeSpeedButRawSpeedStillDecidesOverLimit() {
        String text=AlertMessage.staged(camera,800,60.2f/3.6f,0,0,Locale.TAIWAN,true,true,0,AlertPolicy.Mode.APPROACH);
        assertTrue(text.contains("測速照相"));assertTrue(text.contains("速限60公里"));assertTrue(text.contains("超速"));assertFalse(text.contains("時速"));
    }
    @Test public void exactUserChineseWording() {
        assertEquals("前方1公里測速照相，速限60公里",AlertMessage.staged(camera,1000,55/3.6f,0,0,Locale.TAIWAN,true,true,0,AlertPolicy.Mode.APPROACH));
        assertEquals("前方1公里測速照相，速限60公里，超速",AlertMessage.staged(camera,1000,65/3.6f,0,0,Locale.TAIWAN,true,true,0,AlertPolicy.Mode.APPROACH));
        for(int stage:new int[]{1,2}) {
            int meters=stage==1?300:150;
            assertEquals(meters+"公尺固定式",AlertMessage.staged(camera,meters,55/3.6f,0,0,Locale.TAIWAN,true,true,stage,AlertPolicy.Mode.APPROACH));
            assertEquals(meters+"公尺固定式，超速",AlertMessage.staged(camera,meters,65/3.6f,0,0,Locale.TAIWAN,true,true,stage,AlertPolicy.Mode.APPROACH));
        }
        var tech=new Camera("tech",new Point(25,121),"","",0,Kind.TECHNOLOGY,Position.POINT,"闖紅燈、未停讓行人","public");
        assertEquals("前方1公里科技執法，取締闖紅燈、未停讓行人",AlertMessage.text(tech,1000,20,0,0,Locale.TAIWAN,true,true));
        for(var position:List.of(Position.START,Position.END,Position.REFERENCE)) {
            var section=new Camera("section",new Point(25,121),"","",0,Kind.SECTION,position,"","public");
            String suffix=position==Position.START?"起點":position==Position.END?"終點":"參考點";
            assertEquals("前方1公里區間測速"+suffix,AlertMessage.text(section,1000,20,0,0,Locale.TAIWAN,true,true));
            for(int stage:new int[]{1,2}) {
                int meters=stage==1?300:150;String expected=meters+"公尺區間測速"+suffix;
                assertEquals(expected,AlertMessage.staged(section,meters,20,0,0,Locale.TAIWAN,true,true,stage,AlertPolicy.Mode.APPROACH));
                assertEquals(expected,AlertMessage.mixed(section,stage,AlertPolicy.Mode.APPROACH,meters,20,0,0,Locale.TAIWAN,true,true,false,false));
            }
        }
    }
    @Test public void laterStagesKeepTypeWhenWithinOrUnknown() {
        for(int stage:new int[]{1,2})for(float speed:new float[]{10,-1})assertEquals("400公尺固定式",say(stage,AlertPolicy.Mode.APPROACH,speed));
        for(String source:List.of("public","aegis:2","aegis:3"))for(int stage:new int[]{1,2}) {
            var point=new Camera("published",new Point(25,121),"","",60,Kind.SPEED,Position.POINT,"",source);
            String type=source.equals("aegis:2")?"移動式測速提醒":source.equals("aegis:3")?"經常出沒點":"固定式";
            for(boolean mixed:new boolean[]{false,true}) {
                String text=mixed?AlertMessage.mixed(point,stage,AlertPolicy.Mode.APPROACH,400,10,0,0,Locale.TAIWAN,true,true,false,false):AlertMessage.staged(point,400,10,0,0,Locale.TAIWAN,true,true,stage,AlertPolicy.Mode.APPROACH);
                assertEquals("400公尺"+type,text);
                String retry=mixed?AlertMessage.mixed(point,stage,AlertPolicy.Mode.RECOVERY,400,10,0,0,Locale.TAIWAN,true,true,false,false):AlertMessage.staged(point,400,10,0,0,Locale.TAIWAN,true,true,stage,AlertPolicy.Mode.RECOVERY);
                assertTrue(retry.contains(type));assertFalse(retry.contains("公尺"));
            }
        }
    }
    @Test public void laterOverLimitOmitsCurrentSpeedEvenWhenOptionsAreOn() {
        for(int stage:new int[]{1,2})assertEquals("400公尺固定式，超速",say(stage,AlertPolicy.Mode.APPROACH,20));
    }
    @Test public void repeatedCountdownOnlySaysDistance() {
        assertEquals("400公尺",say(2,AlertPolicy.Mode.COUNTDOWN,20));
    }
    @Test public void technologyDoesNotInventSpeedAndReferencePassedDoesNotMeanZoneExit() {
        var tech=new Camera("tech",new Point(25,121),"公告","",60,Kind.TECHNOLOGY,Position.POINT,"闖紅燈","source");
        assertEquals("400公尺科技執法",AlertMessage.staged(tech,400,30,0,0,Locale.TAIWAN,true,true,1,AlertPolicy.Mode.APPROACH));
        var ref=new Camera("ref",new Point(25,121),"公告","",0,Kind.SECTION,Position.REFERENCE,"","source");
        assertEquals("通過",AlertMessage.staged(ref,0,10,0,0,Locale.TAIWAN,true,true,2,AlertPolicy.Mode.PASSED));
    }
    @Test public void englishStagesAndUnsupportedLanguage() {
        String text=AlertMessage.staged(camera,150,20.2f,0,0,Locale.US,true,true,2,AlertPolicy.Mode.APPROACH);
        assertTrue(text.startsWith("Fixed speed camera in 150 meters"));assertFalse(text.contains("speed 73 kilometers"));assertTrue(text.endsWith("Over the limit"));assertFalse(text.contains("72.7"));
        assertNull(AlertMessage.staged(camera,150,20,0,0,Locale.JAPAN,true,true,2,AlertPolicy.Mode.PASSED));
    }
    @Test public void timingUsesContentAndPreparedDuration() {
        var timing=new SpeechTiming();String shortText="剩餘約150公尺",longText="前方800公尺測速照相，時速60公里，未超速";
        assertTrue(timing.lead(longText,Locale.TAIWAN)>timing.lead(shortText,Locale.TAIWAN));
        double before=timing.duration(shortText,Locale.TAIWAN);timing.prepared(shortText,Locale.TAIWAN,8,200);
        assertTrue(timing.duration(shortText,Locale.TAIWAN)>before);
        assertEquals(3000,SpeechTiming.waitMillis(200,100,20,2));
        assertEquals(0,SpeechTiming.waitMillis(120,100,20,2));
        assertEquals(1000,SpeechTiming.waitMillis(200,100,0,2));
        assertEquals(0,SpeechTiming.waitMillis(100,100,0,2));
    }
    @Test public void timingReservesPossibleLongerOverLimitWarningWithoutChangingActualSpeech() {
        String actual=say(1,AlertPolicy.Mode.APPROACH,10);
        String estimate=AlertMessage.timingText(camera,400,10,0,0,Locale.TAIWAN,true,true,1,AlertPolicy.Mode.APPROACH);
        assertFalse(actual.contains("超速"));assertTrue(estimate.contains("超速"));
        assertTrue(new SpeechTiming().lead(actual,Locale.TAIWAN)>new SpeechTiming().lead("400公尺",Locale.TAIWAN));
        assertTrue(SpeechTiming.units(estimate,Locale.TAIWAN)>SpeechTiming.units(actual,Locale.TAIWAN));
    }
    @Test public void staleSpeedDoesNotCreateFictitiousLead() {
        assertEquals(0,SpeechTiming.velocity(20,0,3001),0);
        assertEquals(0,SpeechTiming.velocity(Float.NaN,0,0),0);
        assertEquals(20,SpeechTiming.velocity(20,0,3000),0);
    }
}
