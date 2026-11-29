package tw.orstudio.clevermap;

import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Unit selection and locale-aware numbers shared by enforcement distances. */
final class DistanceFormat {
    record Quantity(String number, boolean kilometers) {}

    static Quantity quantity(double meters, Locale locale) {
        if (!Double.isFinite(meters)) throw new IllegalArgumentException("Unavailable distance");
        meters = Math.max(0, meters);
        boolean kilometers = meters >= 1000;
        NumberFormat number = NumberFormat.getNumberInstance(locale);
        number.setGroupingUsed(false);
        number.setMaximumFractionDigits(kilometers ? 1 : 0);
        number.setMinimumFractionDigits(0);
        number.setRoundingMode(RoundingMode.HALF_UP);
        return new Quantity(number.format(kilometers ? meters / 1000 : meters), kilometers);
    }
}
