package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;

public class ShortChimeTest {
    @Test public void allSelectedClipsFitWithoutCuttingTheirTail() {
        for(long duration:new long[]{1071,1167,973,865,1607}) {
            float rate=ShortChime.rate(duration);
            assertTrue(rate>1);assertTrue(rate<=8);
            assertTrue(duration/1000.0/rate<=.450001);
        }
        for(var tone:ProximityTone.values())assertTrue(tone.seconds>0 && tone.seconds<=.450001);
    }
    @Test public void shorterNativeClipIsNotSlowedDown() {
        assertEquals(1,ShortChime.rate(200),0);
        assertEquals(.2,ShortChime.seconds(200),0);
    }
    @Test public void unknownDurationAndExcessiveRateFailClosed() {
        for(long duration:new long[]{-1,0,10000})try {ShortChime.rate(duration);fail();}catch(IllegalArgumentException expected){}
    }
}
