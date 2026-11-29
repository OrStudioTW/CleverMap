package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class VoiceWordingTest {
    private Camera camera(Kind kind,String source,String description,Position position) {
        return new Camera("point",new Point(25,121),"中華北路與文賢路口","北向",60,kind,position,description,source);
    }
    @Test public void allNonIntervalSpeechPathsOmitCurrentSpeedRegardlessOfSettings() {
        var cameras=List.of(camera(Kind.SPEED,"public","",Position.POINT),
                camera(Kind.SPEED,"aegis:2","",Position.POINT),camera(Kind.SPEED,"aegis:3","",Position.POINT),
                camera(Kind.TECHNOLOGY,"public","闖紅燈、超速",Position.POINT),
                camera(Kind.TECHNOLOGY,"aegis:4","闖紅燈、超速",Position.POINT));
        for(var c:cameras)for(var locale:List.of(Locale.TAIWAN,Locale.US,new Locale("zho","TWN"),new Locale("eng","USA")))
            for(int stage:new int[]{0,1,2})for(var mode:List.of(AlertPolicy.Mode.APPROACH,AlertPolicy.Mode.FIRST,AlertPolicy.Mode.RECOVERY,AlertPolicy.Mode.COUNTDOWN))
                for(boolean saySpeed:new boolean[]{false,true})for(boolean junction:new boolean[]{false,true})
                    for(String text:List.of(
                            AlertMessage.staged(c,300,20,0,0,locale,saySpeed,true,stage,mode,junction),
                            AlertMessage.mixed(c,stage,mode,300,20,0,0,locale,saySpeed,true,false,junction),
                            AlertMessage.timingText(c,300,20,0,0,locale,saySpeed,true,stage,mode,junction))) {
                        assertFalse(text,text.contains("時速"));
                        assertFalse(text,text.matches("(?s).*\\bspeed [0-9].*"));
                        assertFalse(text,text.contains("已超速"));
                    }
    }
    @Test public void targetLimitsAndOverLimitWarningsRemainWithoutCurrentSpeed() {
        var fixed=camera(Kind.SPEED,"public","",Position.POINT);
        assertEquals("前方300公尺測速照相，速限60公里，超速",AlertMessage.text(fixed,300,20,0,0,Locale.TAIWAN,true,true));
        assertEquals("300公尺固定式，超速",AlertMessage.staged(fixed,300,20,0,0,Locale.TAIWAN,true,true,1,AlertPolicy.Mode.APPROACH));
        var tech=camera(Kind.TECHNOLOGY,"public","超速",Position.POINT);
        assertEquals("前方300公尺科技執法，取締超速，超速",AlertMessage.text(tech,300,20,0,0,Locale.TAIWAN,true,true));
        assertEquals("前方300公尺科技執法，取締超速，未超速",AlertMessage.text(tech,300,10,0,0,Locale.TAIWAN,true,true));
        assertEquals("前方300公尺科技執法，取締超速，速度狀態無法判斷",AlertMessage.text(tech,300,20,0,3001,Locale.TAIWAN,true,true));
        assertEquals("前方300公尺科技執法，取締超速",AlertMessage.text(tech,300,20,0,0,Locale.TAIWAN,true,false));
    }
    @Test public void passedIsShortenedForEveryKindAndIntervalSpeechIsPreserved() {
        for(var kind:Kind.values()) {
            var c=camera(kind,"public","",Position.REFERENCE);
            assertEquals("通過",AlertMessage.staged(c,0,20,0,0,Locale.TAIWAN,true,true,2,AlertPolicy.Mode.PASSED));
            assertEquals("Passed",AlertMessage.staged(c,0,20,0,0,Locale.US,true,true,2,AlertPolicy.Mode.PASSED));
        }
        for(var position:List.of(Position.START,Position.END,Position.REFERENCE)) {
            var c=camera(Kind.SECTION,"public","",position);
            String suffix=position==Position.START?"起點":position==Position.END?"終點":"參考點";
            assertEquals("前方300公尺區間測速"+suffix,AlertMessage.text(c,300,20,0,0,Locale.TAIWAN,true,true));
            assertEquals("300公尺區間測速"+suffix,AlertMessage.staged(c,300,20,0,0,Locale.TAIWAN,true,true,1,AlertPolicy.Mode.APPROACH));
        }
    }
}
