package tw.orstudio.clevermap;

import java.util.*;

/** Content estimate before synthesis, corrected by the native prepared audio's duration. */
final class SpeechTiming {
    private final Map<String,Double> rates=new HashMap<>();
    private double synthesisSeconds=.7;
    private float playbackRate=1;
    void playbackRate(float rate){playbackRate=Float.isFinite(rate)&&rate>=.75f&&rate<=2?rate:1;}
    static boolean chinese(Locale locale){return Set.of("zh","zho","chi","cmn").contains(locale.getLanguage());}
    static double units(String text,Locale locale) {
        if(chinese(locale))return Math.max(1,text.codePoints().filter(c->Character.isLetterOrDigit(c)).count());
        return Math.max(1,Arrays.stream(text.trim().split("\\s+")).filter(s->!s.isBlank()).count());
    }
    double duration(String text,Locale locale) {
        return SpeechRate.seconds(Math.max(1,units(text,locale)*rates.getOrDefault(chinese(locale)?"zh":"en",chinese(locale)?.29:.40)+.35),playbackRate);
    }
    double lead(String text,Locale locale){return duration(text,locale)+synthesisSeconds+1.5;}
    void prepared(String text,Locale locale,double seconds,long synthesisMillis) {
        if(Double.isFinite(seconds) && seconds>=.3 && seconds<=45) {
            String key=chinese(locale)?"zh":"en";
            double measured=Math.max(.05,(seconds-.35)/units(text,locale));
            rates.merge(key,measured,(old,value)->old*.5+value*.5);
        }
        if(synthesisMillis>=0 && synthesisMillis<=12000)synthesisSeconds=synthesisSeconds*.7+synthesisMillis/1000.0*.3;
    }
    static double velocity(float speed,long sampledAt,long now) {
        return Float.isFinite(speed) && speed>=0 && sampledAt>=0 && now>=sampledAt && now-sampledAt<=3000?speed:0;
    }
    static long waitMillis(double remaining,double target,double velocity,double audioSeconds) {
        if(!Double.isFinite(remaining) || !Double.isFinite(audioSeconds))return 0;
        if(velocity<.5)return remaining>target+5?1000:0;
        return Math.max(0,Math.round(((remaining-target)/velocity-audioSeconds)*1000));
    }
    static boolean fits(double remaining,double target,double velocity,double audioSeconds) {
        return velocity<.5 || (remaining-target)/velocity>=audioSeconds-1;
    }
    static boolean compact(double remaining,double velocity) {
        // Time to the point, rather than a fixed distance. Keep unknown/stationary speed distinct.
        return Double.isFinite(remaining) && remaining>0 && Double.isFinite(velocity) && velocity>=.5 && remaining/velocity<6;
    }
    static boolean mixedFits(double remaining,double velocity,double voiceSeconds,double chimeSeconds) {
        if(!Double.isFinite(remaining)||remaining<=0||!Double.isFinite(velocity)||velocity<0
                ||!Double.isFinite(voiceSeconds)||voiceSeconds<=0||!Double.isFinite(chimeSeconds)||chimeSeconds<0)return false;
        double budget=voiceSeconds+.5+(chimeSeconds>0?chimeSeconds+.5:0);
        return velocity<.5 || remaining/velocity>=budget;
    }
    static boolean combineWindow(double remaining,double target,double velocity,double prefixSeconds,double tailSeconds) {
        if(!Double.isFinite(remaining)||remaining<=0||!Double.isFinite(velocity)||velocity<0
                ||!Double.isFinite(prefixSeconds)||prefixSeconds<=0||!Double.isFinite(tailSeconds)||tailSeconds<=0)return false;
        if(target<=0)return true;
        return velocity<.5?remaining<=target+5:remaining-target<=velocity*(prefixSeconds+tailSeconds+1.5);
    }
}
