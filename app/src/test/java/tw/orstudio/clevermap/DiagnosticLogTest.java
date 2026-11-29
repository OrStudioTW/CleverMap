package tw.orstudio.clevermap;
import org.junit.Test;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.junit.Assert.*;

public class DiagnosticLogTest {
    private final EnumSet<DebugFeature> enabled=EnumSet.noneOf(DebugFeature.class);
    private final List<String> events=new ArrayList<>();
    private final AtomicLong clock=new AtomicLong(10000);
    private final DiagnosticLog log=new DiagnosticLog(enabled::contains,events::add,clock::get,"test-session");
    @Test public void uniqueIndependentKeysRetainExistingVoicePreference(){
        assertEquals(20,DebugFeature.values().length);assertEquals("alert_debug",DebugFeature.VOICE.key());
        Set<String> keys=new HashSet<>();for(var f:DebugFeature.values()){assertTrue(keys.add(f.key()));assertEquals(f,DebugFeature.fromKey(f.key()));}
        assertNull(DebugFeature.fromKey("voice_alerts"));
    }
    @Test public void disabledDoesNotRenderMessages(){
        AtomicInteger renders=new AtomicInteger();for(var f:DebugFeature.values())log.event(f,()->"render="+renders.incrementAndGet());
        assertTrue(events.isEmpty());assertEquals(0,renders.get());
    }
    @Test public void eachFeatureCannotEnableAnother(){
        for(var selected:DebugFeature.values()){
            enabled.clear();enabled.add(selected);events.clear();
            for(var f:DebugFeature.values())log.event(f,()->"event");
            assertEquals(1,events.size());assertTrue(events.get(0).startsWith("feature="+selected+" "));
        }
    }
    @Test public void disablingHasOneFinalControlMarkerAndNoLaterEvents(){
        enabled.add(DebugFeature.LOCATION);log.control(DebugFeature.LOCATION,true);log.event(DebugFeature.LOCATION,()->"first");
        enabled.remove(DebugFeature.LOCATION);log.control(DebugFeature.LOCATION,false);log.event(DebugFeature.LOCATION,()->"must-not-appear");
        assertEquals(3,events.size());assertTrue(events.get(2).endsWith("control=DISABLED"));
    }
    @Test public void suppressionHasIndependentBudgetAndCount(){
        enabled.addAll(EnumSet.allOf(DebugFeature.class));for(int i=0;i<70;i++)log.event(DebugFeature.ROUTE,()->"tick");
        log.event(DebugFeature.LOCATION,()->"independent");assertEquals(65,events.size());
        clock.addAndGet(1000);log.event(DebugFeature.ROUTE,()->"new-window");assertTrue(events.get(65).contains("suppressed=6"));
    }
    @Test public void messagesHaveSessionSequenceAndMonotonicTime(){
        enabled.add(DebugFeature.ROUTE);log.event(DebugFeature.ROUTE,()->"one");clock.incrementAndGet();log.event(DebugFeature.ROUTE,()->"two");
        assertTrue(events.get(0).contains("session=test-session seq=1 uptimeMs=10000"));assertTrue(events.get(1).contains("seq=2 uptimeMs=10001"));
    }
    @Test public void lineLengthAndLineBreaksAreBounded(){
        enabled.add(DebugFeature.HUD);log.event(DebugFeature.HUD,()->"a\nb\r"+"x".repeat(2000));
        assertFalse(events.get(0).contains("\n"));assertFalse(events.get(0).contains("\r"));assertTrue(events.get(0).length()<1700);
    }
    @Test public void loggerFailuresCannotEscapeIntoFeatures(){
        var broken=new DiagnosticLog(f->true,s->{throw new IllegalStateException();},clock::get,"broken");broken.event(DebugFeature.VOICE,()->"event");broken.control(DebugFeature.VOICE,false);
        enabled.add(DebugFeature.VOICE);log.event(DebugFeature.VOICE,()->{throw new IllegalArgumentException();});assertTrue(events.get(0).contains("diagnostic-render-error"));
    }
    @Test public void invalidPreferenceFallsBackToDisabled(){
        var broken=new DiagnosticLog(f->{throw new ClassCastException();},events::add,clock::get,"broken");broken.event(DebugFeature.VOICE,()->"never");assertTrue(events.isEmpty());
    }
    @Test public void errorDetailExcludesExceptionPayload(){
        Exception error=new IllegalStateException("GPS=private-coordinate token=secret address=private");
        String detail=DiagnosticLog.failure("fixed-stage",new java.lang.reflect.InvocationTargetException(error));
        assertTrue(detail.contains("IllegalStateException"));assertFalse(detail.contains("private"));assertFalse(detail.contains("secret"));assertTrue(detail.contains("DiagnosticLogTest"));
    }
}
