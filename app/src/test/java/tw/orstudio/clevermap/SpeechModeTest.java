package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpeechModeTest {
    @Test public void singleRequiresRealAlertsOnlyAndNeverFullMuteOrUnknown(){
        assertTrue(SpeechMode.SINGLE.allows("MINIMAL"));
        for(String state:new String[]{"UNMUTED","MUTED","UNKNOWN","minimal"})assertFalse(SpeechMode.SINGLE.allows(state));
    }
    @Test public void mixedKeepsAlertGapsButHonorsNativeMute(){
        assertTrue(SpeechMode.MIXED.allows("UNMUTED"));assertFalse(SpeechMode.MIXED.allows("MINIMAL"));
        assertFalse(SpeechMode.MIXED.allows("MUTED"));assertFalse(SpeechMode.MIXED.allows("UNKNOWN"));
    }
    @Test public void defaultAndCorruptSavedValuesUseMixed(){
        assertEquals(SpeechMode.MIXED,SpeechMode.selected(null));assertEquals(SpeechMode.MIXED,SpeechMode.selected("bad"));
        assertEquals("single",SpeechMode.selected("single").code());assertEquals("mixed",SpeechMode.selected("mixed").code());
    }
    @Test public void silentNativeJobsAreNeverPromotedIntoCombinedSpeech(){
        assertTrue(SpeechMode.MIXED.combines("UNMUTED","NETWORK"));assertTrue(SpeechMode.MIXED.combines("UNMUTED","NETWORK_PREFETCHED"));
        assertFalse(SpeechMode.MIXED.combines("UNMUTED","NON_AUDIO"));assertFalse(SpeechMode.MIXED.combines("UNMUTED","UNKNOWN"));
        assertFalse(SpeechMode.MIXED.combines("MINIMAL","NETWORK"));assertFalse(SpeechMode.SINGLE.combines("UNMUTED","NETWORK"));
    }
    @Test public void alertsOnlyDoesNotReserveSilentRouteSpeechWindows(){
        assertTrue(SpeechMode.SINGLE.routeSpeechMuted("MINIMAL"));assertFalse(SpeechMode.MIXED.routeSpeechMuted("MINIMAL"));
        for(String state:new String[]{"UNMUTED","MUTED","UNKNOWN"}){
            assertFalse(SpeechMode.SINGLE.routeSpeechMuted(state));assertFalse(SpeechMode.MIXED.routeSpeechMuted(state));
        }
    }
    @Test public void independentSwitchesHaveFourDistinctCombinations(){
        for(boolean mixed:new boolean[]{false,true})for(boolean single:new boolean[]{false,true}){
            assertEquals(mixed?SpeechMode.MIXED:SpeechMode.OFF,SpeechMode.active(mixed,single,"UNMUTED"));
            assertEquals(single?SpeechMode.SINGLE:SpeechMode.OFF,SpeechMode.active(mixed,single,"MINIMAL"));
            for(String sound:new String[]{"MUTED","UNKNOWN"})assertEquals(SpeechMode.OFF,SpeechMode.active(mixed,single,sound));
        }
    }
    @Test public void migratingSingleKeepsMixedOffAndOtherOldValuesKeepMixedOn(){assertFalse(SpeechMode.migratedMixed("single"));assertTrue(SpeechMode.migratedMixed("mixed"));assertTrue(SpeechMode.migratedMixed(null));}
}
