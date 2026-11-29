package tw.orstudio.clevermap;

import android.media.*;
import java.lang.reflect.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.Consumer;

/** Adjusts identified native spoken audio only at its normal MediaPlayer.start lifecycle. */
final class NativeSpeechRate {
    private final List<Method> players;
    private final Method source;
    private final List<Field> delegates;
    private final Map<Object,List<Binding>> audioRates=new WeakHashMap<>();
    private final Map<MediaPlayer,Binding> pending=new WeakHashMap<>();
    private final Map<MediaPlayer,Float> applied=new WeakHashMap<>();
    private final Set<String> unavailable=new HashSet<>();
    private Consumer<String> trace=value->{};
    private static final class Binding {
        final float requested;final String role,source;final int rawMillis;
        final WeakReference<MediaPlayer> player;
        boolean started;float actual;
        Binding(float rate,String role,String source,int duration,MediaPlayer player){requested=rate;actual=rate;this.role=role;this.source=source;rawMillis=duration;this.player=new WeakReference<>(player);}
    }
    NativeSpeechRate(List<Method> players,Method source){this(players,source,List.of());}
    NativeSpeechRate(List<Method> players,Method source,List<Field> delegates){this.players=players;this.source=source;this.delegates=delegates;}
    private List<MediaPlayer> player(Object audio,int depth)throws ReflectiveOperationException {
        if(audio==null || depth>4)return List.of();
        Object nativeSource=source.invoke(audio);
        if(!(nativeSource instanceof Enum<?> kind)||Set.of("UNKNOWN","NON_AUDIO","CHIME").contains(kind.name()))return List.of();
        Method getter=players.stream().filter(m->m.getDeclaringClass().isInstance(audio)).findFirst().orElse(null);
        if(getter!=null){Object value=getter.invoke(audio);return value instanceof MediaPlayer media?List.of(media):List.of();}
        Field child=null;
        for(Field field:delegates)if(field.getDeclaringClass().isInstance(audio)){if(child!=null)return List.of();child=field;}
        Object value=child==null?null:child.get(audio);
        if(value instanceof MediaPlayer media)return List.of(media);
        if(value!=null&&value.getClass().isArray()) {
            int size=Array.getLength(value);if(size>16)return List.of();List<MediaPlayer> result=new ArrayList<>();
            for(int i=0;i<size;i++)for(MediaPlayer media:player(Array.get(value,i),depth+1))if(!result.contains(media)){if(result.size()==16)return List.of();result.add(media);}
            return result;
        }
        return value==null?List.of():player(value,depth+1);
    }
    synchronized void trace(Consumer<String> value){trace=value;}
    synchronized boolean configure(Object audio,float rate,String role) {
        String origin="UNKNOWN";
        try {
            Object rawSource=source.invoke(audio);origin=rawSource instanceof Enum<?> kind?kind.name():"UNKNOWN";
            if(Set.of("UNKNOWN","NON_AUDIO","CHIME").contains(origin))return false;
            List<MediaPlayer> resolved=player(audio,0);
            if(resolved.isEmpty()){if(unavailable.size()<32 && unavailable.add(origin+audio.getClass().getName()))trace.accept("speechRate unsupported source="+origin+" type="+audio.getClass().getName()+" preserve-original");return false;}
            List<Binding> previous=audioRates.getOrDefault(audio,List.of()),bindings=new ArrayList<>();
            for(MediaPlayer player:resolved) {
                Binding old=previous.stream().filter(b->b.player.get()==player).findFirst().orElse(null);
                if(old!=null&&(old.started&&player.isPlaying()||!old.started&&old.requested==rate&&old.role.equals(role))){bindings.add(old);continue;}
                Binding binding=new Binding(rate,role,origin,player.getDuration(),player);bindings.add(binding);pending.put(player,binding);
            }
            audioRates.put(audio,bindings);
            return true;
        }catch(ReflectiveOperationException|RuntimeException error){if(rate!=1 && unavailable.size()<32 && unavailable.add(origin+error.getClass().getSimpleName()))trace.accept("speechRate unavailable source="+origin+" preserve-original");return false;}
    }
    synchronized double seconds(Object audio,double rawSeconds) {
        List<Binding> values=audioRates.get(audio);if(values==null)return rawSeconds;
        double raw=0,adjusted=0;for(Binding value:values){raw+=value.rawMillis;adjusted+=SpeechRate.seconds(value.rawMillis,value.actual);}
        return raw>0?Math.max(0,rawSeconds-raw/1000)+adjusted/1000:rawSeconds;
    }
    private void started(Binding value){trace.accept("speechRate role="+value.role+" source="+value.source+" requested="+value.requested+" applied="+value.actual+" rawMs="+value.rawMillis+" expectedMs="+Math.round(SpeechRate.seconds(value.rawMillis,value.actual)));}
    synchronized boolean start(MediaPlayer player) {
        Binding value=pending.remove(player);if(value==null)return false;
        try {
            if(value.requested==1 && applied.getOrDefault(player,1f)==1){value.started=true;value.actual=1;started(value);return false;}
            // Nonzero speed starts a prepared MediaPlayer: skip exactly the original start.
            player.setPlaybackParams(new PlaybackParams().allowDefaults().setPitch(1).setSpeed(value.requested)
                    .setAudioFallbackMode(PlaybackParams.AUDIO_FALLBACK_MODE_FAIL));
            value.actual=player.getPlaybackParams().getSpeed();value.started=true;applied.put(player,value.actual);started(value);
            return true;
        }catch(RuntimeException error) {
            value.started=true;value.actual=1;boolean playing=false;
            try{playing=player.isPlaying();value.actual=player.getPlaybackParams().getSpeed();}catch(RuntimeException ignored){}
            applied.put(player,value.actual);
            trace.accept("speechRate fallback role="+value.role+" requested="+value.requested+" applied="+value.actual+" original-playing="+playing);
            return playing;
        }
    }
}
