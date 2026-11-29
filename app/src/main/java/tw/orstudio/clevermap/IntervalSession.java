package tw.orstudio.clevermap;

import java.util.*;

/** Ephemeral trip estimates using monotonic time; no state is restored after a process restart. */
final class IntervalSession {
    enum Phase { IDLE, TRACKING, PARTIAL, INVALID, COMPLETE }
    record Snapshot(Phase phase,IntervalData.Match match,long elapsedMillis,double averageKph,String reason) {}
    private long generation=Long.MIN_VALUE,lastSample=-1,entered=-1,finished=-1;
    private long correctionAt=-1,correctionSample=-1;
    private double correctionPosition;
    private double previous=Double.NaN,position;
    private IntervalData.Match current;
    private Phase phase=Phase.IDLE;
    private String reason="";
    private final Set<String> passed=new HashSet<>();
    synchronized void update(long token,boolean active,double progress,long sampled,long speedSample,long now,List<IntervalData.Match> matches) {
        update(token,active,progress,sampled,speedSample,now,matches,Double.NaN);
    }
    synchronized void update(long token,boolean active,double progress,long sampled,long speedSample,long now,List<IntervalData.Match> matches,double nativeSpeed) {
        if(token!=generation){generation=token;clear();passed.clear();}
        if(!active || !Double.isFinite(progress)){clear();return;}
        boolean fresh=sampled>=0 && now>=sampled && now-sampled<=3000 && speedSample>=0 && now>=speedSample && now-speedSample<=3000;
        if(phase==Phase.TRACKING && (!fresh || lastSample>=0 && sampled-lastSample>5000))invalidate("location");
        if(phase==Phase.TRACKING && correctionAt>=0) {
            boolean stationary=fresh && Double.isFinite(nativeSpeed) && nativeSpeed>=0 && nativeSpeed<.5
                    && Math.abs(progress-correctionPosition)<=50 && progress>=current.start()-10;
            if(stationary){correctionAt=-1;correctionSample=-1;}
            else if(sampled>correctionSample || now-correctionAt>=2000)invalidate("backtrack");
        }
        if(sampled==lastSample || !fresh)return;
        if(phase==Phase.COMPLETE && now-finished>8000)clear();
        if(current==null) {
            for(var match:matches)if(!passed.contains(identity(match)) && progress>=match.start() && progress<=match.end()+15) {
                current=match;
                if(Double.isFinite(previous) && previous<match.start() && lastSample>=0 && sampled>lastSample && sampled-lastSample<=3000) {
                    entered=crossing(previous,progress,lastSample,sampled,match.start());phase=Phase.TRACKING;
                } else {phase=Phase.PARTIAL;reason="middle";}
                break;
            }
        }
        if(current!=null) {
            if(phase==Phase.TRACKING && Double.isFinite(previous)) {
                double seconds=Math.max(0,(sampled-lastSample)/1000.0);
                if(progress<previous-10) {
                    boolean bounded=previous-progress<=50 && progress>=current.start()-10;
                    if(bounded && Double.isFinite(nativeSpeed) && nativeSpeed>=0) {
                        if(nativeSpeed>=.5){correctionAt=now;correctionSample=sampled;correctionPosition=progress;}
                    }else invalidate("backtrack");
                }
                if(progress-previous>Math.max(80,seconds*70+30))invalidate("jump");
            }
            if(progress>=current.end() && phase!=Phase.COMPLETE) {
                passed.add(identity(current));
                if(phase==Phase.TRACKING && previous<current.end() && sampled>lastSample) {
                    finished=crossing(previous,progress,lastSample,sampled,current.end());
                    if(finished>entered)phase=Phase.COMPLETE;else invalidate("time");
                }else if(phase!=Phase.INVALID){phase=Phase.PARTIAL;reason="middle";finished=now;}
            }
            if((phase==Phase.PARTIAL || phase==Phase.INVALID) && progress>current.end()+150)clear();
        }
        previous=progress;position=progress;lastSample=sampled;
    }
    private static String identity(IntervalData.Match match){return match.zone().id()+":"+Math.round(match.start());}
    private static long crossing(double before,double after,long first,long last,double at) {
        double t=after>before?Math.max(0,Math.min(1,(at-before)/(after-before))):1;
        return first+Math.round((last-first)*t);
    }
    private void invalidate(String why){phase=Phase.INVALID;reason=why;finished=-1;correctionAt=-1;correctionSample=-1;}
    private void clear(){current=null;phase=Phase.IDLE;reason="";entered=-1;finished=-1;previous=Double.NaN;lastSample=-1;correctionAt=-1;correctionSample=-1;}
    synchronized Snapshot snapshot(long now) {
        long elapsed=entered<0?0:Math.max(0,(phase==Phase.COMPLETE?finished:now)-entered);
        double average=Double.NaN;
        if(elapsed>0 && correctionAt<0 && current!=null && (phase==Phase.TRACKING || phase==Phase.COMPLETE)) {
            double meters=phase==Phase.COMPLETE?current.zone().declaredMeters():Math.max(0,Math.min(position,current.end())-current.start());
            average=meters/elapsed*3600;
        }
        return new Snapshot(phase,current,elapsed,average,reason);
    }
}
