package tw.orstudio.clevermap;

import org.junit.Test;
import java.util.Locale;
import static org.junit.Assert.*;

public class DistanceFormatTest {
    @Test public void switchesAtOneKilometer() {
        assertEquals(new DistanceFormat.Quantity("999", false), DistanceFormat.quantity(999, Locale.TAIWAN));
        assertEquals(new DistanceFormat.Quantity("1", true), DistanceFormat.quantity(1000, Locale.TAIWAN));
        assertEquals(new DistanceFormat.Quantity("1.2", true), DistanceFormat.quantity(1200, Locale.TAIWAN));
    }
    @Test public void roundsToAtMostOneDecimal() {
        assertEquals("1.3", DistanceFormat.quantity(1250, Locale.US).number());
        assertEquals("12", DistanceFormat.quantity(12000, Locale.US).number());
        assertEquals("161.6", DistanceFormat.quantity(161600, Locale.US).number());
    }
    @Test public void usesHostLanguageNumberSeparators() {
        assertEquals(new DistanceFormat.Quantity("1,2", true), DistanceFormat.quantity(1200, Locale.GERMANY));
    }
    @Test public void passedDistanceClampsToZero() {
        assertEquals(new DistanceFormat.Quantity("0", false), DistanceFormat.quantity(-15, Locale.US));
    }
    @Test(expected = IllegalArgumentException.class) public void doesNotInventUnknownDistance() {
        DistanceFormat.quantity(Double.NaN, Locale.US);
    }
}
