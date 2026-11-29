package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class AlertMessageTest {
    private Camera camera(Kind kind,int limit,String description){return new Camera("public",new Point(25,121),"公開公告","北向",limit,kind,Position.POINT,description,"test");}
    private String say(Camera camera,float speed,long now){return AlertMessage.text(camera,1200,speed,0,now,Locale.TAIWAN,true,true);}
    @Test public void technologyDoesNotAssumeSpeedEnforcementFromLimit() {
        var camera=camera(Kind.TECHNOLOGY,60,"闖紅燈、未停讓行人");String text=say(camera,30,0);
        assertTrue(text.contains("闖紅燈"));assertTrue(text.contains("未停讓行人"));
        assertFalse(text.contains("時速"));assertFalse(text.contains("超速"));
    }
    @Test public void explicitTechnologySpeedAndUnknownLimitAreDifferent() {
        assertTrue(say(camera(Kind.TECHNOLOGY,60,"闖紅燈、超速"),30,0).contains("超速"));
        assertTrue(say(camera(Kind.TECHNOLOGY,0,"超速"),10,0).contains("無法判斷"));
    }
    @Test public void staleOrInvalidSpeedNeverSaysWithinLimitOrZero() {
        for(String text:List.of(say(camera(Kind.SPEED,60,""),10,3001),say(camera(Kind.SPEED,60,""),-1,0))) {
            assertTrue(text.endsWith("速限60公里"));assertFalse(text.contains("未超速"));assertFalse(text.contains("超速"));assertFalse(text.contains("時速"));
        }
    }
    @Test public void missingTechnologyItemsProduceOnlyGenericReminder() {
        String text=say(camera(Kind.TECHNOLOGY,0,""),-1,0);
        assertEquals("前方1.2公里科技執法",text);
    }
    @Test public void unknownVoiceLanguageFailsWithoutGuessingUiLanguage() {
        assertNull(AlertMessage.text(camera(Kind.SPEED,60,""),500,10,0,0,Locale.JAPAN,true,true));
    }
    @Test public void contentSwitchesAndEnglishVoiceWorkIndependently() {
        String text=AlertMessage.text(camera(Kind.SPEED,60,""),500,30,0,0,Locale.US,false,false);
        assertEquals("Speed camera in 500 meters, speed limit 60 kilometers per hour. Over the posted speed limit",text);
        assertTrue(AlertMessage.text(camera(Kind.TECHNOLOGY,60,"闖紅燈、超速"),500,30,0,0,Locale.US,true,true).contains("red light violations"));
    }
    @Test public void cameraLimitIsMandatoryAndNeverInventedFromCurrentSpeed() {
        assertEquals("前方1.2公里測速照相，速限40公里，超速",say(camera(Kind.SPEED,40,""),55/3.6f,0));
        assertEquals("前方1.2公里測速照相，速限80公里",say(camera(Kind.SPEED,80,""),55/3.6f,0));
        assertEquals("前方1.2公里測速照相",say(camera(Kind.SPEED,0,""),100/3.6f,0));
        assertEquals("前方1公里測速照相，速限60公里，超速",AlertMessage.text(camera(Kind.SPEED,60,""),1000,20,0,0,Locale.TAIWAN,false,false));
    }
    @Test public void intervalReferenceIsNeverAnnouncedAsZoneEntry() {
        var camera=new Camera("ref",new Point(25,121),"公告","",0,Kind.SECTION,Position.REFERENCE,"","source");
        String text=say(camera,10,0);assertTrue(text.contains("參考點"));assertFalse(text.contains("起點"));assertFalse(text.contains("時速"));
    }
    @Test public void nativeTtsIsoThreeLetterLanguagesAreRecognized() {
        assertNotNull(AlertMessage.text(camera(Kind.SPEED,60,""),500,10,0,0,new Locale("eng","USA"),true,true));
        assertTrue(AlertMessage.text(camera(Kind.SPEED,60,""),500,10,0,0,new Locale("zho","TWN"),true,true).contains("測速照相"));
    }
    @Test public void explicitExclusionsDoNotBecomeSpeedEnforcement() {
        assertFalse(EnforcementSpeech.measuresSpeed(camera(Kind.TECHNOLOGY,60,"闖紅燈，不含超速")));
        assertFalse(EnforcementSpeech.items("闖紅燈，不取締超速").contains("超速"));
    }
}
