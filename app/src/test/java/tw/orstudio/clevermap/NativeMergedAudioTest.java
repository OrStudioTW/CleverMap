package tw.orstudio.clevermap;

import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class NativeMergedAudioTest {
    public enum Source{NETWORK}
    public interface Audio{boolean prepare();void play(Callback c);void stop();long duration();Source source();void volume(int n);}
    public interface Callback{void start(Audio a);void end(Audio a);}
    public static final class Clip implements Audio {
        Callback cb;boolean played,stopped;int volume,plays;long duration=1000;
        public boolean prepare(){return true;}
        public void play(Callback c){played=true;plays++;cb=c;c.start(this);}
        public void done(){cb.end(this);}
        public void stop(){stopped=true;if(cb!=null)cb.end(this);}
        public long duration(){return duration;}
        public Source source(){return Source.NETWORK;}
        public void volume(int n){volume=n;}
    }
    private NativeMergedAudio.Api api()throws Exception {
        return new NativeMergedAudio.Api(Audio.class,Callback.class,Audio.class.getMethod("prepare"),Audio.class.getMethod("play",Callback.class),
                Audio.class.getMethod("stop"),Audio.class.getMethod("duration"),Audio.class.getMethod("source"),Audio.class.getMethod("volume",int.class),
                Callback.class.getMethod("start",Audio.class),Callback.class.getMethod("end",Audio.class));
    }
    @Test public void alarmObserverFailureCannotBlockNativeQueueCompletion()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();var released=new AtomicInteger();var trace=new ArrayList<String>();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->{throw new IllegalStateException("observer");},trace::add,released::incrementAndGet);
        ((Audio)chain.audio()).play(events);nav.done();tail.done();tail.done();
        assertEquals(1,events.ends);assertEquals(1,released.get());assertEquals(2,trace.stream().filter(s->s.startsWith("MIXED_OBSERVER_FAILED")).count());
    }
    static final class Events implements Callback {
        int starts,ends;Audio started,ended;
        public void start(Audio a){starts++;started=a;}
        public void end(Audio a){ends++;ended=a;}
    }
    @Test public void alreadyAttachedVoiceCanFinishAfter100mAndReleaseForFollowingChime()throws Exception {
        var camera=new RouteMatcher.Camera("same",new RouteMatcher.Point(25,121),"道路","",60);var hit=new RouteMatcher.Hit(camera,1000,0);
        var voice=new AlertPolicy.Notice(hit,2,1,0,AlertPolicy.Mode.RECOVERY,0,0);var chime=new AlertPolicy.Notice(hit,2,1,1000,AlertPolicy.Mode.CHIME,1,0);
        var nav=new Clip();var tail=new Clip();var slot=new PreparedAudio<>("voice",null);slot.audio=tail;slot.claim();var events=new Events();
        var chain=new NativeMergedAudio(api(),nav,()->slot.audio,()->!slot.discarded,Runnable::run,(s,a)->slot.attempted=true,s->{},()->slot.release(false));
        ((Audio)chain.audio()).play(events);
        if(!slot.holdVoice(voice,chime,true))slot.discarded=true;
        assertFalse(nav.stopped);nav.done();assertTrue(tail.played);assertEquals(0,events.ends);
        tail.done();assertEquals(1,events.ends);assertTrue(slot.discarded);assertFalse(slot.inUse);
    }
    @Test public void guidanceThenAlarmShareExactlyOneNativeLifecycle()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();var alarm=new ArrayList<String>();var released=new AtomicInteger();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->alarm.add(s),s->{},released::incrementAndGet);
        Audio audio=(Audio)chain.audio();audio.play(events);assertTrue(nav.played);assertFalse(tail.played);assertEquals(1,events.starts);
        nav.done();assertTrue(tail.played);assertEquals(0,events.ends);assertEquals(List.of("STARTED"),alarm);
        tail.done();assertEquals(List.of("STARTED","FINISHED_AUDIO"),alarm);assertEquals(1,events.ends);assertSame(audio,events.started);assertSame(audio,events.ended);assertEquals(1,released.get());
    }
    @Test public void missingTailNeverHoldsUpOriginalGuidance()throws Exception {
        var nav=new Clip();var events=new Events();var chain=new NativeMergedAudio(api(),nav,()->null,()->true,Runnable::run,(s,a)->fail(),s->{},()->{});
        ((Audio)chain.audio()).play(events);nav.done();assertEquals(1,events.ends);
    }
    @Test public void staleOrMutedAlarmIsDroppedAfterCompleteNavigation()throws Exception {
        var nav=new Clip();var tail=new Clip();var valid=new AtomicBoolean(true);var events=new Events();
        var chain=new NativeMergedAudio(api(),nav,()->tail,valid::get,Runnable::run,(s,a)->fail(),s->{},()->{});
        ((Audio)chain.audio()).play(events);valid.set(false);nav.done();assertFalse(tail.played);assertFalse(nav.stopped);assertEquals(1,events.ends);
    }
    @Test public void priorityBeforeTailKeepsCompleteNavigationButSkipsAlarm()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->fail(),s->{},()->{});
        ((Audio)chain.audio()).play(events);chain.cancelTail();assertFalse(nav.stopped);assertEquals(0,events.ends);
        nav.done();assertFalse(tail.played);assertEquals(1,events.ends);
    }
    @Test public void priorityDuringTailStopsOnlyAlarmAndAdvancesQueueOnce()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();var alarm=new ArrayList<String>();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->alarm.add(s),s->{},()->{});
        ((Audio)chain.audio()).play(events);nav.done();chain.cancelTail();chain.cancelTail();
        assertTrue(tail.stopped);assertFalse(nav.stopped);assertEquals(List.of("STARTED","CANCELLED"),alarm);assertEquals(1,events.ends);
    }
    @Test public void nativeCancellationStopsPrefixAndNeverStartsTail()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->fail(),s->{},()->{});
        Audio audio=(Audio)chain.audio();audio.play(events);audio.stop();assertTrue(nav.stopped);assertFalse(tail.played);assertEquals(1,events.ends);
    }
    @Test public void repeatedPlayAndLateCallbacksDoNotDuplicateSpeechOrCompletion()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();var count=new AtomicInteger();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->count.incrementAndGet(),s->{},()->{});
        Audio audio=(Audio)chain.audio();audio.play(events);audio.play(events);nav.done();tail.done();tail.done();nav.done();
        assertEquals(1,events.starts);assertEquals(1,events.ends);assertEquals(2,count.get());
    }
    @Test public void nativePreparationSourceDurationAndVolumeAreRetained()throws Exception {
        var nav=new Clip();var tail=new Clip();var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->{},s->{},()->{});
        Audio audio=(Audio)chain.audio();assertTrue(audio.prepare());assertEquals(Source.NETWORK,audio.source());assertEquals(2000,audio.duration());
        audio.volume(3);audio.play(new Events());nav.done();assertEquals(3,nav.volume);assertEquals(3,tail.volume);
    }
    @Test public void passingOrModeChangeDuringTailStopsItWithoutRestartingNavigation()throws Exception {
        var nav=new Clip();var tail=new Clip();var valid=new AtomicBoolean(true);var events=new Events();var alarm=new ArrayList<String>();
        var chain=new NativeMergedAudio(api(),nav,()->tail,valid::get,Runnable::run,(s,a)->alarm.add(s),s->{},()->{});
        ((Audio)chain.audio()).play(events);nav.done();valid.set(false);chain.validateTail();
        assertTrue(tail.stopped);assertFalse(nav.stopped);assertEquals(List.of("STARTED","CANCELLED"),alarm);assertEquals(1,events.ends);
    }
    @Test public void duplicateNativeFinishWhileAlarmIsPlayingDoesNotRestartIt()throws Exception {
        var nav=new Clip();var tail=new Clip();var events=new Events();
        var chain=new NativeMergedAudio(api(),nav,()->tail,()->true,Runnable::run,(s,a)->{},s->{},()->{});
        ((Audio)chain.audio()).play(events);nav.cb.start(nav);nav.done();nav.done();
        assertEquals(1,tail.plays);assertEquals(1,events.starts);assertEquals(0,events.ends);tail.done();assertEquals(1,events.ends);
    }
}
