package tw.orstudio.clevermap;

import android.app.Application;
import android.app.Activity;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Resources;
import android.util.Log;
import android.view.View;
import java.util.HashSet;
import java.util.Set;
import io.github.libxposed.api.XposedModule;

public final class ModuleEntry extends XposedModule {
    private static final String MAPS = "com.google.android.apps.maps";
    private final Set<String> errors = new HashSet<>();
    private final java.util.concurrent.atomic.AtomicBoolean resolving=new java.util.concurrent.atomic.AtomicBoolean();
    private java.lang.ref.WeakReference<Activity> activity=new java.lang.ref.WeakReference<>(null);
    private boolean settingsReady,navigationReady,detailsReady,mapReady;
    private String process;
    private Host host;
    private Settings settings;
    private RouteEngine engine;
    private NativeUi ui;
    private MapHost mapHost;
    private NativePlaceHost nativePlaces;
    private NativePlaceLayer markers;
    private CarMapHost carMaps;
    private final java.util.List<java.lang.ref.WeakReference<Object>> earlyCarOwners=new java.util.ArrayList<>();
    private final Set<Class<?>> carTypes=new HashSet<>();
    private NativeIntervalLayer intervalLayer;
    private AlertEngine alerts;
    private NativeNavigationHud hud;
    private volatile android.content.SharedPreferences debugPreferences;
    private final DiagnosticLog diagnostics=new DiagnosticLog(f->debugPreferences!=null&&debugPreferences.getBoolean(f.key(),false),
            value->log(Log.INFO,"CleverMapDebug",value),android.os.SystemClock::elapsedRealtime,
            BuildConfig.VERSION_NAME+"-c"+BuildConfig.VERSION_CODE+"-"+Integer.toHexString(android.os.Process.myPid())+"-"+Long.toHexString(android.os.SystemClock.elapsedRealtime()));

    @Override public void onModuleLoaded(ModuleLoadedParam parameter) {
        process = parameter.getProcessName();
    }

    // Stable framework hooks run before background installed-code discovery.
    @SuppressLint("DiscouragedPrivateApi")
    @Override public void onPackageReady(PackageReadyParam parameter) {
        if (!MAPS.equals(parameter.getPackageName()) || !MAPS.equals(process) || getApiVersion() < 102) return;
        try {
            installCarBootstrap(parameter.getClassLoader());
            hook(Application.class.getDeclaredMethod("attach", Context.class)).intercept(chain -> {
                Object result = chain.proceed();
                startResolution((Context) chain.getArg(0), parameter.getClassLoader());
                return result;
            });
            hook(Activity.class.getDeclaredMethod("onStart")).intercept(chain -> {
                Object result = chain.proceed();
                Activity current=(Activity)chain.getThisObject();
                if (MAPS.equals(current.getPackageName())) {
                    activity=new java.lang.ref.WeakReference<>(current);
                    if (engine != null) engine.repository().onMapsOpened();
                    observeExisting(current);
                }
                return result;
            });
            hook(Activity.class.getDeclaredMethod("onStop")).intercept(chain -> {
                if(chain.getThisObject()==activity.get() && hud!=null)hud.detach();
                return chain.proceed();
            });
            log(Log.INFO,"CleverMap","API 102 lifecycle ready; installed-code discovery pending");
        } catch (ReflectiveOperationException | RuntimeException | io.github.libxposed.api.error.HookFailedError error) {
            report("Framework lifecycle unavailable",error);
        }
    }

    private void startResolution(Context context, ClassLoader loader) {
        if (!MAPS.equals(context.getPackageName()) || !resolving.compareAndSet(false,true)) return;
        debugPreferences=context.getSharedPreferences("clevermap.settings",Context.MODE_PRIVATE);
        debug(DebugFeature.COMPATIBILITY,()->"discovery-start api="+getApiVersion());
        Thread worker=new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            long start=android.os.SystemClock.uptimeMillis();
            try {
                var info=context.getApplicationInfo();
                java.util.List<java.io.File> apks=new java.util.ArrayList<>();apks.add(new java.io.File(info.sourceDir));
                if (info.splitSourceDirs!=null) for (String path:info.splitSourceDirs) apks.add(new java.io.File(path));
                java.util.function.IntFunction<String> resources=id -> {
                    try{return context.getResources().getResourceTypeName(id)+"/"+context.getResources().getResourceEntryName(id);}
                    catch(Resources.NotFoundException ignored){return null;}
                };
                HostSymbols symbols=HostSymbols.discover(apks,new java.io.File(getModuleApplicationInfo().sourceDir),context.getCodeCacheDir(),resources,true,
                        stage->debug(DebugFeature.COMPATIBILITY,stage));
                try{host=new Host(loader,symbols);}
                catch(ReflectiveOperationException error) {
                    if(!symbols.fromCache)throw error;
                    log(Log.INFO,"CleverMap","Cached settings contract invalid; rechecking installed code");
                    symbols=HostSymbols.discover(apks,new java.io.File(getModuleApplicationInfo().sourceDir),context.getCodeCacheDir(),resources,false);
                    host=new Host(loader,symbols);
                }
                var version=context.getPackageManager().getPackageInfo(MAPS,0);
                log(Log.INFO,"CleverMap","Host Maps "+version.versionName+"/"+version.getLongVersionCode());
                log(Log.INFO,"CleverMap","Semantic settings resolved; cache="+symbols.fromCache+"; elapsedMs="+(android.os.SystemClock.uptimeMillis()-start));
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    try { initialize(context); }
                    catch (Exception | LinkageError | io.github.libxposed.api.error.HookFailedError error) { report("Native settings initialization unavailable",error); }
                });
            } catch (Exception | LinkageError error) { report("Installed-code settings discovery unavailable",error); }
        },"CleverMap compatibility");worker.setDaemon(true);worker.start();
    }

    private synchronized void initialize(Context context) throws Exception {
        if (settings != null || !MAPS.equals(context.getPackageName())) return;
        Resources resources = context.getPackageManager().getResourcesForApplication(getModuleApplicationInfo());
        settings = new Settings(context, resources, host, () -> { if (engine != null) engine.settingsChanged(); });
        settings.diagnostics(diagnostics,feature->debugSnapshot(feature));
        engine = new RouteEngine(context, host, settings, this);
        ui = new NativeUi(host, settings, engine, this);
        installSettings();
        if (!settingsReady) { ui=null;return; }
        boolean geometry=false;
        try { host.resolveGeometry(); geometry=true; }
        catch (ReflectiveOperationException error) { report("Route geometry contract unavailable",error); }
        if (geometry) { installNavigation(); installMapHooks(); }
        if (navigationReady) installDetails();
        if (navigationReady) installAlerts(context);
        if (navigationReady) installHud(context);
        if (mapReady && nativePlaces != null) {
            markers = new NativePlaceLayer(mapHost, nativePlaces, settings, engine, this);
            try {markers.setDetails(new NativePointDetails(host,ui,this));}
            catch(ReflectiveOperationException error){report("Optional native point details unavailable",error);}
        }
        if(mapReady)try{intervalLayer=new NativeIntervalLayer(mapHost,new NativeIntervalHost(host),settings,engine,this);}
        catch(ReflectiveOperationException|RuntimeException error){report("Optional native interval path contracts unavailable",error);}
        engine.setMapRefresh(()->{if(markers!=null)markers.refresh();if(intervalLayer!=null)intervalLayer.refresh();});
        if(markers!=null)installCarMaps();
        settings.compatibility(navigationReady,detailsReady,markers!=null);
        engine.repository().onMapsOpened();
        for(var feature:DebugFeature.values())if(debugging(feature))debugSnapshot(feature);
        Activity current=activity.get();if (current!=null) observeExisting(current);
        log(Log.INFO,"CleverMap","Capabilities: settings=true navigation="+navigationReady+" details="+detailsReady+" markers="+(markers!=null));
    }

    private void installCarBootstrap(ClassLoader loader) {
        var hooked=new HashSet<java.lang.reflect.Method>();
        for(String name:new String[]{"GmmCarProjectionService","LimitedGmmCarProjectionService","WidescreenWidgetLimitedGmmCarProjectionService"})try {
            Class<?> service=Class.forName("com.google.android.apps.gmm.car."+name,false,loader);
            java.util.List<java.lang.reflect.Method> providers=java.util.Arrays.stream(service.getDeclaredMethods())
                    .filter(m->m.getParameterCount()==0&&m.getReturnType()==Class.class&&!java.lang.reflect.Modifier.isStatic(m.getModifiers())).collect(java.util.stream.Collectors.toList());
            if(providers.size()!=1||!hooked.add(providers.get(0)))continue;
            hook(providers.get(0)).intercept(chain->{
                Object result=chain.proceed();
                if(result instanceof Class<?> type && android.content.ContextWrapper.class.isAssignableFrom(type)
                        &&!Activity.class.isAssignableFrom(type)&&carTypes.add(type))try {
                    var constructors=type.getDeclaredConstructors();
                    if(constructors.length<=4)for(var constructor:constructors)hook(constructor).intercept(created->{
                        Object value=created.proceed();Object owner=created.getThisObject();
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                            if(carMaps!=null)carMaps.attach(owner);else earlyCarOwners.add(new java.lang.ref.WeakReference<>(owner));
                        });return value;
                    });
                }catch(RuntimeException|io.github.libxposed.api.error.HookFailedError error){report(DebugFeature.CAR,"Optional early car owner capture unavailable",error);}
                return result;
            });
        }catch(ClassNotFoundException|RuntimeException|io.github.libxposed.api.error.HookFailedError error){report(DebugFeature.CAR,"Optional car service capture unavailable",error);}
    }
    private void installCarMaps() {
        var handles=new java.util.ArrayList<io.github.libxposed.api.XposedInterface.HookHandle>();
        try {
            CarMapHost maps=new CarMapHost(host,markers,intervalLayer,hud,this);
            for(var method:new java.lang.reflect.Method[]{maps.start,maps.content})handles.add(hook(method).intercept(chain->{Object result=chain.proceed();maps.attach(chain.getThisObject());return result;}));
            for(var method:new java.lang.reflect.Method[]{maps.stop,maps.destroy})handles.add(hook(method).intercept(chain->{maps.detach(chain.getThisObject());return chain.proceed();}));
            for(var method:maps.updates)handles.add(hook(method).intercept(chain->{
                Object result=chain.proceed();
                if(maps.active())try{Object state=maps.navigationState.get(chain.getArg(0));debug(DebugFeature.CAR,()->"guided update stateAvailable="+(state!=null));if(state!=null)engine.capture(state,true);}
                catch(ReflectiveOperationException|RuntimeException error){engine.stop();report(DebugFeature.CAR,"Car guided route unavailable",error);}
                return result;
            }));
            carMaps=maps;
            for(var reference:earlyCarOwners){Object owner=reference.get();if(owner!=null)maps.attach(owner);}earlyCarOwners.clear();
            debug(DebugFeature.CAR,"Car native map contracts installed");
        }catch(ReflectiveOperationException|RuntimeException|io.github.libxposed.api.error.HookFailedError error){discard(handles);report(DebugFeature.CAR,"Optional car map unavailable",error);}
    }
    private void installSettings() {
        java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles=new java.util.ArrayList<>();
        try {
            host.fragment.getConstructor();
            handles.add(hook(host.initializePage).intercept(chain -> {
                if (!host.isModulePage(chain.getThisObject())) return chain.proceed();
                // Never substitute Maps' unrelated alert settings for a restored module page.
                if (settings == null) return null;
                try { settings.populate(chain.getThisObject(), engine); }
                catch (Exception error) { report(DebugFeature.SETTINGS,"Native settings construction unavailable", error); }
                return null;
            }));
            handles.add(hook(host.pageTitle).intercept(chain -> {
                if (settings != null && host.isModulePage(chain.getThisObject())) {
                    android.os.Bundle args=(android.os.Bundle)host.arguments.get(chain.getThisObject());
                    return settings.pageTitle(args);
                }
                return chain.proceed();
            }));
            handles.add(hook(host.attachBottom).intercept(chain -> {
                Object result = chain.proceed();
                if (ui != null) ui.attachBottom((View) chain.getThisObject());
                return result;
            }));
            settingsReady=true;
        } catch (ReflectiveOperationException | RuntimeException | io.github.libxposed.api.error.HookFailedError error) {
            discard(handles);report(DebugFeature.SETTINGS,"installSettings contract unavailable",error);
        }
    }

    private void installNavigation() {
        java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles=new java.util.ArrayList<>();
        try {
            host.resolveNavigation();
            handles.add(hook(host.publishGuided).intercept(chain -> {
                Object result = chain.proceed();
                if (navigationReady && engine != null && Boolean.TRUE.equals(result)) {
                    try { engine.capture(chain.getArg(0), true); }
                    catch (Exception error) { engine.stop(); report(DebugFeature.ROUTE,"Guided route unavailable", error); }
                }
                return result;
            }));
            handles.add(hook(host.prepareRoute).intercept(chain -> {
                if (navigationReady && engine != null) {
                    try { engine.capture(chain.getArg(0), false); }
                    catch (Exception error) { engine.stop(); report(DebugFeature.ROUTE,"Step route unavailable", error); }
                }
                return chain.proceed();
            }));
            for (var method : new java.lang.reflect.Method[]{host.routeOff, host.routeCruise}) {
                handles.add(hook(method).intercept(chain -> {
                    Object result = chain.proceed();
                    if (navigationReady && engine != null) engine.stop();
                    return result;
                }));
            }
            navigationReady=true;
        } catch (ReflectiveOperationException | RuntimeException | io.github.libxposed.api.error.HookFailedError error) {
            discard(handles);report(DebugFeature.ROUTE,"installNavigation contract unavailable",error);
        }
    }

    private void installDetails() {
        java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles=new java.util.ArrayList<>();
        try {
            host.resolveDetails();
            handles.add(hook(host.buildSteps).intercept(chain -> {
                Object result = chain.proceed();
                if (detailsReady && ui != null) {
                    try { ui.addRouteDetails(chain.getArg(1), (Context) chain.getArg(2), chain.getArg(3)); }
                    catch (Exception error) { report(DebugFeature.ROUTE_DETAILS,"Native route detail row unavailable", error); }
                }
                return result;
            }));
            detailsReady=true;
        } catch (ReflectiveOperationException | RuntimeException | io.github.libxposed.api.error.HookFailedError error) {
            discard(handles);report(DebugFeature.ROUTE_DETAILS,"installDetails contract unavailable",error);
        }
    }

    private void installAlerts(Context context) {
        java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles=new java.util.ArrayList<>();
        try {
            NativeAlertHost audio=new NativeAlertHost(host);
            AlertEngine candidate=new AlertEngine(engine,settings,audio,this,context);
            // Reads and listener registration also occur in quiet navigation and after late module initialization.
            for(var entry:java.util.List.of(audio.soundState,audio.savedSound,audio.soundSubscribe))
                handles.add(hook(entry).intercept(chain->{Object result=chain.proceed();candidate.observeSoundService(chain.getThisObject());return result;}));
            handles.add(hook(audio.soundChanged).intercept(chain->{Object result=chain.proceed();candidate.soundChanged();return result;}));
            handles.add(hook(android.media.MediaPlayer.class.getDeclaredMethod("start")).intercept(chain->{
                android.media.MediaPlayer player=(android.media.MediaPlayer)chain.getThisObject();
                try{if(audio.chimes!=null && audio.chimes.start(player))return null;}
                catch(RuntimeException failure){
                    try{player.pause();}catch(RuntimeException ignored){}
                    candidate.chimeFailed(player);report(DebugFeature.VOICE,"Native shortened chime unavailable",failure);return null;
                }
                if(audio.speech.start(player))return null;
                return chain.proceed();
            }));
            handles.add(hook(audio.submit).intercept(chain->{
                candidate.observeService(chain.getThisObject());
                Object original=chain.getArg(3),observed=candidate.observeNative(chain.getArg(0),chain.getArg(1),original);
                if(observed==original)return chain.proceed();
                Object[] args=chain.getArgs().toArray();args[3]=observed;return chain.proceed(args);
            }));
            handles.add(hook(audio.speedUpdate).intercept(chain->{Object result=chain.proceed();candidate.observeSpeed(chain.getThisObject());if(hud!=null)hud.observeSpeed(chain.getThisObject());return result;}));
            handles.add(hook(audio.admission).intercept(chain->{
                boolean admitted;
                try {admitted=candidate.admit(chain.getThisObject());}
                catch(ReflectiveOperationException error){report(DebugFeature.VOICE,"Reminder admission contract unavailable",error);return chain.proceed();}
                if(!admitted)throw new java.util.concurrent.CancellationException("CleverMap reminder expired or native guidance busy");
                return chain.proceed();
            }));
            handles.add(hook(audio.startAudio).intercept(chain->{
                Object ready=chain.getThisObject(),job=audio.readyJob.get(ready);
                Object prepared=audio.readyAudio.get(ready);
                if(prepared!=null && !candidate.beforeReady(prepared,audio.jobCallback.get(job)))return null;
                if(prepared!=null) {
                    try {Object combined=candidate.combineReady(job,prepared);if(combined!=prepared)audio.readyAudio.set(ready,combined);}
                    catch(ReflectiveOperationException|RuntimeException error){report(DebugFeature.VOICE,"Mixed guidance unavailable; retained original",error);}
                }
                return chain.proceed();
            }));
            for(var play:audio.play)handles.add(hook(play).intercept(chain->{
                if(!candidate.beforePlay(chain.getThisObject(),chain.getArg(0)))return null;
                return chain.proceed();
            }));
            settings.enableAlerts(audio.supportsChimes(context),candidate::preview);alerts=candidate;engine.setAlertRefresh(alerts::refresh);
            log(Log.INFO,"CleverMap","Native reminder contracts installed; user opt-in required");
        } catch(ReflectiveOperationException|RuntimeException|io.github.libxposed.api.error.HookFailedError error) {
            discard(handles);report(DebugFeature.VOICE,"Optional native reminders unavailable",error);
        }
    }

    private void installHud(Context context) {
        try {
            NativeNavigationHud candidate=new NativeNavigationHud(context,host,settings,engine,this);
            if(alerts==null)hook(candidate.speedUpdate).intercept(chain->{Object result=chain.proceed();candidate.observeSpeed(chain.getThisObject());return result;});
            hud=candidate;engine.setHudRefresh(hud::refresh);
            debug(DebugFeature.HUD,"Native navigation HUD contracts installed");
        }catch(ReflectiveOperationException|RuntimeException|io.github.libxposed.api.error.HookFailedError error){debug(DebugFeature.HUD,()->DiagnosticLog.failure("Native HUD contract",error));report(DebugFeature.HUD,"Optional native navigation HUD unavailable",error);}
    }

    private void installMapHooks() {
        java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles=new java.util.ArrayList<>();
        try {
            mapHost = new MapHost(host);
            try { nativePlaces = new NativePlaceHost(host); }
            catch (ReflectiveOperationException error) { report(DebugFeature.MARKERS,"Native point-label contract unavailable", error); }
            handles.add(hook(mapHost.attach).intercept(chain -> {
                Object result = chain.proceed();
                try { if (markers != null) markers.attach((View) chain.getThisObject());if(intervalLayer!=null)intervalLayer.attach((View)chain.getThisObject()); }
                catch (Exception error) { report(DebugFeature.MARKERS,"Map marker attachment unavailable", error); }
                return result;
            }));
            handles.add(hook(mapHost.detach).intercept(chain -> {
                if (markers != null) markers.detach((View) chain.getThisObject());
                if(intervalLayer!=null)intervalLayer.detach((View)chain.getThisObject());
                return chain.proceed();
            }));
            handles.add(hook(mapHost.buildState).intercept(chain -> {
                Object state = chain.proceed();
                if (mapReady && engine != null) {
                    try { engine.captureMap(state, mapHost); }
                    catch (Exception error) { report(DebugFeature.MARKERS,"Map route state unavailable", error); }
                }
                return state;
            }));
            mapReady=true;
            log(Log.INFO, "CleverMap", "Native point-label and selected map route contracts installed");
        } catch (ReflectiveOperationException | RuntimeException | io.github.libxposed.api.error.HookFailedError error) { discard(handles);report(DebugFeature.MARKERS,"Optional map markers unsupported", error); }
    }

    private void observeExisting(Activity current) {
        if (ui==null || current.isFinishing() || current.isDestroyed()) return;
        View decor=current.getWindow().getDecorView();int id=NativeUi.resource(current,"id","bottom_nav");
        if(hud!=null)hud.attach(current);
        View bottom=id==0?null:decor.findViewById(id);
        try {
            if (bottom!=null && host.attachBottom.getDeclaringClass().isInstance(bottom)) ui.attachBottom(bottom);
            if (markers!=null || intervalLayer!=null) attachExistingMap(decor);
        } catch (Exception error) { report("Existing native UI attachment unavailable",error); }
    }
    private void attachExistingMap(View view) {
        if (mapHost.attach.getDeclaringClass().isInstance(view)){if(markers!=null)markers.attach(view);if(intervalLayer!=null)intervalLayer.attach(view);}
        if (view instanceof android.view.ViewGroup group) for (int i=0;i<group.getChildCount();i++) attachExistingMap(group.getChildAt(i));
    }
    private void discard(java.util.List<io.github.libxposed.api.XposedInterface.HookHandle> handles) {
        for (var handle:handles) try { handle.unhook(); }
        catch (RuntimeException | io.github.libxposed.api.error.HookFailedError error) { report("Own hook rollback unavailable",error); }
    }


    void voiceDebug(String event) {
        debug(DebugFeature.VOICE,()->event);
    }

    boolean debugging(DebugFeature feature){return diagnostics.enabled(feature);}
    void debug(DebugFeature feature,java.util.function.Supplier<String> event){diagnostics.event(feature,event);}
    void debug(DebugFeature feature,String event){diagnostics.event(feature,()->event);}
    private void debugSnapshot(DebugFeature feature){
        debug(feature,()->"snapshot settings="+settingsReady+" navigation="+navigationReady+" details="+detailsReady+" markers="+(markers!=null));
        if(engine!=null)engine.debugSnapshot(feature);
    }
    void report(DebugFeature feature,String stage,Throwable error){
        debug(feature,()->DiagnosticLog.failure(stage,error));report(stage,error);
    }

    synchronized void report(String stage, Throwable error) {
        // Never log reflection arguments, route vertices, addresses, account or navigation content.
        while (error instanceof java.lang.reflect.InvocationTargetException && error.getCause() != null) error = error.getCause();
        if (errors.add(stage)) {
            StackTraceElement[] frames = error.getStackTrace();
            String source = frames.length == 0 ? "" : " at " + frames[0].getClassName() + "." + frames[0].getMethodName();
            String detail=error instanceof ReflectiveOperationException ? ": "+error.getMessage() : "";
            log(Log.WARN, "CleverMap", stage + " [" + error.getClass().getSimpleName() + source + detail + "]");
        }
    }
}
