package tw.orstudio.clevermap;

import java.lang.reflect.*;
import java.util.function.*;

/** One native audio/job lifecycle. Original guidance plays first, without waiting for the optional tail. */
final class NativeMergedAudio {
    record Api(Class<?> audio,Class<?> callback,Method prepare,Method play,Method stop,Method duration,Method source,
               Method volume,Method started,Method ended) {}
    private final Api api;
    private final Object prefix;
    private final Supplier<Object> preparedTail;
    private final BooleanSupplier validTail;
    private final Consumer<Runnable> ui;
    private final BiConsumer<String,String> alarm;
    private final Consumer<String> trace;
    private final Runnable released;
    private final Object proxy;
    private Object callback,tail,level;
    private boolean begun,prefixStarted,prefixDone,tailPlaying,tailStarted,skipTail,stopped,finished;

    NativeMergedAudio(Api api,Object prefix,Supplier<Object> preparedTail,BooleanSupplier validTail,
                      Consumer<Runnable> ui,BiConsumer<String,String> alarm,Consumer<String> trace,Runnable released) {
        this.api=api;this.prefix=prefix;this.preparedTail=preparedTail;this.validTail=validTail;
        this.ui=ui;this.alarm=alarm;this.trace=trace;this.released=released;
        proxy=Proxy.newProxyInstance(api.audio.getClassLoader(),new Class<?>[]{api.audio},this::invoke);
    }
    Object audio(){return proxy;}
    boolean active(){return !finished;}
    boolean tailPlaying(){return tailPlaying && !finished;}
    void validateTail(){if(tailPlaying() && !validTail.getAsBoolean())cancelTail();}
    private Object invoke(Object ignored,Method method,Object[] args)throws Throwable {
        if(method.getDeclaringClass()==Object.class)return switch(method.getName()) {
            case "equals"->proxy==args[0];case "hashCode"->System.identityHashCode(proxy);default->"CleverMap native combined audio";
        };
        if(method.equals(api.play)){ui.accept(()->play(args[0]));return null;}
        if(method.equals(api.stop)){ui.accept(this::stop);return null;}
        if(method.equals(api.volume)) {
            level=args[0];call(method,prefix,args);
            if(tail!=null)call(method,tail,args);return null;
        }
        if(method.equals(api.duration)) {
            long first=((Number)call(method,prefix,args)).longValue();Object ready=preparedTail.get();
            long extra=ready==null?0:Math.max(0,((Number)call(method,ready,args)).longValue());return first<0?first:first+extra;
        }
        return call(method,prefix,args);
    }
    private static Object call(Method method,Object target,Object... args)throws Throwable {
        try{return method.invoke(target,args);}catch(InvocationTargetException error){throw error.getCause();}
    }
    private Object childCallback(boolean suffix) {
        return Proxy.newProxyInstance(api.callback.getClassLoader(),new Class<?>[]{api.callback},(p,m,a)->{
            if(m.getDeclaringClass()==Object.class)return m.getName().equals("equals")?p==a[0]:m.getName().equals("hashCode")?System.identityHashCode(p):"CleverMap combined callback";
            if(m.equals(api.started))ui.accept(()->started(suffix));
            else if(m.equals(api.ended))ui.accept(()->ended(suffix));
            return null;
        });
    }
    private void play(Object value) {
        if(begun || finished)return;begun=true;callback=value;
        try {call(api.play,prefix,childCallback(false));}
        catch(Throwable error){trace.accept("MIXED_NATIVE_PLAY_FAILED "+error.getClass().getSimpleName());finish();}
    }
    private void started(boolean suffix) {
        if(finished)return;
        if(suffix){if(tailStarted)return;tailStarted=true;notifyAlarm("STARTED",tail);}
        else {
            if(prefixStarted)return;prefixStarted=true;
            trace.accept("MIXED_NAV_STARTED");
            try{call(api.started,callback,proxy);}catch(Throwable error){throw unchecked(error);}
        }
    }
    private String source(Object value) {
        try {Object kind=call(api.source,value);return kind instanceof Enum<?> e?e.name():"UNKNOWN";}
        catch(Throwable error){return "UNKNOWN";}
    }
    private void notifyAlarm(String status,Object audio) {
        try{alarm.accept(status,source(audio));}
        catch(RuntimeException error){trace.accept("MIXED_OBSERVER_FAILED "+error.getClass().getSimpleName());}
    }
    private void ended(boolean suffix) {
        if(finished)return;
        if(suffix) {
            if(!tailPlaying)return;
            if(tailStarted)notifyAlarm(stopped||skipTail?"CANCELLED":"FINISHED_AUDIO",tail);
            else notifyAlarm("NEVER_PLAYED",tail);
            tailPlaying=false;finish();return;
        }
        if(prefixDone)return;
        prefixDone=true;trace.accept(stopped?"MIXED_NAV_CANCELLED":"MIXED_NAV_FINISHED");
        if(stopped || skipTail || !validTail.getAsBoolean()){trace.accept("MIXED_TAIL_SKIPPED invalid-or-priority");finish();return;}
        tail=preparedTail.get();
        if(tail==null){trace.accept("MIXED_TAIL_SKIPPED not-prepared; preserve-guidance");finish();return;}
        try {
            if(level!=null)call(api.volume,tail,level);
            tailPlaying=true;trace.accept("MIXED_TAIL_PLAY");call(api.play,tail,childCallback(true));
        } catch(Throwable error) {
            tailPlaying=false;trace.accept("MIXED_TAIL_FAILED "+error.getClass().getSimpleName());
            notifyAlarm("NEVER_PLAYED",tail);finish();
        }
    }
    /** A new native prompt may drop only the alarm, never the original guidance prefix. */
    void cancelTail() {
        ui.accept(()->{
            if(finished)return;skipTail=true;
            if(tailPlaying) {
                try{call(api.stop,tail);}catch(Throwable error){trace.accept("MIXED_TAIL_STOP_FAILED");}
                if(!finished){if(tailStarted)notifyAlarm("CANCELLED",tail);tailPlaying=false;finish();}
            }
        });
    }
    private void stop() {
        if(finished)return;stopped=true;skipTail=true;
        Object playing=prefixDone?tail:prefix;
        if(playing!=null)try{call(api.stop,playing);}catch(Throwable error){trace.accept("MIXED_STOP_FAILED");}
        if(!finished){if(tailStarted)notifyAlarm("CANCELLED",tail);finish();}
    }
    private void finish() {
        if(finished)return;finished=true;
        try{if(callback!=null)call(api.ended,callback,proxy);}catch(Throwable error){throw unchecked(error);}
        finally{released.run();}
    }
    private static RuntimeException unchecked(Throwable error){return error instanceof RuntimeException e?e:new IllegalStateException(error);}
}
