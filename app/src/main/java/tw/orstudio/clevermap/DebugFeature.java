package tw.orstudio.clevermap;

/** Independent diagnostic gates; VOICE deliberately retains the existing preference. */
enum DebugFeature {
    COMPATIBILITY, SETTINGS, AEGIS, OFFICIAL_DATA, SOURCE_SELECTION, ROUTE, DIRECTION,
    ROAD_AREAS, MARKERS, MARKER_STYLE, ROUTE_DETAILS, POINT_DETAILS, HUD, VOICE,
    CHIMES, SPEECH_RATE, INTERVAL, INTERVAL_PATH, LOCATION, CAR;
    String key(){return this==VOICE?"alert_debug":"debug_"+name().toLowerCase(java.util.Locale.ROOT);}
    static DebugFeature fromKey(String key){for(var value:values())if(value.key().equals(key))return value;return null;}
}
