package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpeechRateTest {
    @Test public void choicesAreBoundedAndBadSavedValuesRemainNormal() {
        assertEquals(6,SpeechRate.values().length);
        for(String s:Arrays.asList(null,"0","NaN","Infinity","99","-1","1.333"))assertSame(SpeechRate.NORMAL,SpeechRate.selected(s));
        for(var value:SpeechRate.values())assertSame(value,SpeechRate.selected(value.code));
    }
    @Test public void effectiveDurationScalesBothFasterAndSlowerWithoutChangingUnknown() {
        assertEquals(4,SpeechRate.seconds(6,1.5f),.001);assertEquals(8,SpeechRate.seconds(6,.75f),.001);
        assertEquals(6,SpeechRate.seconds(6,Float.NaN),0);assertEquals(-1,SpeechRate.seconds(-1,2),0);
        assertEquals(0,SpeechRate.seconds(0,2),0);
    }
    @Test public void synthesisLatencyDoesNotGetAcceleratedAndMeasuredBaseRemainsReusable() {
        var timing=new SpeechTiming();String text="前方路口有科技執法";double normal=timing.duration(text,Locale.TAIWAN);
        double latency=timing.lead(text,Locale.TAIWAN)-normal;timing.playbackRate(1.5f);
        assertEquals(normal/1.5,timing.duration(text,Locale.TAIWAN),.001);assertEquals(latency,timing.lead(text,Locale.TAIWAN)-timing.duration(text,Locale.TAIWAN),.001);
        timing.prepared(text,Locale.TAIWAN,6,100);double faster=timing.duration(text,Locale.TAIWAN);timing.playbackRate(1);assertEquals(faster*1.5,timing.duration(text,Locale.TAIWAN),.001);
    }
    enum Origin {NON_AUDIO,CHIME,NETWORK}
    public static class FakeAudio {public Origin source(){return Origin.CHIME;}}
    public static class SilentAudio {public Origin source(){return Origin.NON_AUDIO;}}
    public static class UnsupportedAudio {public Origin source(){return Origin.NETWORK;}}
    @Test public void tonesAndUnresolvedAudioStayUntouchedWithoutAPlayer()throws Exception {
        var rate=new NativeSpeechRate(List.of(),FakeAudio.class.getMethod("source"));assertFalse(rate.configure(new FakeAudio(),2,"GUIDANCE"));
        var silent=new NativeSpeechRate(List.of(),SilentAudio.class.getMethod("source"));assertFalse(silent.configure(new SilentAudio(),2,"GUIDANCE"));
        var unsupported=new NativeSpeechRate(List.of(),UnsupportedAudio.class.getMethod("source"));var audio=new UnsupportedAudio();assertFalse(unsupported.configure(audio,2,"GUIDANCE"));assertEquals(6,unsupported.seconds(audio,6),0);
    }
}
