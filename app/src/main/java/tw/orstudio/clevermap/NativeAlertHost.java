package tw.orstudio.clevermap;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.Executor;

/** Only the host's normal text/audio path. Never a second TTS or a plays-while-muted category. */
final class NativeAlertHost {
    private java.util.function.Consumer<String> diagnostic=value->{};
    void diagnostic(java.util.function.Consumer<String> value){diagnostic=value;}
    final Method submit, admission, idle, speedUpdate, cancelJob,finishAudio,stopAudio,startAudio,playAudio,audioDuration;
    final java.util.List<Method> play;
    final Field callerService, callerJob, jobText, current, pending, executor, rawSpeed, speedOwner,jobCallback,jobCancelled,readyJob,readyAudio;
    private final Constructor<?> textConstructor;
    private final Object textType, category;
    private final Method synthesizer, localSynthesizer, language, networkSynthesizer, networkLanguage;
    private final Field localController, networkConfiguration;
    private final Class<?> callbackType;
    private final Method callbackStarted,callbackFinished;
    private final Object soundType;
    private final Field soundResource,promptKind;
    final NativeChimeAudio chimes;
    final NativeSpeechRate speech;
    final Field muteManager,jobCategory;
    final Method soundState,savedSound,soundChanged,soundSubscribe,cacheAudio,warmSpeech;
    private final Field soundObservers,observerService;
    final Method prepareAudio,audioSource,audioVolume,audioStarted,audioEnded;
    final NativeMergedAudio.Api chainApi;
    private final Object prefetch;

    NativeAlertHost(Host host)throws ReflectiveOperationException {
        Class<?> service=host.cls("bmxs"), text=host.cls("bncc"), job=host.cls("bnad"), caller=host.cls("bmxk"),
                kind=host.cls("bncb"), audio=host.cls("bnbc"), voiceCallback=host.cls("bnay"), prepared=host.cls("bnau");
        submit=host.method(service,"k",host.cls("com.google.common.util.concurrent.ListenableFuture"),text,audio,prepared,voiceCallback);
        idle=host.method(service,"C",boolean.class);
        admission=host.method(caller,"call",Object.class);
        callerService=host.field(caller,"a",service);callerJob=host.field(caller,"c",job);
        jobText=host.field(job,"e",text);
        current=host.field(service,"p",job);pending=host.field(service,"q",job);
        executor=host.field(service,"j",Executor.class);
        cancelJob=host.method(job,"d",void.class);
        playAudio=host.method(prepared,"d",void.class,host.cls("bnas"));
        audioDuration=host.method(prepared,"j",long.class);
        play=host.symbols.audioPlayMethods(host.loader,host.cls("bnas"));
        finishAudio=host.method(host.cls("bmzz"),"a",void.class,prepared);
        stopAudio=host.method(prepared,"l",void.class);
        jobCallback=host.field(job,"w",host.cls("bnas"));
        jobCancelled=host.field(job,"s",java.util.concurrent.atomic.AtomicBoolean.class);
        Class<?> mode=host.cls("bmzi"),sound=host.cls("bnbf"),synthesis=host.cls("bnao"),urgency=host.cls("bmiy"),audioCallback=host.cls("bnas");
        muteManager=host.field(service,"f",mode);soundState=host.method(mode,"c",sound);soundChanged=host.method(mode,"n",void.class);
        savedSound=host.method(mode,"b",sound);
        soundSubscribe=host.method(mode,"e",void.class,host.cls("bnbd"));
        soundObservers=host.field(mode,"e",HashSet.class);
        observerService=host.field(host.cls("bmxq"),"a",service);
        jobCategory=host.field(job,"m",audio);
        cacheAudio=host.method(synthesis,"a",prepared,text);
        warmSpeech=host.method(synthesis,"d",void.class,text,host.cls("bnaf"),urgency,audio);prefetch=enumeration(urgency,"PREFETCH");
        prepareAudio=host.method(prepared,"f",boolean.class);
        audioSource=host.method(prepared,"k",host.cls("bnat"));
        List<Method> voicePlayers;
        try{voicePlayers=host.symbols.mediaPlayers(host.loader);}
        catch(ReflectiveOperationException|RuntimeException unavailable){voicePlayers=List.of();}
        List<Field> voiceDelegates;
        try{voiceDelegates=host.symbols.speechDelegates(host.loader,prepared);}
        catch(ReflectiveOperationException|RuntimeException unavailable){voiceDelegates=List.of();}
        speech=new NativeSpeechRate(voicePlayers,audioSource,voiceDelegates);
        audioVolume=host.method(prepared,"e",void.class,host.cls("bnbj"));
        audioStarted=host.method(audioCallback,"b",void.class,prepared);audioEnded=host.method(audioCallback,"a",void.class,prepared);
        chainApi=new NativeMergedAudio.Api(prepared,audioCallback,prepareAudio,playAudio,stopAudio,audioDuration,audioSource,audioVolume,audioStarted,audioEnded);
        startAudio=host.method(host.cls("bmzo"),"run",void.class);
        readyJob=host.field(host.cls("bmzo"),"a",job);
        readyAudio=host.field(host.cls("bmzo"),"b",prepared);
        textConstructor=text.getConstructor(kind,host.cls("yda"),String.class,String.class,host.cls("ybl"),host.cls("cnaq"),
                int.class,host.cls("cboo"),host.cls("cjdp"),host.cls("bjpd"),boolean.class);
        textType=enumeration(kind,"OTHER");category=enumeration(audio,"TRAFFIC_REPORT");
        promptKind=host.field(text,"d",kind);
        Object rawType=null;Field rawId=null;
        try {
            rawType=enumeration(kind,"PREROLL_SOUND_ONLY");
            rawId=host.field(text,"i",int.class);
        }catch(ReflectiveOperationException ignored){/* Keep ordinary voice available if optional raw audio is unsupported. */}
        soundType=rawType;soundResource=rawId;
        NativeChimeAudio shortAudio=null;
        try{shortAudio=new NativeChimeAudio(host);}catch(ReflectiveOperationException ignored){/* Voice remains independent. */}
        chimes=shortAudio;
        Class<?> state=host.cls("aibf");
        rawSpeed=host.field(state,"n",float.class);
        speedUpdate=host.symbols.speedUpdate(host.loader);
        speedOwner=host.symbols.speedOwner(host.loader);
        synthesizer=host.method(service,"H",host.cls("bnao"));
        localSynthesizer=host.method(host.cls("bnao"),"b",host.cls("bmiz"));
        localController=host.field(host.cls("bmig"),"c",host.cls("bnak"));
        language=host.method(host.cls("bnak"),"b",Locale.class);
        networkSynthesizer=host.method(host.cls("bnao"),"c",host.cls("bmiz"));
        networkConfiguration=host.symbols.voiceConfiguration(host.loader);
        networkLanguage=host.symbols.voiceLocale(host.loader);
        callbackType=voiceCallback;
        callbackStarted=host.method(voiceCallback,"b",void.class,long.class,host.cls("bnat"));
        callbackFinished=host.method(voiceCallback,"a",void.class,host.cls("bnax"),host.cls("bnat"));
    }
    private static Object enumeration(Class<?> type,String name)throws ReflectiveOperationException {
        Object[] values=type.getEnumConstants();
        if(values!=null)for(Object value:values)if(((Enum<?>)value).name().equals(name))return value;
        throw new NoSuchFieldException("Native audio enum "+name);
    }
    Object text(String spoken)throws ReflectiveOperationException {
        return textConstructor.newInstance(textType,null,spoken,null,null,null,-1,null,null,null,false);
    }
    String sound(Object service)throws ReflectiveOperationException {
        if(service==null)return "UNKNOWN";
        Object state=soundState.invoke(muteManager.get(service));return state instanceof Enum<?> value?value.name():"UNKNOWN";
    }
    Object soundService(Object manager)throws ReflectiveOperationException {
        return soundService(manager,soundObservers,observerService,muteManager);
    }
    /** The native listener owns this link even when navigation has not submitted any audio. */
    static Object soundService(Object manager,Field listeners,Field owner,Field managerField)throws IllegalAccessException {
        if(manager==null)return null;
        synchronized(manager) {
            Object entries=listeners.get(manager);if(!(entries instanceof Collection<?> values))return null;
            Object result=null;
            for(Object observer:values) {
                if(!owner.getDeclaringClass().isInstance(observer))continue;
                Object candidate=owner.get(observer);
                if(candidate==null || !managerField.getDeclaringClass().isInstance(candidate) || managerField.get(candidate)!=manager)continue;
                if(result!=null && result!=candidate)return null;
                result=candidate;
            }
            return result;
        }
    }
    void prefetch(Object service,Object text)throws ReflectiveOperationException {warmSpeech.invoke(synthesizer.invoke(service),text,null,prefetch,null);}
    Object cached(Object service,Object text)throws ReflectiveOperationException {return cacheAudio.invoke(synthesizer.invoke(service),text);}
    boolean guidance(Object job)throws ReflectiveOperationException {Object value=jobCategory.get(job);return value instanceof Enum<?> e && e.name().equals("GUIDANCE");}
    String prompt(Object text)throws ReflectiveOperationException {Object value=promptKind.get(text);return value instanceof Enum<?> e?e.name():"UNKNOWN";}
    String jobPrompt(Object job)throws ReflectiveOperationException {return prompt(jobText.get(job));}
    boolean supportsChimes(android.content.Context context) {
        if(chimes==null || soundType==null || soundResource==null || promptKind==null)return false;
        for(var tone:ProximityTone.values())if(NativeUi.resource(context,"raw",tone.resource)==0)return false;
        return true;
    }
    Object chime(android.content.Context context,ProximityTone tone)throws ReflectiveOperationException {
        int resource=NativeUi.resource(context,"raw",tone.resource);
        if(soundType==null || soundResource==null || promptKind==null || resource==0)
            throw new NoSuchFieldException("Native proximity tone unavailable");
        Object prompt=textConstructor.newInstance(soundType,null,"",null,null,null,resource,null,null,null,false);
        if(soundResource.getInt(prompt)!=resource || promptKind.get(prompt)!=soundType)
            throw new NoSuchFieldException("Native raw prompt constructor contract changed");
        return prompt;
    }
    Object submit(Object service,Object text)throws ReflectiveOperationException {return submit.invoke(service,text,category,null,null);}
    Object submit(Object service,Object text,Object callback)throws ReflectiveOperationException {return submit.invoke(service,text,category,null,callback);}
    Object callback(java.util.function.BiConsumer<String,String> listener) {
        return observingCallback(null,listener);
    }
    Object observingCallback(Object original,java.util.function.BiConsumer<String,String> listener) {
        return Proxy.newProxyInstance(callbackType.getClassLoader(),new Class<?>[]{callbackType},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
            try {
                if(method.equals(callbackStarted))listener.accept("STARTED",((Enum<?>)args[1]).name());
                else if(method.equals(callbackFinished))listener.accept(((Enum<?>)args[0]).name(),((Enum<?>)args[1]).name());
            }catch(RuntimeException error){diagnostic.accept("observer failed type="+error.getClass().getSimpleName());}
            if(original!=null)try{return method.invoke(original,args);}catch(InvocationTargetException error){throw error.getCause();}
            return null;
        });
    }
    Locale locale(Object service)throws ReflectiveOperationException {
        Object synthesis=synthesizer.invoke(service);
        // Use the same configured locale as Maps' network synthesis/cache request.
        // Network-only Maps deliberately has no local Android TTS engine.
        Object network=networkSynthesizer.invoke(synthesis);
        if(network!=null && networkConfiguration.getDeclaringClass().isInstance(network)) {
            Object configuration=networkConfiguration.get(network);
            if(configuration!=null)return (Locale)networkLanguage.invoke(configuration);
        }
        Object local=localSynthesizer.invoke(synthesis);
        if(local==null || !localController.getDeclaringClass().isInstance(local))return null;
        Object controller=localController.get(local);return controller==null?null:(Locale)language.invoke(controller);
    }
}
