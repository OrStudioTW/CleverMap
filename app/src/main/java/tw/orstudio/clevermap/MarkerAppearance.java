package tw.orstudio.clevermap;

/** Finite marker styles. Native speed samples belong to one route generation. */
final class MarkerAppearance {
    record Motion(float metersPerSecond,long sampledAt,long generation) {
        static final Motion UNKNOWN=new Motion(-1,-1,Long.MIN_VALUE);
    }
    record Palette(int foreground,int background,int outline) {}
    static Boolean nativeTextNight(int color) {
        int alpha=color>>>24,r=(color>>>16)&255,g=(color>>>8)&255,b=color&255;
        if(alpha<200 || Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>32)return null;
        int light=(r+g+b)/3;
        return light>=160?Boolean.TRUE:light<=96?Boolean.FALSE:null;
    }
    static Motion eligible(Motion sample,long generation,boolean active,long now) {
        return active && sample.generation()==generation && NavigationHudModel.fresh(sample.metersPerSecond(),sample.sampledAt(),now)
                ?sample:Motion.UNKNOWN;
    }
    static AlertPolicy.SpeedState state(RouteMatcher.Camera camera,Motion motion,long now) {
        if(camera.limit()>300 || camera.kind()==RouteMatcher.Kind.TECHNOLOGY && !EnforcementSpeech.measuresSpeed(camera))
            return AlertPolicy.SpeedState.UNKNOWN;
        return AlertPolicy.speed(motion.metersPerSecond(),motion.sampledAt(),now,camera.limit());
    }
    static Palette palette(boolean night,AlertPolicy.SpeedState state) {
        int foreground=night?0xffffffff:0xff000000,background=night?0xff000000:0xffffffff;
        int outline=switch(state) {
            case OVER->0xfff51828;
            case WITHIN->night?0xff43d17b:0xff16883e;
            case UNKNOWN->foreground;
        };
        return new Palette(foreground,background,outline);
    }
}
