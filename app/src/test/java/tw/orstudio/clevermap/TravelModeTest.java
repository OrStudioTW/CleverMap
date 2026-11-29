package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;

public class TravelModeTest {
    // Deliberately different order from the host. Similar road modes stay excluded.
    private enum NativeMode { WALK, TAXI, TWO_WHEELER, BICYCLE, DRIVE, TRANSIT, TAXICAB, UNKNOWN;
        @Override public String toString() { return "DRIVE"; }
    }
    @Test public void onlyExplicitMotorModesEnableEnforcement() {
        for (NativeMode mode : NativeMode.values())
            assertEquals(mode.name(), mode == NativeMode.DRIVE || mode == NativeMode.TWO_WHEELER,
                    TravelMode.of(mode).enabled());
    }
    @Test public void missingAndUntrustedValuesNeverBecomeDriving() {
        assertEquals(TravelMode.UNKNOWN, TravelMode.of(null));
        assertEquals(TravelMode.UNKNOWN, TravelMode.of("DRIVE"));
        assertEquals(TravelMode.UNKNOWN, TravelMode.of(0));
        assertEquals(TravelMode.OTHER, TravelMode.of(NativeMode.UNKNOWN));
    }
}
