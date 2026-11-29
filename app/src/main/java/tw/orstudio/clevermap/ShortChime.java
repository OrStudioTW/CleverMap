package tw.orstudio.clevermap;

/** Requested playback rate; the separate audible-window cap may truncate a native clip tail. */
final class ShortChime {
    static final double TARGET_SECONDS=.45;
    static float rate(long durationMillis) {
        if(durationMillis<=0)throw new IllegalArgumentException("Missing prepared chime duration");
        double rate=Math.max(1,Math.ceil(durationMillis/(TARGET_SECONDS*1000)*1000)/1000);
        if(rate>8)throw new IllegalArgumentException("Native chime rate exceeds supported budget");
        return (float)rate;
    }
    static double seconds(long durationMillis) {return durationMillis/1000.0/rate(durationMillis);}
}
