package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProximityToneTest {
    @Test public void selectedFiveKeepUserOrderAndInvalidValueFallsBackToFirst() {
        String[] resources={"da_navigation_chimes_pah_dee","da_navigation_chimes_pah_dum","da_traffic_report_ding_dong","da_traffic_report_too_loo","test_sound"};
        for(int i=0;i<5;i++)assertEquals(resources[i],ProximityTone.selected(Integer.toString(i+1)).resource);
        for(String invalid:new String[]{null,"0","6","03","corrupt"})assertEquals(ProximityTone.ONE,ProximityTone.selected(invalid));
    }
    @Test public void gapsBecomeShorterAndReserveAudibleClipTimeAtHigherSpeed() {
        long far=ProximityTone.gapMillis(100,10,1.071),middle=ProximityTone.gapMillis(50,10,1.071),near=ProximityTone.gapMillis(20,10,1.071);
        assertTrue(far>middle);assertTrue(middle>near);assertTrue(near>=200);
        assertTrue(ProximityTone.gapMillis(100,30,1.071)<far);
        for(var tone:ProximityTone.values())assertTrue(ProximityTone.gapMillis(5,30,tone.seconds)>=200);
    }
    @Test public void clipMustStartInsideHundredAndHaveRoomToFinish() {
        assertTrue(ProximityTone.fits(100,20,1.071));
        assertFalse(ProximityTone.fits(101,20,1.071));
        assertFalse(ProximityTone.fits(20,20,1.071));
        assertFalse(ProximityTone.fits(100,0,1.071));
        assertFalse(ProximityTone.fits(100,Double.NaN,1));
        assertFalse(ProximityTone.fits(-1,10,1));
        assertFalse(ProximityTone.fits(100,10,Double.NaN));
    }
}
