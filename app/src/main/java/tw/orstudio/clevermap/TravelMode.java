package tw.orstudio.clevermap;

/** Retained native enum names, never ordinals, localized labels or a saved default. */
enum TravelMode {
    DRIVE, TWO_WHEELER, OTHER, UNKNOWN;

    static TravelMode of(Object value) {
        if (!(value instanceof Enum<?> mode)) return UNKNOWN;
        return switch (mode.name()) {
            case "DRIVE" -> DRIVE;
            case "TWO_WHEELER" -> TWO_WHEELER;
            default -> OTHER;
        };
    }

    boolean enabled() { return this == DRIVE || this == TWO_WHEELER; }
}
