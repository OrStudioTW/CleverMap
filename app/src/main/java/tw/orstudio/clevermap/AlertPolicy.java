package tw.orstudio.clevermap;

import java.util.*;

/** One pending approach notice, scoped to a route generation and a particular pass. */
final class AlertPolicy {
    enum Mode { APPROACH, FIRST, RECOVERY, COUNTDOWN, CHIME, PASSED }
    record Notice(RouteMatcher.Hit hit, int stage, long generation, long createdAt,Mode mode,int cycle,double target) {
        Notice(RouteMatcher.Hit hit,int stage,long generation,long createdAt){this(hit,stage,generation,createdAt,Mode.APPROACH,0,0);}
    }
    interface Lead { double seconds(RouteMatcher.Hit hit,int stage,double target); }
    private record Repeat(long finishedAt,double remaining,int cycle) {}
    private record Chime(long finishedAt,double progress,int cycle) {}
    enum SpeedState { OVER, WITHIN, UNKNOWN }
    private long generation = Long.MIN_VALUE;
    private final Map<String,Integer> consumed = new HashMap<>();
    private final Map<String,Integer> missed = new HashMap<>();
    private final Map<String,Integer> failures = new HashMap<>();
    private final Map<String,Long> retryAfter = new HashMap<>();
    private final Set<String> compact = new HashSet<>();
    private final Map<String,Repeat> repeats=new HashMap<>();
    private final Map<String,Integer> countdowns=new HashMap<>();
    private final Map<String,Chime> chimes=new HashMap<>();
    private final Set<String> chimePassed=new HashSet<>();
    private final Map<String,Long> passed=new HashMap<>();
    private final Set<String> passedConsumed=new HashSet<>(),seenAhead=new HashSet<>();
    private Notice pending;
    private RouteMatcher.Hit focus;
    private double[] focusWindows=new double[0];
    private Map<RouteMatcher.Hit,Double> passageEnds=Map.of();
    void passages(Map<RouteMatcher.Hit,Double> ends){passageEnds=Map.copyOf(ends);}
    private double end(RouteMatcher.Hit hit){return passageEnds.getOrDefault(hit,hit.fromStartMeters());}
    boolean passedWindow(RouteMatcher.Hit hit,double progress){double remaining=end(hit)-progress;return remaining<0 && remaining>=-150;}
    private final Set<String> retired=new HashSet<>(),handled=new HashSet<>(),waitingFirst=new HashSet<>();
    private String releaseTag="";
    String releaseTag(){return releaseTag;}
    private double previous = Double.NaN;
    static int[] thresholds(int... values) {
        return Arrays.stream(values).filter(v -> v >= 50 && v <= 2000).distinct().boxed()
                .sorted(Comparator.reverseOrder()).limit(3).mapToInt(Integer::intValue).toArray();
    }
    static SpeedState speed(float metersPerSecond, long sampledAt, long now, int limit) {
        if (!Float.isFinite(metersPerSecond) || metersPerSecond < 0 || sampledAt < 0
                || now < sampledAt || now - sampledAt > 3000 || limit <= 0) return SpeedState.UNKNOWN;
        return metersPerSecond * 3.6 > limit + 0.001 ? SpeedState.OVER : SpeedState.WITHIN;
    }
    void reset(long token) { generation=token; consumed.clear();missed.clear();failures.clear();retryAfter.clear();compact.clear();repeats.clear();countdowns.clear();chimes.clear();chimePassed.clear();passed.clear();passedConsumed.clear();seenAhead.clear();retired.clear();handled.clear();waitingFirst.clear();focus=null;releaseTag="";pending=null;previous=Double.NaN; }
    private int completed(String key){return Math.max(consumed.getOrDefault(key,-1),missed.getOrDefault(key,-1));}
    private void schedule(double progress,List<RouteMatcher.Hit> hits,java.util.function.Function<RouteMatcher.Kind,int[]> distances,double velocity,Lead lead) {
        if(focus!=null && (progress>=end(focus)+15 || !hits.contains(focus) || distances.apply(focus.camera().kind()).length==0)) {
            if(progress>=end(focus)+15) {
                retired.add(key(focus));releaseTag="kind="+focus.camera().kind()+" site="+Integer.toUnsignedString(focus.camera().id().hashCode())
                        +" endRemaining="+Math.round(end(focus)-progress)+" continuous="+(seenAhead.contains(key(focus))&&Double.isFinite(previous)&&progress>=previous&&progress-previous<=100);
            }
            focus=null;
        }
        if(focus==null)focus=hits.stream().filter(h->end(h)>=progress-15 && h.fromStartMeters()<=progress+3000
                && !retired.contains(key(h)) && distances.apply(h.camera().kind()).length>0)
                .min(Comparator.comparingDouble(RouteMatcher.Hit::fromStartMeters)).orElse(null);
        if(focus==null){focusWindows=new double[0];return;}
        handled.add(key(focus));
        int[] ownStages=distances.apply(focus.camera().kind());focusWindows=new double[ownStages.length];
        for(int i=0;i<ownStages.length;i++)focusWindows[i]=ownStages[i]+velocity*lead.seconds(focus,i,ownStages[i]);
        for(var hit:hits)if(hit.fromStartMeters()>focus.fromStartMeters() && completed(key(hit))<0) {
            int[] stages=distances.apply(hit.camera().kind());double remaining=hit.fromStartMeters()-progress;
            if(stages.length>0 && remaining>0 && remaining<=stages[0]+velocity*lead.seconds(hit,0,stages[0]))waitingFirst.add(key(hit));
        }
    }
    private boolean focused(RouteMatcher.Hit hit){return focus!=null && key(focus).equals(key(hit));}
    String focusTag(){return focus==null?"none":Integer.toUnsignedString(key(focus).hashCode());}
    Notice update(long token, boolean active, double progress, List<RouteMatcher.Hit> hits,
                  java.util.function.Function<RouteMatcher.Kind,int[]> distances, long now) {
        return update(token,active,progress,hits,distances,now,0,(h,s,t)->0,false,false);
    }
    Notice update(long token,boolean active,double progress,List<RouteMatcher.Hit> hits,
                  java.util.function.Function<RouteMatcher.Kind,int[]> distances,long now,double velocity,
                  Lead lead,boolean repeatEnabled,boolean passedEnabled) {
        return update(token,active,progress,hits,distances,now,velocity,lead,repeatEnabled,passedEnabled,false,1);
    }
    Notice update(long token,boolean active,double progress,List<RouteMatcher.Hit> hits,
                  java.util.function.Function<RouteMatcher.Kind,int[]> distances,long now,double velocity,
                  Lead lead,boolean repeatEnabled,boolean passedEnabled,boolean chimesEnabled,double clipSeconds) {
        return update(token,active,progress,hits,distances,now,velocity,lead,repeatEnabled,passedEnabled,
                kind->chimesEnabled && kind==RouteMatcher.Kind.SPEED,kind->clipSeconds);
    }
    Notice update(long token,boolean active,double progress,List<RouteMatcher.Hit> hits,
                  java.util.function.Function<RouteMatcher.Kind,int[]> distances,long now,double velocity,
                  Lead lead,boolean repeatEnabled,boolean passedEnabled,
                  java.util.function.Predicate<RouteMatcher.Kind> chimeKinds,java.util.function.ToDoubleFunction<RouteMatcher.Kind> clipLengths) {
        boolean chimesEnabled=Arrays.stream(RouteMatcher.Kind.values()).anyMatch(chimeKinds);
        if (generation != token) reset(token);
        if (!active || !Double.isFinite(progress)) { pending=null;previous=Double.NaN;seenAhead.clear();passed.clear();return null; }
        schedule(progress,hits,distances,velocity,lead);
        // A GPS snap/backtrack must not replay already consumed notices.
        boolean jump=Double.isFinite(previous) && (progress < previous-50 || progress > previous+100);
        // Latch the crossing before a large forward update clears its observation window.
        for(var hit:hits)if(hit.fromStartMeters()<=progress && seenAhead.contains(key(hit)))chimePassed.add(key(hit));
        if(jump){pending=null;seenAhead.clear();passed.clear();if(chimesEnabled){repeats.clear();chimes.clear();}}
        if(!passedEnabled)passed.clear();
        Notice best=null;
        for (var hit:hits) {
            String key=key(hit);
            double clipSeconds=clipLengths.applyAsDouble(hit.camera().kind());
            double remaining=hit.fromStartMeters()-progress;
            if(chimeKinds.test(hit.camera().kind()) && remaining<=0 && seenAhead.contains(key))chimePassed.add(key);
            int[] stages=distances.apply(hit.camera().kind());
            if(stages.length==0){passed.remove(key);continue;}
            if(remaining>0 && remaining<=3000)seenAhead.add(key);
            if(passedEnabled && handled.contains(key) && !jump && Double.isFinite(previous) && previous<=end(hit)
                    && passedWindow(hit,progress) && seenAhead.contains(key) && !passedConsumed.contains(key))passed.putIfAbsent(key,now);
            if(passedEnabled && passed.containsKey(key) && !passedConsumed.contains(key)
                    && passedWindow(hit,progress) && now-passed.get(key)<=8000) {
                if(best==null || best.mode!=Mode.PASSED || hit.fromStartMeters()<best.hit.fromStartMeters())best=new Notice(hit,2,generation,passed.get(key),Mode.PASSED,0,0);
            }
            if(!focused(hit) || remaining<=0 || remaining>3000 || chimePassed.contains(key))continue;
            int crossed=-1;
            for(int i=0;i<stages.length;i++)if(remaining<=stages[i]+velocity*lead.seconds(hit,i,stages[i]))crossed=i;
            Notice candidate=null;
            if(waitingFirst.contains(key) && completed(key)<0 && now>=retryAfter.getOrDefault(key+":0",0L))
                candidate=new Notice(hit,0,generation,now,Mode.FIRST,0,0);
            else if(crossed>=0 && completed(key)<crossed && now>=retryAfter.getOrDefault(key+":"+crossed,0L)) {
                boolean recovery=compact.contains(key+":"+crossed) || failures.containsKey(key+":"+crossed) || remaining<stages[crossed]-Math.max(5,velocity);
                candidate=new Notice(hit,crossed,generation,now,recovery?Mode.RECOVERY:Mode.APPROACH,0,recovery?0:stages[crossed]);
            }
            Repeat repeat=repeats.get(key);
            boolean proximity=chimeKinds.test(hit.camera().kind());
            if(proximity && remaining<=100) {
                candidate=null;
                Chime last=chimes.get(key);
                if(!chimePassed.contains(key) && ProximityTone.fits(remaining,velocity,clipSeconds)
                        && (last==null || last.finishedAt>=0 && progress-last.progress>=2
                        && now-last.finishedAt>=ProximityTone.gapMillis(remaining,velocity,clipSeconds)))
                    candidate=new Notice(hit,2,generation,now,Mode.CHIME,last==null?1:last.cycle+1,0);
            }
            if(candidate==null && !proximity && repeatEnabled && stages.length==3 && consumed.getOrDefault(key,-1)>=2 && repeat!=null
                    && now-repeat.finishedAt>=150 && remaining<repeat.remaining && remaining<=stages[2]) {
                for(int cycle=1;cycle<=2;cycle++) {
                    int target=cycle==1?100:50;
                    if(target>=stages[2] || countdowns.getOrDefault(key,0)>=cycle)continue;
                    if(remaining<target-Math.max(5,velocity)){countdowns.put(key,cycle);continue;}
                    if(remaining<=target+velocity*lead.seconds(hit,3,target)) {
                        candidate=new Notice(hit,2,generation,now,Mode.COUNTDOWN,cycle,target);break;
                    }
                }
            }
            if(candidate!=null && (best==null || best.mode!=Mode.PASSED && hit.fromStartMeters()<best.hit.fromStartMeters()))best=candidate;
        }
        previous=progress;
        if(best!=null && (pending==null || !key(best.hit).equals(key(pending.hit)) || best.stage!=pending.stage
                || best.mode!=pending.mode || best.cycle!=pending.cycle || now-pending.createdAt>8000))pending=best;
        if(pending!=null && (!ready(pending,token,progress) || now-pending.createdAt>8000
                || pending.mode==Mode.CHIME && (!chimeKinds.test(pending.hit.camera().kind()) || !ProximityTone.fits(pending.hit.fromStartMeters()-progress,velocity,clipLengths.applyAsDouble(pending.hit.camera().kind())))
                || chimeKinds.test(pending.hit.camera().kind()) && pending.mode!=Mode.CHIME && pending.mode!=Mode.PASSED
                    && pending.hit.fromStartMeters()-progress<=100
                || velocity>0 && pending.mode==Mode.APPROACH && pending.hit.fromStartMeters()-progress<pending.target-Math.max(5,velocity)
                || distances.apply(pending.hit.camera().kind()).length==0)) pending=null;
        return pending;
    }
    boolean valid(Notice notice, long token, double progress, long now) {
        return notice!=null && notice==pending && notice.generation==token && now>=notice.createdAt
                && now-notice.createdAt<=8000 && ready(notice,token,progress);
    }
    /** Preparation only: does not replace pending, consume a stage, or advance standalone speech. */
    Notice anticipate(long token,double progress,List<RouteMatcher.Hit> hits,
                      java.util.function.Function<RouteMatcher.Kind,int[]> distances,long now,double velocity,Lead lead) {
        if(token!=generation || !Double.isFinite(progress) || !Double.isFinite(velocity) || velocity<.5)return null;
        Notice best=null;
        for(var hit:hits) {
            String key=key(hit);double remaining=hit.fromStartMeters()-progress;
            if(!focused(hit))continue;
            if(remaining<=100 || remaining>3000 || chimePassed.contains(key))continue;
            int[] stages=distances.apply(hit.camera().kind());int stage=completed(key)+1;
            if(stage>=stages.length || now<retryAfter.getOrDefault(key+":"+stage,0L))continue;
            if(remaining>stages[stage]+velocity*(lead.seconds(hit,stage,stages[stage])+8))continue;
            boolean recovery=compact.contains(key+":"+stage) || failures.containsKey(key+":"+stage) || remaining<stages[stage]-Math.max(5,velocity);
            boolean first=waitingFirst.contains(key) && completed(key)<0;
            Notice candidate=new Notice(hit,first?0:stage,generation,now,first?Mode.FIRST:recovery?Mode.RECOVERY:Mode.APPROACH,0,first||recovery?0:stages[stage]);
            if(best==null || hit.fromStartMeters()<best.hit.fromStartMeters())best=candidate;
        }
        return best;
    }
    boolean ready(Notice notice,long token,double progress) {
        if(notice==null || token!=generation || notice.generation!=token)return false;
        if(notice.mode!=Mode.PASSED && !focused(notice.hit))return false;
        String key=key(notice.hit);double remaining=notice.hit.fromStartMeters()-progress;
        return switch(notice.mode) {
            case APPROACH, FIRST, RECOVERY -> remaining>0 && !chimePassed.contains(key) && completed(key)<notice.stage;
            case COUNTDOWN -> remaining>0 && repeats.containsKey(key) && countdowns.getOrDefault(key,0)<notice.cycle;
            case CHIME -> {
                Chime last=chimes.get(key);
                yield remaining>0 && remaining<=100 && !chimePassed.contains(key)
                        && notice.cycle==(last==null?1:last.cycle+1) && (last==null || last.finishedAt>=0);
            }
            case PASSED -> passedWindow(notice.hit,progress) && passed.containsKey(key) && !passedConsumed.contains(key);
        };
    }
    static boolean freshPlayback(long age,double originalRemaining,double remaining,SpeedState spoken,SpeedState current) {
        return age>=0 && age<=12000 && remaining>0
                && Math.abs(originalRemaining-remaining)<=Math.max(50,Math.min(200,originalRemaining*.25))
                && spoken==current;
    }
    void consume(Notice notice) {consume(notice,previous);}
    void consume(Notice notice,double progress) {
        if(notice==null || notice.generation!=generation) return;
        String key=key(notice.hit);
        if(notice.mode==Mode.PASSED){passedConsumed.add(key);passed.remove(key);}
        else if(notice.mode==Mode.CHIME)chimes.put(key,new Chime(-1,progress,notice.cycle));
        else if(notice.mode==Mode.COUNTDOWN){countdowns.merge(key,notice.cycle,Math::max);repeats.remove(key);}
        else consumed.merge(key,notice.stage,Math::max);
        if(pending==notice)pending=null;
    }
    void finished(Notice notice,double progress,long now) {
        if(notice==null || notice.generation!=generation)return;
        if(notice.mode!=Mode.CHIME)consume(notice,progress);
        if(notice.mode==Mode.FIRST && focused(notice.hit))for(int i=1;i<focusWindows.length;i++)
            if(notice.hit.fromStartMeters()-progress<=focusWindows[i])missed.merge(key(notice.hit),i,Math::max);
        if(notice.mode==Mode.CHIME) {
            Chime current=chimes.get(key(notice.hit));
            if(notice.generation==generation && current!=null && current.cycle==notice.cycle)
                chimes.put(key(notice.hit),new Chime(now,Math.max(progress,current.progress),current.cycle));
            return;
        }
        if(notice.generation==generation && notice.stage==2 && notice.mode!=Mode.PASSED)
            repeats.put(key(notice.hit),new Repeat(now,notice.hit.fromStartMeters()-progress,notice.cycle));
    }
    void miss(Notice notice) {
        if(notice.generation!=generation)return;
        if(notice.mode==Mode.APPROACH || notice.mode==Mode.FIRST || notice.mode==Mode.RECOVERY)missed.merge(key(notice.hit),notice.stage,Math::max);
        else if(notice.mode==Mode.COUNTDOWN)countdowns.merge(key(notice.hit),notice.cycle,Math::max);
        if(pending==notice)pending=null;
    }
    void started(Notice notice,double progress) {
        // A short tone reserves its cadence slot; speech is completed only by FINISHED_AUDIO.
        if(notice.mode==Mode.CHIME)consume(notice,progress);
    }
    Notice compact(Notice notice) {
        if(notice==null || notice.generation!=generation || notice.mode!=Mode.APPROACH)return notice;
        compact.add(key(notice.hit)+":"+notice.stage);
        Notice replacement=new Notice(notice.hit,notice.stage,notice.generation,notice.createdAt,Mode.RECOVERY,notice.cycle,0);
        if(pending==notice)pending=replacement;
        return replacement;
    }
    boolean retry(Notice notice,long now) {
        if(notice==null || notice.generation!=generation)return false;
        if(notice.mode!=Mode.APPROACH && notice.mode!=Mode.FIRST && notice.mode!=Mode.RECOVERY)return false;
        if(completed(key(notice.hit))>=notice.stage || chimePassed.contains(key(notice.hit)))return false;
        String attempt=key(notice.hit)+":"+notice.stage;
        int count=failures.merge(attempt,1,Integer::sum);
        if(count>=3){miss(notice);return false;}
        retryAfter.put(attempt,now+1000);
        if(pending==notice)pending=null;
        return true;
    }
    private static String key(RouteMatcher.Hit hit){return hit.camera().id()+":"+Math.round(hit.fromStartMeters());}
}
