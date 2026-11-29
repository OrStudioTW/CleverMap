package tw.orstudio.clevermap;

import android.os.*;
import java.lang.ref.WeakReference;
import java.util.*;

/** Native queue admission owns the last decision; no Maps queue slot is overwritten by a notice. */
final class AlertEngine {
    private final RouteEngine route;
    private final Settings settings;
    private final NativeAlertHost host;
    private final ModuleEntry module;
    private final android.content.Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AlertPolicy policy=new AlertPolicy();
    private final SpeechTiming timing=new SpeechTiming();
    private final ApproachMotion motion=new ApproachMotion();
    private volatile WeakReference<Object> service=new WeakReference<>(null);
    private WeakReference<Object> speedState=new WeakReference<>(null);
    private final IdentityHashMap<Object,Ticket> submitted=new IdentityHashMap<>();
    private final IdentityHashMap<Object,Playback> owned=new IdentityHashMap<>();
    private final WeakHashMap<Object,Playback> callbacks=new WeakHashMap<>();
    private long sampledAt=-1;
    private Ticket inFlight;
    private Object pendingText;
    private java.util.concurrent.Future<?> pendingFuture;
    private boolean scheduled;
    private long retryAt,sequence;
    private final Set<Ticket> started=new HashSet<>();
    private final Set<Ticket> measured=new HashSet<>();
    private final Map<Ticket,Runnable> delayed=new HashMap<>();
    private final EnumMap<ProximityTone,Double> toneSeconds=new EnumMap<>(ProximityTone.class);
    private final Map<android.media.MediaPlayer,Object> chimeJobs=new WeakHashMap<>();
    private final Map<android.media.MediaPlayer,NativeMergedAudio> chimeChains=new WeakHashMap<>();
    private final Map<Object,Boolean> guidanceAudio=new WeakHashMap<>();
    private final Set<Ticket> terminal=Collections.newSetFromMap(new WeakHashMap<>());
    private String lastDecision="";
    private long decisionAt;
    private boolean debugEnabled;
    private long nativeSequence;
    private String lastRelease="";
    private List<RouteMatcher.Hit> sourceHits,announcementHits=List.of();
    private final java.util.concurrent.ExecutorService mixedWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,0,java.util.concurrent.TimeUnit.MILLISECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(1),r->{Thread t=new Thread(r,"CleverMap mixed preparation");t.setDaemon(true);return t;},new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
    private final Set<NativeMergedAudio> mixedChains=new HashSet<>();
    private PreparedAudio<Ticket> mixedSlot;
    private final Map<String,Integer> preparationFailures=new HashMap<>();
    private long preparationGeneration=Long.MIN_VALUE;
    private record Ticket(AlertPolicy.Notice notice,long createdAt,double remaining,String message,Locale locale,
                          float speed,AlertPolicy.SpeedState state,long sequence,ProximityTone tone) {}
    private record Playback(Ticket ticket,WeakReference<Object> job,WeakReference<Object> service) {}

    AlertEngine(RouteEngine route,Settings settings,NativeAlertHost host,ModuleEntry module,android.content.Context context) {
        this.route=route;this.settings=settings;this.host=host;this.module=module;this.context=context;
        host.speech.trace(value->module.debug(DebugFeature.SPEECH_RATE,value));
        if(host.chimes!=null)host.chimes.trace(value->module.debug(DebugFeature.CHIMES,value));
        host.diagnostic(value->module.debug(DebugFeature.VOICE,value));
    }
    private void configureSpeech(Object audio,String role){host.speech.configure(audio,settings.enabled()?settings.speechRate().rate:1,role);}
    private double audioSeconds(Object audio)throws ReflectiveOperationException{return host.speech.seconds(audio,((Number)host.audioDuration.invoke(audio)).longValue()/1000.0);}
    synchronized void observeService(Object value) {
        boolean changed=service.get()!=value;service=new WeakReference<>(value);if(changed)main.post(this::refresh);
    }
    void observeSoundService(Object manager) {
        try {
            Object known=service.get();
            if(known!=null && host.muteManager.get(known)==manager)return;
            Object value=host.soundService(manager);
            // A native sound read may hold its manager monitor. Never acquire the engine lock there.
            if(value!=null)main.post(()->{
                if(service.get()!=value){observeService(value);module.debug(DebugFeature.VOICE,"native-service acquired source=sound-listener");}
            });
        }catch(ReflectiveOperationException|RuntimeException error){module.report(DebugFeature.VOICE,"Native sound listener unavailable",error);}
    }
    void soundChanged(){main.post(this::refresh);}
    private String soundMode() {
        try{return host.sound(service.get());}catch(ReflectiveOperationException error){module.report("Native sound mode unavailable",error);return "UNKNOWN";}
    }
    synchronized Object observeNative(Object text,Object category,Object callback) {
        if((!settings.voiceDebug()&&!settings.debugging(DebugFeature.CHIMES)) || submitted.containsKey(text))return callback;
        long id=++nativeSequence;
        String kind=category instanceof Enum<?> value?value.name():"UNKNOWN";
        String prompt;try{prompt=host.prompt(text);}catch(ReflectiveOperationException error){prompt="UNKNOWN";}
        final String promptKind=prompt;
        DebugFeature feature="PREROLL_SOUND_ONLY".equals(promptKind)?DebugFeature.CHIMES:DebugFeature.VOICE;
        if(!settings.debugging(feature))return callback;
        module.debug(feature,"uptime="+SystemClock.elapsedRealtime()+" native="+id+" category="+kind+" SUBMITTED prompt="+promptKind);
        return host.observingCallback(callback,(status,audio)->module.debug(feature,"uptime="+SystemClock.elapsedRealtime()
                +" native="+id+" category="+kind+" "+status+" audio="+audio+" prompt="+promptKind));
    }
    synchronized void preview(android.content.Context context,ProximityTone tone) {
        if(host.chimes==null)return;
        host.chimes.preview(context,tone,()->{
            synchronized(this){
                Object target=service.get();
                try{return inFlight==null && owned.isEmpty() && (target==null || (boolean)host.idle.invoke(target));}
                catch(ReflectiveOperationException error){return false;}
            }
        });
    }
    synchronized void chimeFailed(android.media.MediaPlayer player) {
        NativeMergedAudio chain=chimeChains.remove(player);if(chain!=null)chain.cancelTail();
        Object job=chimeJobs.remove(player);
        if(job!=null)try{host.cancelJob.invoke(job);}catch(ReflectiveOperationException error){module.report("Own chime cancellation unavailable",error);}
        if(host.chimes!=null)host.chimes.cancelPreview();
    }
    synchronized void observeSpeed(Object owner) {
        try {
            Object state=host.speedOwner.get(owner);
            if(!host.rawSpeed.getDeclaringClass().isInstance(state)){sampledAt=-1;speedState.clear();return;}
            speedState=new WeakReference<>(state);sampledAt=SystemClock.elapsedRealtime();route.speedSample(host.rawSpeed.getFloat(state),sampledAt);
        } catch(ReflectiveOperationException error){sampledAt=-1;module.report("Native speed sample unavailable",error);}
    }
    private float speed() {
        try {Object state=speedState.get();return state==null?-1:host.rawSpeed.getFloat(state);}
        catch(ReflectiveOperationException error){return -1;}
    }
    private SpeechMode mode(){return settings.speechMode(soundMode());}
    private boolean active() {
        var state=route.snapshot();return settings.enabled() && settings.alerts() && mode().allows(soundMode())
                && state.active() && !state.pending() && !state.failed();
    }
    private boolean valid(Ticket ticket,long now) {
        return active() && policy.ready(ticket.notice,route.generation(),route.progress())
                && (ticket.tone==null || settings.chimes(ticket.notice.hit().camera().kind()) && settings.tone(ticket.notice.hit().camera().kind())==ticket.tone)
                && (ticket.notice.mode()!=AlertPolicy.Mode.PASSED || settings.sayPassed())
                && settings.alertDistances(ticket.notice.hit().camera().kind()).length>0;
    }
    private AlertPolicy.SpeedState state(RouteMatcher.Camera camera,long now) {
        return EnforcementSpeech.measuresSpeed(camera)
                ? AlertPolicy.speed(speed(),sampledAt,now,camera.limit()):AlertPolicy.SpeedState.UNKNOWN;
    }
    private String message(RouteMatcher.Hit hit,int stage,double target,AlertPolicy.Mode mode,Locale locale,long now) {
        if(mode==AlertPolicy.Mode.FIRST)target=firstDistance(hit.fromStartMeters()-route.progress());
        return locale==null?null:AlertMessage.staged(hit.camera(),target,speed(),sampledAt,now,locale,
                settings.saySpeed(),settings.sayState(),stage,mode,route.junction(hit));
    }
    private static double firstDistance(double remaining){return Math.max(10,Math.floor(remaining/10)*10);}
    private void event(Ticket ticket,String value) {
        diagnostic(ticket,value);
    }
    private void diagnostic(Ticket ticket,String value) {
        DebugFeature feature=ticket.tone!=null?DebugFeature.CHIMES:DebugFeature.VOICE;
        if(!settings.debugging(feature))return;
        long now=SystemClock.elapsedRealtime();
        module.debug(feature,"uptime="+now+" route="+route.generation()+" reminder="+ticket.sequence
                +" point="+Integer.toUnsignedString(Objects.hash(ticket.notice.hit().camera().id(),ticket.notice.hit().fromStartMeters()))
                +" site="+Integer.toUnsignedString(ticket.notice.hit().camera().id().hashCode())
                +" kind="+ticket.notice.hit().camera().kind()+" stage="+ticket.notice.stage()+" mode="+ticket.notice.mode()
                +" remaining="+Math.round(ticket.notice.hit().fromStartMeters()-route.progress())+" target="+Math.round(ticket.notice.target())
                +" ageMs="+(now-ticket.createdAt)+" speedMps="+speed()+" speedAgeMs="+(sampledAt<0?-1:now-sampledAt)
                +" state="+state(ticket.notice.hit().camera(),now)+" junction="+route.junction(ticket.notice.hit())+" "+value);
    }
    private void decision(AlertPolicy.Notice notice,String reason,long now) {
        DebugFeature feature=notice!=null&&notice.mode()==AlertPolicy.Mode.CHIME?DebugFeature.CHIMES:DebugFeature.VOICE;
        if(!settings.debugging(feature))return;
        String identity=route.generation()+":"+(notice==null?"none":Objects.hash(notice.hit().camera().id(),notice.hit().fromStartMeters())+":"+notice.stage()+":"+notice.mode())+":"+reason;
        if(!identity.equals(lastDecision) || now-decisionAt>=2000) {
            lastDecision=identity;decisionAt=now;
            module.debug(feature,"uptime="+now+" route="+route.generation()+" decision="+reason+" candidate="+identity
                    +(notice==null?"":" remaining="+Math.round(notice.hit().fromStartMeters()-route.progress())+" target="+Math.round(notice.target()))
                    +" ownJobs="+owned.size()+" submitted="+(inFlight!=null)+" retryInMs="+Math.max(0,retryAt-now)
                    +" speedMps="+speed()+" mode="+mode()+" nativeSound="+soundMode()+" active="+active()+" focus="+policy.focusTag());
        }
    }
    private void forget(Ticket ticket) {
        var jobs=new HashSet<Object>();for(var entry:owned.entrySet())if(entry.getValue().ticket==ticket)jobs.add(entry.getKey());
        chimeJobs.entrySet().removeIf(e->jobs.contains(e.getValue()));
        owned.entrySet().removeIf(e->e.getValue().ticket==ticket);
        callbacks.entrySet().removeIf(e->e.getValue().ticket==ticket);
        started.remove(ticket);
        measured.remove(ticket);
        Runnable wait=delayed.remove(ticket);if(wait!=null)main.removeCallbacks(wait);
    }
    private synchronized void voiceEvent(Ticket ticket,String status,String audio) {
        if(terminal.contains(ticket))return;
        event(ticket,status+" audio="+audio);
        if(status.equals("STARTED") && !audio.equals("NON_AUDIO")) {
            // Admission and synthesis are not evidence of playback.
            policy.started(ticket.notice,route.progress());started.add(ticket);
        } else {
            terminal.add(ticket);
            if(started.contains(ticket) && (status.equals("FINISHED_AUDIO") || ticket.tone!=null))
                policy.finished(ticket.notice,route.progress(),SystemClock.elapsedRealtime());
            if(!status.equals("FINISHED_AUDIO") && ticket.tone==null) {
                boolean retry=policy.retry(ticket.notice,SystemClock.elapsedRealtime());
                event(ticket,retry?"incomplete; recovery pending":"incomplete; retry budget exhausted or notice invalid");
            }
            if(status.equals("FINISHED_AUDIO"))event(ticket,"finished remaining="+Math.round(ticket.notice.hit().fromStartMeters()-route.progress())+" target="+Math.round(ticket.notice.target()));
            forget(ticket);
            if(inFlight==ticket) {submitted.remove(pendingText);inFlight=null;pendingText=null;pendingFuture=null;}
            boolean countdownNext=status.equals("FINISHED_AUDIO") && ticket.notice.stage()==2 && ticket.notice.mode()!=AlertPolicy.Mode.PASSED;
            retryAt=SystemClock.elapsedRealtime()+(status.equals("SUPPRESSED")?5000:countdownNext?150:1000);
            main.post(this::refresh);
        }
    }
    synchronized void refresh() {
        main.removeCallbacks(tick);scheduled=false;
        timing.playbackRate(settings.speechRate().rate);
        long now=SystemClock.elapsedRealtime();
        if(debugEnabled!=settings.voiceDebug()) {
            debugEnabled=settings.voiceDebug();lastDecision="";
            if(debugEnabled)module.voiceDebug("debug=ON nativeQueue=true; no coordinates or native speech content");
        }
        var snapshot=route.snapshot();
        if(sourceHits!=snapshot.hits()) {
            sourceHits=snapshot.hits();announcementHits=AlertSites.announcements(sourceHits);
            policy.passages(AlertSites.passageEnds(sourceHits,announcementHits));
            if(settings.voiceDebug())module.voiceDebug("uptime="+now+" route="+route.generation()
                    +" technologyCandidates="+sourceHits.stream().filter(h->h.camera().kind()==RouteMatcher.Kind.TECHNOLOGY).count()
                    +" technologyAnnouncements="+announcementHits.stream().filter(h->h.camera().kind()==RouteMatcher.Kind.TECHNOLOGY).count());
        }
        motion.update(route.generation(),active(),route.progress(),route.progressSampledAt(),now);
        Object target=service.get();
        try {
            Locale locale=target==null?null:host.locale(target);
            float velocity=speed();double moving=motion.velocity(SpeechTiming.velocity(velocity,sampledAt,now));
            AlertPolicy.Lead speechLead=(hit,stage,distance)->{
                        String phrase=locale==null?null:AlertMessage.timingText(hit.camera(),distance,velocity,sampledAt,now,locale,
                                settings.saySpeed(),settings.sayState(),stage,stage==3?AlertPolicy.Mode.COUNTDOWN:AlertPolicy.Mode.APPROACH,route.junction(hit));
                        return phrase==null?0:timing.lead(phrase,locale);
                    };
            var notice=policy.update(route.generation(),active(),route.progress(),announcementHits,settings::alertDistances,now,moving,
                    speechLead,true,settings.sayPassed(),settings::chimes,kind->toneSeconds.getOrDefault(settings.tone(kind),settings.tone(kind).seconds));
            String release=route.generation()+":"+policy.releaseTag();
            if(settings.voiceDebug() && !policy.releaseTag().isEmpty() && !release.equals(lastRelease)) {
                lastRelease=release;module.voiceDebug("uptime="+now+" route="+route.generation()+" queue-release "+policy.releaseTag());
            }
            if(notice!=null && SpeechTiming.compact(notice.hit().fromStartMeters()-route.progress(),moving))notice=policy.compact(notice);
            var preparationNotice=notice;
            if(preparationNotice==null && mode()==SpeechMode.MIXED && active())preparationNotice=policy.anticipate(route.generation(),route.progress(),announcementHits,settings::alertDistances,now,moving,speechLead);
            prepareMixed(preparationNotice,target,locale,now,moving,notice==null && preparationNotice!=null);
            for(var chain:new ArrayList<>(mixedChains)){if(!active())chain.cancelTail();else chain.validateTail();}
            for(var entry:new ArrayList<>(owned.entrySet())) {
                Object job=entry.getKey();
                Object original=entry.getValue().service.get();Ticket ticket=entry.getValue().ticket;
                if(original==null || host.current.get(original)!=job && host.pending.get(original)!=job) {
                    if(!terminal.contains(ticket)){event(ticket,"ownership lost; incomplete");policy.retry(ticket.notice,now);terminal.add(ticket);}
                    forget(ticket);continue;
                }
                // Only our own job is cancelled. Native current/pending guidance is never cleared.
                boolean outside=ticket.notice.mode()==AlertPolicy.Mode.PASSED
                        ? !settings.sayPassed() || !policy.passedWindow(ticket.notice.hit(),route.progress())
                        : ticket.notice.hit().fromStartMeters()<=route.progress();
                if(!active() || ticket.notice.generation()!=route.generation()
                        || ticket.tone!=null && (!settings.chimes(ticket.notice.hit().camera().kind()) || ticket.tone!=settings.tone(ticket.notice.hit().camera().kind()))
                        || settings.alertDistances(ticket.notice.hit().camera().kind()).length==0 || outside) {
                    event(ticket,"cancel reason=route/settings/point-invalid");host.cancelJob.invoke(job);
                }
            }
            if(inFlight!=null && pendingFuture!=null && pendingFuture.isDone()) {
                // A native mute/routing policy may suppress the job before its Callable exists.
                if(submitted.containsKey(pendingText)) {
                    event(inFlight,"not admitted; retry after native policy");policy.retry(inFlight.notice,now);terminal.add(inFlight);
                }
                submitted.remove(pendingText);inFlight=null;pendingText=null;pendingFuture=null;
                retryAt=Math.max(retryAt,now+1000);
            }
            String blocked=!mode().allows(soundMode())?"mode-disabled-by-native-sound":notice==null?"no-candidate":!policy.valid(notice,route.generation(),route.progress(),now)?"candidate-invalid"
                    :now<retryAt?"retry-cooldown":target==null?"native-service-unavailable":inFlight!=null?"synthesis-pending"
                    :!owned.isEmpty()?"own-audio-active":host.chimes!=null && host.chimes.busy()?"preview-active"
                    :!(boolean)host.idle.invoke(target)?"native-guidance-busy":null;
            if(blocked==null) {
                double next=route.firstStepDistance()-route.progress();
                boolean chime=notice.mode()==AlertPolicy.Mode.CHIME;
                double remaining=notice.hit().fromStartMeters()-route.progress();
                String message=chime?"":message(notice.hit(),notice.stage(),notice.target(),notice.mode(),locale,now);
                if(message!=null && notice.mode()==AlertPolicy.Mode.RECOVERY && moving>=.5
                        && remaining/moving<timing.lead(message,locale)+1)
                    message=AlertMessage.recovery(notice.hit().camera(),velocity,sampledAt,now,locale,true,route.junction(notice.hit()));
                double seconds=chime?toneSeconds.getOrDefault(settings.tone(notice.hit().camera().kind()),settings.tone(notice.hit().camera().kind()).seconds):message==null?0:timing.lead(message,locale);
                // Estimate this actual phrase's occupancy, not a blanket fifteen seconds of silence.
                if(mode().routeSpeechMuted(soundMode()) || Double.isFinite(next) && next>Math.max(chime?10:25,moving*(seconds+1.5))) {
                    ProximityTone tone=chime?settings.tone(notice.hit().camera().kind()):null;
                    if(message!=null && (!chime || SpeechTiming.velocity(velocity,sampledAt,now)>=.5)) {
                        Object text=chime?host.chime(context,tone):host.text(message);
                        Ticket ticket=new Ticket(notice,now,notice.hit().fromStartMeters()-route.progress(),message,chime?Locale.ROOT:locale,
                                velocity,chime?AlertPolicy.SpeedState.UNKNOWN:state(notice.hit().camera(),now),++sequence,tone);
                        submitted.put(text,ticket);inFlight=ticket;pendingText=text;
                        event(ticket,"submit locale="+ticket.locale.toLanguageTag()+" remaining="+Math.round(ticket.remaining)+" moving="+Math.round(moving*10)/10.0+(tone==null?"":" tone="+tone.code()));
                        var future=(java.util.concurrent.Future<?>)host.submit(target,text,host.callback((status,audio)->voiceEvent(ticket,status,audio)));
                        if(inFlight==ticket)pendingFuture=future;
                    } else blocked="locale-or-speed-unavailable";
                } else blocked="imminent-maneuver-or-unknown";
            }
            decision(notice,blocked==null?"submitted":blocked,now);
        } catch(ReflectiveOperationException|RuntimeException error) {
            // Keep ownership if a submission's outcome is uncertain; its late Callable must still be rejected.
            module.report("Native reminder submission unavailable",error);
        }
        if(active() && !scheduled){scheduled=true;main.postDelayed(tick,route.reminderPollMillis());}
        else if(!active()){sampledAt=-1;}
    }
    private final Runnable tick=()->{synchronized(this){scheduled=false;}refresh();};

    /** Runs inside Maps' existing SequentialExecutor Callable, immediately before admission. */
    synchronized boolean admit(Object caller)throws ReflectiveOperationException {
        if(host.chimes!=null)host.chimes.cancelPreview();
        Object target=host.callerService.get(caller),job=host.callerJob.get(caller),text=host.jobText.get(job);
        observeService(target);
        Ticket ticket=submitted.remove(text);
        if(ticket==null) {
            boolean yield=true;
            if(host.guidance(job))try {yield=!appendBefore(target,job,2);}
            catch(ReflectiveOperationException ignored){/* Unknown timing keeps native guidance first. */}
            if(yield)for(var chain:new ArrayList<>(mixedChains))chain.cancelTail();
            // Cancel our current phrase through the normal job API; Maps retains its own next prompt.
            Object current=host.current.get(target);
            boolean silentGuidance=mode().routeSpeechMuted(soundMode()) && host.guidance(job);
            if(owned.containsKey(current) && !silentGuidance)try{event(owned.get(current).ticket,"native guidance priority; cancel own job");host.cancelJob.invoke(current);}
            catch(ReflectiveOperationException error){module.report("Own reminder cancellation unavailable",error);}
            else if(owned.containsKey(current))event(owned.get(current).ticket,"native silent guidance queued; keep current alarm");
            return true;
        }
        if(inFlight==ticket){inFlight=null;pendingText=null;pendingFuture=null;}
        long now=SystemClock.elapsedRealtime();
        try {
            if(!valid(ticket,now) || now-ticket.createdAt>2000
                    || ticket.tone==null && ticket.notice.mode()!=AlertPolicy.Mode.PASSED && ticket.state!=state(ticket.notice.hit().camera(),now)
                    || !(boolean)host.idle.invoke(target)) {
                event(ticket,"admission deferred valid="+valid(ticket,now)+" ageMs="+(now-ticket.createdAt)+" idle="+host.idle.invoke(target));retryAt=now+1000;return false;
            }
        }catch(ReflectiveOperationException|RuntimeException error){module.report("Own reminder admission rejected",error);return false;}
        Object callback=host.jobCallback.get(job);
        if(!host.finishAudio.getDeclaringClass().isInstance(callback))return false;
        Playback playback=new Playback(ticket,new WeakReference<>(job),new WeakReference<>(target));
        owned.put(job,playback);callbacks.put(callback,playback);
        event(ticket,"admitted");
        return true;
    }

    private void closeMixed(PreparedAudio<Ticket> slot) {
        slot.discarded=true;
        if(slot.inUse)return;
        Object audio=slot.audio;slot.audio=null;if(audio!=null)try{host.stopAudio.invoke(audio);}catch(ReflectiveOperationException ignored){}
    }
    private void prepareMixed(AlertPolicy.Notice notice,Object target,Locale locale,long now,double moving,boolean anticipated)throws ReflectiveOperationException {
        if(preparationGeneration!=route.generation()){preparationGeneration=route.generation();preparationFailures.clear();}
        if(mode()!=SpeechMode.MIXED || !active() || target==null || locale==null || notice!=null && notice.mode()==AlertPolicy.Mode.PASSED) {
            if(mixedSlot!=null){closeMixed(mixedSlot);mixedSlot=null;}return;
        }
        // The native prefix still owns this voice. Crossing100m may schedule a chime,
        // but must not discard a valid attached tail before its own fit/priority check.
        if(mixedSlot!=null && mixedSlot.ticket.tone==null && mixedSlot.holdVoice(mixedSlot.ticket.notice,notice,valid(mixedSlot.ticket,now)))return;
        if(notice==null){if(mixedSlot!=null){closeMixed(mixedSlot);mixedSlot=null;}return;}
        boolean chime=notice.mode()==AlertPolicy.Mode.CHIME;
        double remaining=notice.hit().fromStartMeters()-route.progress();
        if(mixedSlot!=null && notice.mode()==AlertPolicy.Mode.FIRST && mixedSlot.ticket.notice.mode()==notice.mode()
                && mixedSlot.ticket.notice.hit().equals(notice.hit()) && valid(mixedSlot.ticket,now)
                && mixedSlot.ticket.state==state(notice.hit().camera(),now) && Math.abs(mixedSlot.ticket.remaining-remaining)<=50)return;
        double spokenDistance=notice.mode()==AlertPolicy.Mode.FIRST?firstDistance(remaining):notice.target();
        String message=chime?"":AlertMessage.mixed(notice.hit().camera(),notice.stage(),notice.mode(),spokenDistance,speed(),sampledAt,now,locale,
                settings.saySpeed(),settings.sayState(),SpeechTiming.compact(remaining,moving),route.junction(notice.hit()));
        if(message==null){if(mixedSlot!=null){closeMixed(mixedSlot);mixedSlot=null;}return;}
        ProximityTone tone=chime?settings.tone(notice.hit().camera().kind()):null;
        if(mixedSlot!=null) {
            Ticket old=mixedSlot.ticket;
            if(old.notice.generation()==notice.generation() && old.notice.hit().equals(notice.hit()) && old.notice.stage()==notice.stage()
                    && old.notice.cycle()==notice.cycle() && old.message.equals(message) && old.tone==tone && !mixedSlot.discarded)return;
            closeMixed(mixedSlot);
        }
        String preparationKey=notice.hit().camera().id()+":"+Math.round(notice.hit().fromStartMeters())+":"+notice.stage()+":"+notice.cycle();
        if(preparationFailures.getOrDefault(preparationKey,0)>=2){mixedSlot=null;return;}
        Object text=chime?null:host.text(message);
        Ticket ticket=new Ticket(notice,now,remaining,message,locale,speed(),chime?AlertPolicy.SpeedState.UNKNOWN:state(notice.hit().camera(),now),++sequence,tone);
        PreparedAudio<Ticket> slot=new PreparedAudio<>(ticket,text);mixedSlot=slot;event(ticket,"MIXED_PREFETCH anticipation="+anticipated);
        mixedWorker.execute(()->{
            Object audio=null;
            try {
                if(chime)audio=host.chimes.create(context,tone);
                else {
                    host.prefetch(target,text);
                    long deadline=SystemClock.elapsedRealtime()+6000;
                    while(!slot.discarded && SystemClock.elapsedRealtime()<deadline) {
                        audio=host.cached(target,text);if(audio!=null)break;Thread.sleep(150);
                    }
                }
                if(audio!=null && !(boolean)host.chainApi.prepare().invoke(audio)) {host.stopAudio.invoke(audio);audio=null;}
                Object prepared=audio;
                main.post(()->{
                    synchronized(this) {
                        if(prepared==null){event(ticket,"MIXED_PREFETCH_UNAVAILABLE; independent gap reminder retained");if(!slot.discarded && preparationGeneration==ticket.notice.generation())preparationFailures.merge(preparationKey,1,Integer::sum);closeMixed(slot);if(mixedSlot==slot)mixedSlot=null;return;}
                        if(slot.discarded){try{host.stopAudio.invoke(prepared);}catch(ReflectiveOperationException ignored){}return;}
                        try {if(chime){host.chimes.configure(prepared);toneSeconds.put(tone,ShortChime.seconds(((Number)host.audioDuration.invoke(prepared)).longValue()));}}
                        catch(ReflectiveOperationException|RuntimeException failure){try{host.stopAudio.invoke(prepared);}catch(ReflectiveOperationException ignored){}closeMixed(slot);if(mixedSlot==slot)mixedSlot=null;preparationFailures.merge(preparationKey,1,Integer::sum);module.report("Mixed chime preparation unavailable",failure);return;}
                        if(!chime)configureSpeech(prepared,"ALARM");
                        slot.audio=prepared;event(ticket,"MIXED_PREFETCH_READY");
                    }
                });
            } catch(ReflectiveOperationException|RuntimeException|InterruptedException error) {
                if(audio!=null)try{host.stopAudio.invoke(audio);}catch(ReflectiveOperationException ignored){}
                module.report("Mixed audio preparation unavailable",error);
                main.post(()->{synchronized(this){if(!slot.discarded && preparationGeneration==ticket.notice.generation())preparationFailures.merge(preparationKey,1,Integer::sum);closeMixed(slot);if(mixedSlot==slot)mixedSlot=null;}});
            }
        });
    }
    synchronized Object combineReady(Object job,Object original)throws ReflectiveOperationException {
        if(host.guidance(job)){guidanceAudio.put(original,true);configureSpeech(original,"GUIDANCE");}
        PreparedAudio<Ticket> slot=mixedSlot;Object target=service.get();
        Object source=host.audioSource.invoke(original);String audioSource=source instanceof Enum<?> kind?kind.name():"UNKNOWN";
        if(slot==null || slot.audio==null || slot.discarded || slot.inUse || !mode().combines(soundMode(),audioSource) || !active()
                || !host.guidance(job) || owned.containsKey(job))return original;
        Ticket ticket=slot.ticket;
        long now=SystemClock.elapsedRealtime();double remaining=ticket.notice.hit().fromStartMeters()-route.progress();
        double velocity=motion.velocity(SpeechTiming.velocity(speed(),sampledAt,now));
        double prefixSeconds=audioSeconds(original),tailSeconds=audioSeconds(slot.audio);
        if(!SpeechTiming.combineWindow(remaining,ticket.notice.target(),velocity,prefixSeconds,tailSeconds)) {
            event(ticket,"MIXED_WINDOW_DEFERRED prefixMs="+Math.round(prefixSeconds*1000)+" tailMs="+Math.round(tailSeconds*1000));return original;
        }
        if(!slot.claim())return original;
        var holder=new NativeMergedAudio[1];
        NativeMergedAudio chain=new NativeMergedAudio(host.chainApi,original,()->slot.audio,
                ()->{synchronized(this){return mixedValid(slot,target,job);}},
                action->{if(Looper.myLooper()==Looper.getMainLooper())action.run();else main.post(action);},
                (status,audio)->{synchronized(this){slot.attempted=true;voiceEvent(ticket,status,audio);}},
                message->{synchronized(this){event(ticket,message);}},
                ()->{synchronized(this){
                    mixedChains.remove(holder[0]);chimeChains.values().removeIf(c->c==holder[0]);
                    if(!slot.release(valid(ticket,SystemClock.elapsedRealtime()))){closeMixed(slot);if(mixedSlot==slot)mixedSlot=null;}
                    else event(ticket,"MIXED_RETAINED_FOR_NEXT_GUIDANCE");
                    main.post(this::refresh);
                }});
        if(ticket.tone!=null && slot.audio!=null)try{chimeChains.put(host.chimes.media(slot.audio),chain);}catch(ReflectiveOperationException error){module.report("Mixed chime ownership unavailable",error);}
        holder[0]=chain;mixedChains.add(chain);event(ticket,"MIXED_ATTACHED_TO_NATIVE_GUIDANCE");
        return chain.audio();
    }
    private boolean appendBefore(Object target,Object next,double seconds)throws ReflectiveOperationException {
        if(!host.guidance(next))return false;
        double distance=route.firstStepDistance()-route.progress();
        double velocity=motion.velocity(SpeechTiming.velocity(speed(),sampledAt,SystemClock.elapsedRealtime()));
        double time=velocity>=.5?distance/velocity:distance>25?Double.MAX_VALUE:0;
        return GuidancePolicy.mayAppend(host.jobPrompt(next),time,seconds);
    }
    private boolean mixedValid(PreparedAudio<Ticket> slot,Object target,Object job) {
        Ticket ticket=slot.ticket;Object audio=slot.audio;
        try {
            long now=SystemClock.elapsedRealtime();double remaining=ticket.notice.hit().fromStartMeters()-route.progress();
            double seconds=audio==null?0:audioSeconds(audio);
            if(ticket.tone!=null)seconds=ShortChime.seconds(Math.round(seconds*1000));
            double velocity=motion.velocity(SpeechTiming.velocity(speed(),sampledAt,now));
            double chimeReserve=ticket.tone==null && remaining<=100 && settings.chimes(ticket.notice.hit().camera().kind())
                    ?toneSeconds.getOrDefault(settings.tone(ticket.notice.hit().camera().kind()),settings.tone(ticket.notice.hit().camera().kind()).seconds):0;
            boolean enabled=active() && ticket.notice.generation()==route.generation() && (started.contains(ticket)||policy.ready(ticket.notice,route.generation(),route.progress()))
                    && remaining>0 && settings.alertDistances(ticket.notice.hit().camera().kind()).length>0
                    && (ticket.tone==null || settings.chimes(ticket.notice.hit().camera().kind()) && settings.tone(ticket.notice.hit().camera().kind())==ticket.tone);
            boolean ready=!slot.discarded && mode()==SpeechMode.MIXED && "UNMUTED".equals(soundMode()) && enabled
                    && target!=null && host.current.get(target)==job && (host.pending.get(target)==null || appendBefore(target,host.pending.get(target),seconds))
                    && !((java.util.concurrent.atomic.AtomicBoolean)host.jobCancelled.get(job)).get()
                    && (ticket.tone!=null || ticket.state==state(ticket.notice.hit().camera(),now))
                    && (started.contains(ticket) || SpeechTiming.mixedFits(remaining,velocity,seconds,chimeReserve));
            // A native prefix can finish after a spoken stage distance has expired.
            // Reject that tail and recover compactly instead of reading a stale number.
            if(ready && ticket.tone==null && !started.contains(ticket) && ticket.notice.mode()==AlertPolicy.Mode.APPROACH
                    && (ticket.notice.stage()>0 || !route.junction(ticket.notice.hit()))
                    && (ticket.notice.hit().camera().kind()==RouteMatcher.Kind.SPEED || ticket.notice.hit().camera().kind()==RouteMatcher.Kind.TECHNOLOGY)
                    && !SpeechTiming.fits(remaining,ticket.notice.target(),velocity,seconds))ready=false;
            if(ready && !started.contains(ticket) && ticket.notice.mode()==AlertPolicy.Mode.FIRST && !route.junction(ticket.notice.hit())
                    && Math.abs(ticket.remaining-remaining)>50)ready=false;
            if(!ready)event(ticket,"MIXED_TAIL_INVALID; preserve complete native guidance");
            return ready;
        }catch(ReflectiveOperationException error){module.report("Mixed playback validation unavailable",error);return false;}
    }
    /** Native text audio's real play entry, after asynchronous synthesis. Called on the host UI executor. */
    synchronized boolean beforeReady(Object audio,Object callback)throws ReflectiveOperationException {return beforePlay(audio,callback,true);}
    synchronized boolean beforePlay(Object audio,Object callback)throws ReflectiveOperationException {return beforePlay(audio,callback,false);}
    private boolean pendingClear(Object target)throws ReflectiveOperationException {
        Object next=host.pending.get(target);
        return next==null || mode().routeSpeechMuted(soundMode()) && host.guidance(next);
    }
    private boolean beforePlay(Object audio,Object callback,boolean preparing)throws ReflectiveOperationException {
        Playback playback=callbacks.get(callback);
        if(playback==null) {
            if(guidanceAudio.containsKey(audio))configureSpeech(audio,"GUIDANCE");
            else if(mixedSlot!=null && mixedSlot.audio==audio && mixedSlot.ticket.tone==null)configureSpeech(audio,"ALARM");
        }
        if(playback!=null) {
            Ticket ticket=playback.ticket;Object job=playback.job.get();
            long now=SystemClock.elapsedRealtime();Object target=playback.service.get();
            double remaining=ticket.notice.hit().fromStartMeters()-route.progress();
            boolean passed=ticket.notice.mode()==AlertPolicy.Mode.PASSED;
            boolean chime=ticket.tone!=null;
            boolean speaksSpeed=ticket.notice.hit().camera().kind()==RouteMatcher.Kind.SECTION
                    && !chime && !passed && ticket.notice.mode()!=AlertPolicy.Mode.COUNTDOWN && ticket.notice.mode()!=AlertPolicy.Mode.RECOVERY
                    && (ticket.notice.stage()==0?ticket.notice.hit().camera().kind()!=RouteMatcher.Kind.SPEED && settings.saySpeed():ticket.state==AlertPolicy.SpeedState.OVER);
            boolean freshSpeed=!speaksSpeed || !EnforcementSpeech.measuresSpeed(ticket.notice.hit().camera())
                    || ticket.speed<0 && speed()<0 || ticket.speed>=0 && speed()>=0
                    && now-sampledAt<=3000 && Math.abs(ticket.speed-speed())<=2;
            boolean valid=active() && ticket.notice.generation()==route.generation()
                    && (started.contains(ticket) || policy.ready(ticket.notice,route.generation(),route.progress()))
                    && now-ticket.createdAt<=30000 && (passed?settings.sayPassed() && now-ticket.notice.createdAt()<=8000 && policy.passedWindow(ticket.notice.hit(),route.progress())
                        : remaining>0 && (started.contains(ticket) || ticket.notice.mode()==AlertPolicy.Mode.RECOVERY || remaining>=ticket.notice.target()-Math.max(5,Math.max(0,speed())))
                          && (chime || ticket.state==state(ticket.notice.hit().camera(),now))) && freshSpeed
                    && (!chime || settings.chimes(ticket.notice.hit().camera().kind()) && ticket.tone==settings.tone(ticket.notice.hit().camera().kind()) && now-ticket.createdAt<=1500
                        && remaining<=100 && SpeechTiming.velocity(speed(),sampledAt,now)>=.5)
                    && settings.alertDistances(ticket.notice.hit().camera().kind()).length>0
                    && target!=null && job!=null && host.current.get(target)==job && pendingClear(target)
                    && !((java.util.concurrent.atomic.AtomicBoolean)host.jobCancelled.get(job)).get();
            if(valid && !chime)configureSpeech(audio,"ALARM");
            double duration=((Number)host.audioDuration.invoke(audio)).longValue()/1000.0;
            double moving=motion.velocity(SpeechTiming.velocity(speed(),sampledAt,now));
            double seconds=chime?(duration>0?ShortChime.seconds(Math.round(duration*1000)):toneSeconds.getOrDefault(ticket.tone,ticket.tone.seconds))
                    :duration>0?host.speech.seconds(audio,duration):timing.duration(ticket.message,ticket.locale);
            if(chime && duration>0)toneSeconds.put(ticket.tone,seconds);
            if(valid && chime && !started.contains(ticket) && !ProximityTone.fits(remaining,moving,seconds))valid=false;
            boolean recovery=ticket.notice.mode()==AlertPolicy.Mode.RECOVERY || ticket.notice.mode()==AlertPolicy.Mode.FIRST;
            if(valid && !started.contains(ticket) && ticket.notice.mode()==AlertPolicy.Mode.FIRST && !route.junction(ticket.notice.hit())
                    && Math.abs(ticket.remaining-remaining)>50)valid=false;
            if(valid && !chime && !preparing && !passed && !started.contains(ticket)
                    && (recovery?moving>=.5 && remaining/moving<seconds+.5:!SpeechTiming.fits(remaining,ticket.notice.target(),moving,seconds))) {
                event(ticket,"deadline missed; recover with fresh compact notice moving="+Math.round(moving*10)/10.0+" durationMs="+Math.round(seconds*1000));valid=false;
            }
            if(valid){
                if(chime && !preparing) {
                    try {
                        if(host.chimes==null)throw new NoSuchMethodException("Native shortened chimes unavailable");
                        seconds=host.chimes.configure(audio);
                        chimeJobs.put(host.chimes.media(audio),job);
                        event(ticket,"shortened durationMs="+Math.round(seconds*1000));
                    }catch(ReflectiveOperationException|RuntimeException failure) {
                        module.report("Own chime preparation unavailable",failure);host.cancelJob.invoke(job);return false;
                    }
                }
                if(!chime && duration>0 && measured.add(ticket))timing.prepared(ticket.message,ticket.locale,duration,now-ticket.createdAt);
                if(!chime && !preparing && !passed && !recovery && !started.contains(ticket)) {
                    // Native playback begins asynchronously; compensate its observed startup latency.
                    long wait=Math.max(0,SpeechTiming.waitMillis(remaining,ticket.notice.target(),moving,seconds)-250);
                    if(wait>100) {
                        if(!delayed.containsKey(ticket)) {
                            Runnable resume=()->{
                                synchronized(this){
                                    delayed.remove(ticket);
                                    if(callbacks.get(callback)!=playback || !active())return;
                                    try {host.playAudio.invoke(audio,callback);}
                                    catch(ReflectiveOperationException error){module.report("Own timed audio unavailable",error);}
                                }
                            };
                            delayed.put(ticket,resume);main.postDelayed(resume,Math.min(wait,1000));
                            event(ticket,"timing wait="+wait+" durationMs="+Math.round(seconds*1000)+" rawMs="+Math.round(duration*1000)+" target="+Math.round(ticket.notice.target()));
                        }
                        return false;
                    }
                }
                event(ticket,preparing?"ready":"play allowed");return true;
            }
            event(ticket,"play deferred; preserve native guidance active="+active()+" generation="+(ticket.notice.generation()==route.generation())
                    +" ready="+policy.ready(ticket.notice,route.generation(),route.progress())+" freshSpeed="+freshSpeed
                    +" sameState="+(ticket.state==state(ticket.notice.hit().camera(),now))+" durationMs="+Math.round(seconds*1000)
                    +" current="+(target!=null && host.current.get(target)==job)+" pending="+(target!=null && host.pending.get(target)!=null)
                    +" cancelled="+(job!=null && ((java.util.concurrent.atomic.AtomicBoolean)host.jobCancelled.get(job)).get()));retryAt=now+1000;
            // Complete exactly this unplayed audio through Maps' normal CANCELLED callback, preserving queue advancement.
            if(job!=null)((java.util.concurrent.atomic.AtomicBoolean)host.jobCancelled.get(job)).set(true);
            try {host.stopAudio.invoke(audio);}
            finally {if(target!=null && job!=null && host.current.get(target)==job)host.finishAudio.invoke(callback,audio);}
            return false;
        }
        return true;
    }
}
