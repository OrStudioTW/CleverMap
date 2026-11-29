package tw.orstudio.clevermap;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;

/** Uses Maps' own raw-resource factory, prepared audio and completion/release lifecycle. */
final class NativeChimeAudio {
    private final Method raw,prepare,play,stop,callbackStart,callbackEnd;
    private final List<Method> players;
    private final Constructor<?> factory;
    private final Object volume;
    private final Class<?> callback;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(1),
            r->{Thread t=new Thread(r,"CleverMap chime preview");t.setDaemon(true);return t;},new ThreadPoolExecutor.DiscardOldestPolicy());
    private record Rate(float value,WeakReference<Object> audio){}
    private final Map<MediaPlayer,Rate> rates=Collections.synchronizedMap(new WeakHashMap<>());
    private final ScheduledExecutorService cap=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"CleverMap chime cap");t.setDaemon(true);return t;});
    private java.util.function.Consumer<String> trace=value->{};
    void trace(java.util.function.Consumer<String> value){trace=value;}
    private long sequence;
    private volatile Preview preview;
    private static final class Preview {
        final long id;final ProximityTone tone;final WeakReference<Activity> activity;
        Object audio;long started;boolean closed;
        Preview(long id,ProximityTone tone,Activity activity){this.id=id;this.tone=tone;this.activity=new WeakReference<>(activity);}
    }
    NativeChimeAudio(Host host)throws ReflectiveOperationException {
        Class<?> prepared=host.cls("bnau"),factoryType=host.cls("bmzh"),factoryInterface=host.cls("bmze"),level=host.cls("bnbj");
        Class<?> chimeCallback=host.cls("bnas");callback=chimeCallback;
        players=host.symbols.mediaPlayers(host.loader);
        raw=host.method(factoryInterface,"b",prepared,android.content.res.Resources.class,int.class,level);
        prepare=host.method(prepared,"f",boolean.class);play=host.method(prepared,"d",void.class,chimeCallback);stop=host.method(prepared,"l",void.class);
        callbackStart=host.method(chimeCallback,"b",void.class,prepared);callbackEnd=host.method(chimeCallback,"a",void.class,prepared);
        factory=factoryType.getConstructor(Executor.class);
        volume=Arrays.stream(level.getEnumConstants()).filter(v->((Enum<?>)v).name().equals("NORMAL")).findFirst().orElseThrow(()->new NoSuchFieldException("Native normal chime volume"));
    }
    MediaPlayer media(Object audio)throws ReflectiveOperationException {
        Method player=players.stream().filter(m->m.getDeclaringClass().isInstance(audio)).findFirst().orElseThrow(()->new NoSuchMethodException("Native raw chime is not a media alert"));
        MediaPlayer media=(MediaPlayer)player.invoke(audio);
        if(media==null)throw new IllegalStateException("Native chime player released");
        return media;
    }
    Object create(android.content.Context context,ProximityTone tone)throws ReflectiveOperationException {
        Object value=factory.newInstance((Executor)command->main.post(command));
        int resource=NativeUi.resource(context,"raw",tone.resource);
        if(resource==0)throw new NoSuchFieldException("Native tone resource missing");
        return raw.invoke(value,context.getResources(),resource,volume);
    }
    double configure(Object audio)throws ReflectiveOperationException {
        MediaPlayer media=media(audio);
        long duration=media.getDuration();float rate=ShortChime.rate(duration);
        rates.put(media,new Rate(rate,new WeakReference<>(audio)));
        return ShortChime.seconds(duration);
    }
    /** Called only at MediaPlayer.start(), after Maps has emitted its normal started callback.
     * A nonzero PlaybackParams speed starts a prepared MediaPlayer, so do not start it twice. */
    boolean start(MediaPlayer media) {
        Rate selected=rates.remove(media);if(selected==null)return false;
        float rate=selected.value;Object audio=selected.audio.get();
        if(audio==null)throw new IllegalStateException("Owned native chime expired");
        media.setPlaybackParams(new PlaybackParams().allowDefaults().setAudioFallbackMode(PlaybackParams.AUDIO_FALLBACK_MODE_FAIL).setPitch(1).setSpeed(rate));
        if(Math.abs(media.getPlaybackParams().getSpeed()-rate)>.001f){media.pause();throw new IllegalStateException("Native chime speed rejected");}
        trace.accept("Native shortened audio durationMs="+media.getDuration()+" rate="+rate+" effectiveMs="+Math.round(media.getDuration()/rate));
        long began=SystemClock.elapsedRealtime();
        // A real device may drain audio much later than duration / rate. Enforce the audible
        // window on a separate timer, so a busy settings UI cannot extend a chime.
        cap.schedule(()->{
            try {
                if(!media.isPlaying())return;
                media.setVolume(0,0);media.pause();
                trace.accept("Native chime capped elapsedMs="+(SystemClock.elapsedRealtime()-began));
            }catch(RuntimeException released){return;}
            main.post(()->{
                try{if(media(audio)==media)stop.invoke(audio);}
                catch(ReflectiveOperationException|RuntimeException released){/* Native cancellation/completion already released it. */}
            });
        },450,TimeUnit.MILLISECONDS);
        return true;
    }
    boolean busy(){return preview!=null;}
    void cancelPreview() {
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(this::cancelPreview);return;}
        ++sequence;Preview old=preview;preview=null;if(old!=null)close(old,"cancelled");
    }
    private void close(Preview value,String reason) {
        if(value.closed)return;value.closed=true;
        if(preview==value)preview=null;
        if(value.audio!=null)try{Object audio=value.audio;value.audio=null;stop.invoke(audio);}catch(ReflectiveOperationException|RuntimeException ignored){}
        trace.accept("Preview "+value.id+" tone="+value.tone.code()+" "+reason+(value.started==0?"":" elapsedMs="+(SystemClock.elapsedRealtime()-value.started)));
    }
    void preview(Context context,ProximityTone tone,java.util.function.BooleanSupplier allowed) {
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(()->preview(context,tone,allowed));return;}
        cancelPreview();Activity activity=activity(context);
        if(activity==null || activity.isFinishing() || activity.isDestroyed() || !allowed.getAsBoolean())return;
        Preview value=new Preview(++sequence,tone,activity);preview=value;
        Application app=activity.getApplication();
        Application.ActivityLifecycleCallbacks lifecycle=new Application.ActivityLifecycleCallbacks(){
            public void onActivityPaused(Activity a){if(value.activity.get()==a){close(value,"activity paused");app.unregisterActivityLifecycleCallbacks(this);}}
            public void onActivityDestroyed(Activity a){if(value.activity.get()==a){close(value,"activity destroyed");app.unregisterActivityLifecycleCallbacks(this);}}
            public void onActivityCreated(Activity a,Bundle b){}public void onActivityStarted(Activity a){}public void onActivityResumed(Activity a){}public void onActivityStopped(Activity a){}public void onActivitySaveInstanceState(Activity a,Bundle b){}
        };
        app.registerActivityLifecycleCallbacks(lifecycle);
        // Unregister even when the settings activity remains open after the very short preview.
        main.postDelayed(()->{app.unregisterActivityLifecycleCallbacks(lifecycle);if(preview==value)close(value,"expired");},2000);
        android.content.res.Resources resources=context.getResources();int resource=NativeUi.resource(context,"raw",tone.resource);
        worker.execute(()->{
            if(preview!=value || value.closed)return;
            Object audio=null;
            try {
                audio=raw.invoke(factory.newInstance((Executor)r->main.post(r)),resources,resource,volume);
                if(audio==null || !(boolean)prepare.invoke(audio))throw new IllegalStateException("Native preview preparation failed");
                Object ready=audio;
                main.post(()->{
                    value.audio=ready;Activity owner=value.activity.get();
                    if(value.closed || preview!=value || sequence!=value.id || owner==null || owner.isFinishing() || owner.isDestroyed() || !allowed.getAsBoolean()) {
                        value.closed=false;close(value,"stale preparation");return;
                    }
                    try {
                        configure(ready);
                        Object listener=Proxy.newProxyInstance(callback.getClassLoader(),new Class<?>[]{callback},(proxy,method,args)->{
                            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
                            if(method.equals(callbackStart)){value.started=SystemClock.elapsedRealtime();trace.accept("Preview "+value.id+" tone="+tone.code()+" STARTED");}
                            else if(method.equals(callbackEnd)){value.audio=null;close(value,"FINISHED");}
                            return null;
                        });
                        play.invoke(ready,listener);
                    }catch(ReflectiveOperationException|RuntimeException e){close(value,"failed");trace.accept("Native preview unavailable type="+e.getClass().getSimpleName());}
                });
            }catch(ReflectiveOperationException|RuntimeException e){Object failed=audio;main.post(()->{value.audio=failed;value.closed=false;close(value,"prepare failed");});}
        });
    }
    private static Activity activity(Context context) {
        for(int i=0;i<10 && context!=null;i++) {
            if(context instanceof Activity activity)return activity;
            if(!(context instanceof ContextWrapper wrapper))break;
            Context next=wrapper.getBaseContext();if(next==context)break;context=next;
        }
        return null;
    }
}
