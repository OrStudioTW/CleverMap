package tw.orstudio.clevermap;

import java.util.*;
import java.util.function.*;

/** Diagnostic-only state: bounded traffic, no retained feature models or user content. */
final class DiagnosticLog {
    private final Predicate<DebugFeature> enabled;
    private final Consumer<String> sink;
    private final LongSupplier clock;
    private final String session;
    private final EnumMap<DebugFeature,Window> windows=new EnumMap<>(DebugFeature.class);
    private long sequence;
    private static final class Window {long since;int emitted,dropped;}
    DiagnosticLog(Predicate<DebugFeature> enabled,Consumer<String> sink,LongSupplier clock,String session){this.enabled=enabled;this.sink=sink;this.clock=clock;this.session=session;}
    boolean enabled(DebugFeature feature){try{return enabled.test(feature);}catch(RuntimeException ignored){return false;}}
    synchronized void event(DebugFeature feature,Supplier<String> message){
        if(!enabled(feature))return;
        long now=clock.getAsLong();Window window=windows.computeIfAbsent(feature,f->new Window());
        if(now<window.since||now-window.since>=1000){window.since=now;window.emitted=0;}
        if(window.emitted>=64){window.dropped++;return;}
        window.emitted++;
        String value;
        try{value=message.get();}catch(RuntimeException error){value="diagnostic-render-error="+error.getClass().getSimpleName();}
        write(feature,now,"suppressed="+window.dropped+" "+value);window.dropped=0;
    }
    synchronized void control(DebugFeature feature,boolean value){
        windows.remove(feature);
        // One final explicit DISABLED marker is intentional; subsequent feature events are gated.
        write(feature,clock.getAsLong(),"control="+(value?"ENABLED":"DISABLED"));
    }
    private void write(DebugFeature feature,long now,String value){
        value=value==null?"null":value.replace('\n',' ').replace('\r',' ');
        if(value.length()>1500)value=value.substring(0,1500)+"[truncated]";
        try{sink.accept("feature="+feature+" session="+session+" seq="+(++sequence)+" uptimeMs="+now+" "+value);}
        catch(RuntimeException ignored){/* Logging must never break the host feature. */}
    }
    static String failure(String stage,Throwable error){
        while(error instanceof java.lang.reflect.InvocationTargetException && error.getCause()!=null)error=error.getCause();
        StringBuilder value=new StringBuilder("failure=").append(stage).append(" type=").append(error.getClass().getSimpleName());
        int count=0;
        for(var frame:error.getStackTrace())if(frame.getClassName().startsWith("tw.orstudio.clevermap.")){
            value.append(" frame=").append(frame.getClassName()).append('.').append(frame.getMethodName()).append(':').append(frame.getLineNumber());if(++count==8)break;
        }
        return value.toString();
    }
}
