package tw.orstudio.clevermap;

/** User-selected host resources; durations are initial estimates corrected by native prepared audio. */
enum ProximityTone {
    ONE("da_navigation_chimes_pah_dee",1.071),
    TWO("da_navigation_chimes_pah_dum",1.167),
    THREE("da_traffic_report_ding_dong",.973),
    FOUR("da_traffic_report_too_loo",.865),
    FIVE("test_sound",1.607);
    final String resource;
    final double seconds;
    ProximityTone(String resource,double seconds){this.resource=resource;this.seconds=ShortChime.seconds(Math.round(seconds*1000));}
    String code(){return Integer.toString(ordinal()+1);}
    static ProximityTone selected(String code) {
        for(var tone:values())if(tone.code().equals(code))return tone;
        return ONE;
    }
    static long gapMillis(double remaining,double velocity,double audioSeconds) {
        double gap=.2+1.8*Math.max(0,Math.min(1,remaining/100));
        if(Double.isFinite(velocity) && velocity>=.5)
            gap=Math.min(gap,Math.max(.2,(remaining/velocity-audioSeconds)*.2));
        return Math.round(gap*1000);
    }
    static boolean fits(double remaining,double velocity,double audioSeconds) {
        return Double.isFinite(remaining) && Double.isFinite(velocity) && Double.isFinite(audioSeconds)
                && remaining>0 && remaining<=100 && velocity>=.5 && audioSeconds>0
                && remaining/velocity>=audioSeconds+.15;
    }
}
