package tw.orstudio.clevermap;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Ephemeral route state only. Route coordinates never enter HTTP, storage or logs. */
final class RouteEngine {
    record Snapshot(boolean active, boolean pending, boolean failed, List<RouteMatcher.Hit> hits) {}
    private final Host host;
    private final Settings settings;
    private final ModuleEntry module;
    private final CameraRepository repository;
    private final AdaptiveLocation adaptive;
    private static ExecutorService worker(String name) {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1), r -> {
            Thread thread = new Thread(r, name); thread.setDaemon(true); return thread;
        }, new ThreadPoolExecutor.DiscardOldestPolicy());
    }
    private final ExecutorService worker = worker("CleverMap route"), previewWorker = worker("CleverMap preview");
    private final ExecutorService heightWorker=worker("CleverMap height");
    private final RoadHeightSession heightSession=new RoadHeightSession();
    private RoadHeightSession.Status heightResult=RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.INACTIVE);
    private long heightTicket,heightGeneration=Long.MIN_VALUE,heightSequence=-1,heightProgressAt=-1;
    private RoadHeightModel heightModel;
    private RouteMatcher.Index heightGeometry;
    private Snapshot heightRoute;
    private double heightAlong;
    private RouteMatcher.Hit heightTarget;
    private AegisData.Entry heightSource;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Snapshot snapshot = new Snapshot(false, false, false, List.of());
    private volatile List<RouteMatcher.Hit> previewHits = List.of();
    private volatile RoadAreas.Result roadResult=new RoadAreas.Result(List.of(),Map.of());
    private volatile RoadAreas.Result previewRoadResult=new RoadAreas.Result(List.of(),Map.of());
    private volatile List<RouteMatcher.Camera> roadData=List.of(),previewRoadData=List.of();
    private volatile RouteMatcher.Index geometry;
    private volatile Set<RouteMatcher.Hit> junctionHits=Set.of();
    private volatile double progress;
    private volatile Object nextStep;
    private volatile List<IntervalData.Match> intervalMatches=List.of();
    private volatile List<IntervalData.Match> previewIntervalMatches=List.of();
    private final IntervalSession intervalSession=new IntervalSession();
    private volatile long progressSampled=-1,speedSampled=-1;
    private volatile float nativeIntervalSpeed=-1;
    private volatile MarkerAppearance.Motion markerMotion=MarkerAppearance.Motion.UNKNOWN;
    private volatile int mapSurface;
    private volatile TravelMode navigationMode=TravelMode.UNKNOWN, previewMode=TravelMode.UNKNOWN;
    private WeakReference<Object> stepModel = new WeakReference<>(null);
    private Object currentRoute, previewLine;
    private volatile long generation, previewGeneration;
    private boolean navigationActive;
    private List<RouteMatcher.Camera> previousData = List.of();
    private int matchingSettings=Integer.MIN_VALUE;
    private Runnable mapRefresh = () -> {};
    private Runnable alertRefresh = () -> {};
    private Runnable hudRefresh = () -> {};
    private boolean refreshPosted, detailsDirty;

    RouteEngine(Context context, Host host, Settings settings, ModuleEntry module) {
        this.host = host; this.settings = settings; this.module = module;
        repository = new CameraRepository(context, settings, module);
        adaptive=new AdaptiveLocation(context.getApplicationContext(),settings,module,this::locationInput,()->alertRefresh.run());
        adaptive.observer(this::refreshHeight);
        settings.heightAssessment(this::heightAssessment);
        repository.setListener(() -> {
            settings.refreshData(repository);
            synchronized (this) {
                if (previousData != repository.cameras()) {
                    settingsChanged();
                }
            }
        });
    }

    CameraRepository repository() { return repository; }
    int cameraCount() { return repository.ready() ? repository.cameras().size() : -1; }
    Snapshot snapshot() { return navigationMode.enabled()?snapshot:new Snapshot(false,false,false,List.of()); }
    private boolean enforcementMode(){return mapSurface==2?previewMode.enabled():navigationMode.enabled();}
    boolean detailsMode(){return navigationMode.enabled() && (mapSurface!=2 || previewMode.enabled());}
    boolean navigationMapVisible() { return mapSurface==3 && navigationMode.enabled(); }
    double progress() { return progress; }
    boolean junction(RouteMatcher.Hit hit){return junctionHits.contains(hit);}
    private AdaptiveLocationPolicy.Input locationInput() {
        var state=snapshot;long now=android.os.SystemClock.elapsedRealtime();
        boolean active=settings.enabled()&&settings.adaptiveLocation()&&state.active&&!state.pending&&!state.failed&&mapSurface!=2&&navigationMode.enabled();
        var hit=active?NavigationHudModel.nearest(state.hits(),progress):null;
        String target=hit==null?"":hit.camera().id()+"@"+Double.toHexString(hit.fromStartMeters());
        return new AdaptiveLocationPolicy.Input(generation,active,target,hit==null?Double.NaN:hit.fromStartMeters()-progress,
                progress,progressSampled,nativeIntervalSpeed,speedSampled);
    }
    long progressSampledAt(){return progressSampled;}
    void debugSnapshot(DebugFeature feature){
        long now=android.os.SystemClock.elapsedRealtime();Snapshot state=snapshot;
        module.debug(feature,()->switch(feature){
            case AEGIS,OFFICIAL_DATA->repository.diagnostic(feature);
            case SOURCE_SELECTION->"selection total="+repository.cameras().size()+" selected="+settings.selected(repository.cameras()).size()+" key="+settings.matchingKey();
            case ROUTE,DIRECTION->"route generation="+generation+" active="+state.active()+" pending="+state.pending()+" failed="+state.failed()+" hits="+state.hits().size()+" directionFilter="+settings.direction()+" progressAgeMs="+(progressSampled<0?-1:now-progressSampled);
            case ROAD_AREAS->"road-context matched="+roadResult.count(RoadAreas.Decision.MATCHED)+" excluded="+roadResult.count(RoadAreas.Decision.DIFFERENT_ROAD)+" unknown="+roadResult.count(RoadAreas.Decision.UNKNOWN);
            case MARKERS,MARKER_STYLE->"markers enabled="+settings.markers()+" hits="+mapHits().size()+" surface="+mapSurface+" speedAgeMs="+(speedSampled<0?-1:now-speedSampled);
            case ROUTE_DETAILS,POINT_DETAILS->"details enabled="+settings.details()+" availableHits="+state.hits().size();
            case HUD->"capsule enabled="+settings.hudCapsule()+" displayMeters="+settings.hudDisplayDistance()+" navigationVisible="+navigationMapVisible();
            case VOICE->"voice enabled="+settings.alerts()+" saySpeed="+settings.saySpeed()+" sayState="+settings.sayState()+" sayPassed="+settings.sayPassed();
            case CHIMES->"chimes speed="+settings.chimes(RouteMatcher.Kind.SPEED)+" technology="+settings.chimes(RouteMatcher.Kind.TECHNOLOGY)+" section="+settings.chimes(RouteMatcher.Kind.SECTION)+" tone="+settings.tone().code();
            case SPEECH_RATE->"speechRate selected="+settings.speechRate().code+" voiceEnabled="+settings.alerts();
            case INTERVAL->"interval estimate="+settings.intervalEstimate()+" state="+intervalSnapshot().phase()+" sourceZones="+repository.intervals().size();
            case INTERVAL_PATH->"interval path="+settings.intervalRange()+" matchedZones="+intervalMatches.size();
            case LOCATION->"experimentalLocation enabled="+settings.adaptiveLocation()+" status="+adaptive.status();
            case CAR->"car routeActive="+state.active()+" hits="+carMapHits().size();
            case SETTINGS,COMPATIBILITY->"settings enabled="+settings.enabled()+" surface="+mapSurface+" loaded="+repository.ready();
        });
    }
    int reminderPollMillis(){return adaptive==null?250:adaptive.reminderMillis();}
    String locationSummary(){return settings.adaptiveSummary(adaptive.status());}
    String heightSummary(){return settings.heightSummary(adaptive.status());}
    private boolean heightActive() {
        var state=snapshot;
        return settings.enabled()&&settings.adaptiveLocation()&&navigationMode.enabled()&&mapSurface!=2
                &&state.active&&!state.pending&&!state.failed&&geometry!=null&&adaptive.status().observing();
    }
    synchronized RoadHeightSession.Status heightAssessment() {
        if(!heightActive())return RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.INACTIVE);
        var fixes=adaptive.status().fixes();
        long now=android.os.SystemClock.elapsedRealtime();
        if(HeightEvidence.status(fixes)==HeightEvidence.Status.STALE||progressSampled<0||now<progressSampled||now-progressSampled>3000)
            return RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.STALE);
        if(!heightInputsMatch(fixes.unique()))return RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.LOADING);
        return heightResult;
    }
    private boolean heightInputsMatch(long sequence) {
        return heightGeneration==generation&&heightSequence==sequence&&heightProgressAt==progressSampled
                &&heightAlong==progress&&heightModel==repository.roadHeight()&&heightGeometry==geometry&&heightRoute==snapshot
                &&roadData==repository.cameras()&&heightSource==repository.heightCameraSource(heightTarget);
    }
    private synchronized void refreshHeight() {
        if(!heightActive()) {
            heightTicket++;heightGeneration=Long.MIN_VALUE;heightSequence=-1;heightGeometry=null;heightModel=null;heightRoute=null;
            heightTarget=null;heightSource=null;
            heightResult=RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.INACTIVE);return;
        }
        if(roadData!=repository.cameras())return;
        var fix=adaptive.status().fixes();var model=repository.roadHeight();var route=geometry;
        if(heightInputsMatch(fix.unique()))return;
        long ticket=++heightTicket,token=generation,at=progressSampled;double along=progress;
        var target=NavigationHudModel.nearest(snapshot.hits(),along);long now=android.os.SystemClock.elapsedRealtime();
        var source=repository.heightCameraSource(target);
        heightGeneration=token;heightSequence=fix.unique();heightProgressAt=at;heightModel=model;heightGeometry=route;heightRoute=snapshot;
        heightAlong=along;heightTarget=target;heightSource=source;
        heightResult=RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.LOADING);
        heightWorker.execute(()->{
            RoadHeightSession.Status result;
            try{result=heightSession.evaluateStatus(model,fix,route,token,along,at,now,target,source);}
            catch(RuntimeException error){result=RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.NO_MODEL);}
            var evaluated=result;
            main.post(()->{
                synchronized(this){
                    if(ticket!=heightTicket||!heightActive()||!heightInputsMatch(adaptive.status().fixes().unique()))return;
                    heightResult=evaluated;
                }
                settings.refreshAdaptive(adaptive.status());
                module.debug(DebugFeature.LOCATION,()->"height-road "+evaluated.assessment()+" cameraContext="+evaluated.cameraContext()
                        +" geometryAvailable="+model.available()+" publicationCoherent="+model.publicationCoherent);
            });
        });
    }
    RoadAreas.Decision roadDecision(RouteMatcher.Camera camera) {
        Snapshot state=snapshot;
        RoadAreas.Result result=mapSurface==2?previewRoadResult:state.active&&!state.pending&&!state.failed?roadResult:null;
        if(result==null||(mapSurface==2?previewRoadData:roadData)!=repository.cameras())return RoadAreas.Decision.UNKNOWN;
        RoadAreas.Decision found=null;
        for(var entry:result.decisions().entrySet())if(entry.getKey().camera().equals(camera)) {
            if(found!=null&&found!=entry.getValue())return RoadAreas.Decision.UNKNOWN;found=entry.getValue();
        }
        return found==null?RoadAreas.Decision.UNKNOWN:found;
    }
    void speedSample(float speed,long sampled){nativeIntervalSpeed=Float.isFinite(speed)&&speed>=0?speed:-1;speedSampled=nativeIntervalSpeed>=0?sampled:-1;markerMotion=new MarkerAppearance.Motion(speed,sampled,generation);}
    MarkerAppearance.Motion markerMotion(boolean car,long now) {
        Snapshot state=snapshot;
        return MarkerAppearance.eligible(markerMotion,generation,state.active&&!state.pending&&!state.failed&&(car||mapSurface==3),now);
    }
    IntervalSession.Snapshot intervalSnapshot(){return intervalSession.snapshot(android.os.SystemClock.elapsedRealtime());}
    List<IntervalData.Match> intervalRanges(){return !enforcementMode()?List.of():mapSurface==2?previewIntervalMatches:mapSurface==3&&snapshot.active&&!snapshot.pending&&!snapshot.failed?intervalMatches:List.of();}
    boolean intervalPassed(IntervalData.Match match){return mapSurface==3 && progress>match.end();}
    String intervalFor(RouteMatcher.Camera camera) {
        var state=intervalSnapshot();
        return state.match()!=null && state.match().zone().id().equals(EnforcementData.pairId(camera))?settings.intervalSummary(state):"";
    }
    private final Runnable intervalTick=()->refreshView();
    private String intervalDecision="";
    private long intervalDiagnosticAt;
    private void updateIntervals() {
        long now=android.os.SystemClock.elapsedRealtime();IntervalSession.Snapshot current;
        synchronized(this){var state=snapshot();intervalSession.update(generation,settings.intervalEstimate()&&state.active&&!state.pending&&!state.failed,progress,progressSampled,speedSampled,now,intervalMatches,nativeIntervalSpeed);current=intervalSession.snapshot(now);}
        settings.refreshInterval(current);
        String decision="route="+generation+" zones="+intervalMatches.size()+" phase="+current.phase()+" reason="+current.reason();
        if(settings.debugging(DebugFeature.INTERVAL)&&(!decision.equals(intervalDecision) || current.phase()==IntervalSession.Phase.TRACKING && now-intervalDiagnosticAt>=5000)){
            module.debug(DebugFeature.INTERVAL,"interval "+decision+" elapsedMs="+current.elapsedMillis()+" averageKph="+(Double.isFinite(current.averageKph())?Math.round(current.averageKph()*10)/10.0:"UNAVAILABLE"));
            intervalDecision=decision;intervalDiagnosticAt=now;
        }
        if(!settings.debugging(DebugFeature.INTERVAL))intervalDecision="";
        main.removeCallbacks(intervalTick);
        if(current.phase()==IntervalSession.Phase.TRACKING || current.phase()==IntervalSession.Phase.COMPLETE)main.postDelayed(intervalTick,1000);
    }
    void setMapRefresh(Runnable callback) { mapRefresh = callback; }
    void setAlertRefresh(Runnable callback) { alertRefresh=callback; }
    void setHudRefresh(Runnable callback) { hudRefresh=callback; }
    long generation() { return generation; }
    List<RouteMatcher.Hit> mapHits() {
        if (!settings.enabled() || !settings.markers() || !enforcementMode()) return List.of();
        if (mapSurface == 2) return previewHits;
        if (mapSurface == 1) return List.of();
        return snapshot.active && !snapshot.pending && !snapshot.failed ? snapshot.hits : List.of();
    }
    boolean isPassed(RouteMatcher.Hit hit) { return mapSurface != 2 && hit.fromStartMeters() < progress - 15; }
    List<RouteMatcher.Hit> carMapHits() {
        Snapshot value=snapshot;
        return settings.enabled()&&settings.markers()&&navigationMode.enabled()&&value.active&&!value.pending&&!value.failed?value.hits:List.of();
    }
    boolean carIsPassed(RouteMatcher.Hit hit){return hit.fromStartMeters()<progress-15;}
    List<IntervalData.Match> carIntervalRanges(){Snapshot value=snapshot;return settings.enabled()&&navigationMode.enabled()&&value.active&&!value.pending&&!value.failed?intervalMatches:List.of();}
    boolean carIntervalPassed(IntervalData.Match match){return progress>match.end();}

    synchronized void stop() {
        module.debug(DebugFeature.ROUTE,()->"stop generation="+generation+" hadRoute="+(currentRoute!=null));
        navigationActive = false; currentRoute = null; nextStep = null; progress = 0;
        navigationMode=TravelMode.UNKNOWN;
        progressSampled=-1;speedSampled=-1;intervalMatches=List.of();
        generation++; geometry = null;junctionHits=Set.of();
        roadResult=new RoadAreas.Result(List.of(),Map.of());
        snapshot = new Snapshot(false, false, false, List.of());
        refreshView();
    }

    synchronized void capture(Object state, boolean confirmedGuidance) throws ReflectiveOperationException {
        if (confirmedGuidance) navigationActive = true;
        if (!navigationActive) return;
        Object routes=host.selectedRoutes.invoke(state);
        TravelMode mode=TravelMode.of(host.routeListMode.invoke(routes));
        boolean modeChanged=navigationMode!=mode;
        navigationMode=mode;
        if(modeChanged)module.debug(DebugFeature.ROUTE,"navigation travelMode="+mode);
        Class<?> stateType = host.cls("bmgp");
        if (host.field(stateType, "g", boolean.class).getBoolean(state)
                || host.field(stateType, "h", boolean.class).getBoolean(state)) {
            if (currentRoute == null && snapshot.pending() && !modeChanged) return;
            currentRoute = null; generation++; geometry = null;junctionHits=Set.of();
            roadResult=new RoadAreas.Result(List.of(),Map.of());
            snapshot = new Snapshot(true, true, false, List.of()); refreshView(); return;
        }
        Object guidance = host.method(stateType, "e", host.cls("blvb")).invoke(state);
        double before = progress;
        double meters = host.field(host.cls("blvb"), "l", double.class).getDouble(guidance);
        progress = Double.isFinite(meters) ? Math.max(0, meters) : 0;
        progressSampled=android.os.SystemClock.elapsedRealtime();
        if(settings.debugging(DebugFeature.ROUTE))module.debug(DebugFeature.ROUTE,()->"progress generation="+generation+" meters="+Math.round(progress)+" active="+navigationActive);
        nextStep = host.field(host.cls("blvb"), "d", host.cls("ycx")).get(guidance);
        Object route = host.selectedRoute.invoke(routes);
        if (route == null) { stop(); return; }
        if (TravelMode.of(host.routeMode.get(route))!=mode) {
            navigationMode=TravelMode.UNKNOWN;modeChanged=true;
        }
        Object line = host.polyline.get(route);
        if (line != currentRoute || modeChanged) { currentRoute = line; geometry = null; queue(); }
        // bmsm.d already notifies its native step model after this hook.
        else if (Double.compare(before, progress) != 0) refreshView(false);
    }

    synchronized void captureMap(Object state, MapHost map) throws ReflectiveOperationException {
        Object surface = map.optionalValue.invoke(map.surface.get(state));
        int nextSurface = surface != null && (boolean) map.surfaceContains.invoke(surface, map.directions) ? 2
                : surface != null && (boolean) map.surfaceContains.invoke(surface, map.navigation) ? 3 : 1;
        boolean surfaceChanged = mapSurface != nextSurface;
        mapSurface = nextSurface;
        module.debug(DebugFeature.ROUTE,"Map surface observed: " + nextSurface);
        Object selected = map.optionalValue.invoke(map.route.get(state));
        TravelMode mode=nextSurface==2&&selected!=null?TravelMode.of(map.travelMode.invoke(selected)):TravelMode.UNKNOWN;
        boolean modeChanged=previewMode!=mode;
        previewMode=mode;
        if(modeChanged)module.debug(DebugFeature.ROUTE,"preview travelMode="+mode);
        Object line = nextSurface == 2 && selected != null && map.routeVisible.getBoolean(selected)
                ? map.selectedLine.get(selected) : null;
        if (line != null) module.debug(DebugFeature.ROUTE,"Selected preview polyline captured");
        boolean lineChanged = line != previewLine;
        if (lineChanged || modeChanged || surfaceChanged) { previewLine = line; queuePreview(); }
        if (surfaceChanged || lineChanged || modeChanged) refreshView();
    }

    synchronized void settingsChanged() {
        int next=settings.matchingKey();
        if(next!=matchingSettings || previousData!=repository.cameras()) {
            matchingSettings=next;previousData=repository.cameras();queue();queuePreview();
        }
        // Voice, mode, tone, diagnostics and visual-only preferences must not erase completed alerts.
        refreshView();
    }

    private synchronized void queue() {
        long token = ++generation;
        junctionHits=Set.of();
        intervalMatches=List.of();
        roadResult=new RoadAreas.Result(List.of(),Map.of());
        if (!navigationActive || currentRoute == null || !settings.enabled() || !navigationMode.enabled()) {
            snapshot = new Snapshot(false, false, false, List.of()); refreshView(); return;
        }
        snapshot = new Snapshot(true, true, false, List.of()); refreshView();
        if (!repository.ready()) return;
        Object route = currentRoute;
        RouteMatcher.Index cached = geometry;
        List<RouteMatcher.Camera> data=repository.cameras();
        RoadAreas.Catalog areas=repository.roadAreas(data);
        List<RouteMatcher.Camera> cameras = repository.vehicleProfiles().select(data,settings.selected(data),navigationMode);
        module.debug(DebugFeature.SOURCE_SELECTION,()->"selection navigation total="+data.size()+" selected="+cameras.size()+" flags="+settings.matchingKey());
        List<IntervalData.Zone> selectedZones=IntervalData.select(repository.intervals(),cameras);
        boolean filter = settings.direction();
        worker.execute(() -> {
            try {
                synchronized (this) { if (token != generation) return; }
                BooleanSupplier cancelled = () -> token != generation;
                RouteMatcher.Index index = cached != null ? cached : new RouteMatcher.Index(points(route, cancelled), cancelled);
                RoadAreas.Result roads=RoadAreas.match(index,matchCandidates(index,cameras,filter,cancelled),areas,cancelled);
                List<RouteMatcher.Hit> hits=roads.hits();
                Set<RouteMatcher.Hit> junctions=JunctionSpeech.confirmed(index,hits);
                List<IntervalData.Match> zones=IntervalData.match(index,selectedZones,filter,cancelled);
                synchronized (this) {
                    if (token != generation || !navigationActive || repository.cameras()!=data) return;
                    geometry = index;
                    roadData=data;roadResult=roads;
                    junctionHits=junctions;
                    intervalMatches=zones;
                    snapshot = new Snapshot(true, false, false, hits);
                }
                roadDebug("navigation",token,roads);
                module.debug(DebugFeature.ROUTE,()->"matched navigation generation="+token+" vertices="+index.size()+" hits="+hits.size()+" zones="+zones.size()+" junctions="+junctions.size());
                module.debug(DebugFeature.DIRECTION,()->"filter navigation generation="+token+" enabled="+filter+" input="+cameras.size()+" retainedAfterRoads="+hits.size());
                refreshView();
            } catch (CancellationException ignored) {
                // Superseded routes must not occupy the worker or replace newer results.
            } catch (Exception error) {
                synchronized (this) { if (token != generation) return; snapshot = new Snapshot(true, false, true, List.of()); }
                module.report(DebugFeature.ROUTE,"Route extraction or camera matching unavailable", error); refreshView();
            }
        });
    }

    private synchronized void queuePreview() {
        long token = ++previewGeneration;
        previewHits = List.of();
        previewIntervalMatches=List.of();
        previewRoadResult=new RoadAreas.Result(List.of(),Map.of());
        if (previewLine == null || mapSurface != 2 || !settings.enabled() || !repository.ready() || !previewMode.enabled()) return;
        Object line = previewLine;
        List<RouteMatcher.Camera> data=repository.cameras();
        RoadAreas.Catalog areas=repository.roadAreas(data);
        List<RouteMatcher.Camera> cameras = repository.vehicleProfiles().select(data,settings.selected(data),previewMode);
        module.debug(DebugFeature.SOURCE_SELECTION,()->"selection preview total="+data.size()+" selected="+cameras.size()+" flags="+settings.matchingKey());
        List<IntervalData.Zone> selectedZones=IntervalData.select(repository.intervals(),cameras);
        boolean filter = settings.direction();
        previewWorker.execute(() -> {
            try {
                synchronized (this) { if (token != previewGeneration) return; }
                BooleanSupplier cancelled = () -> token != previewGeneration;
                RouteMatcher.Index index = new RouteMatcher.Index(points(line, cancelled), cancelled);
                RoadAreas.Result roads=RoadAreas.match(index,matchCandidates(index,cameras,filter,cancelled),areas,cancelled);
                List<RouteMatcher.Hit> hits=roads.hits();
                List<IntervalData.Match> zones=IntervalData.match(index,selectedZones,filter,cancelled);
                module.debug(DebugFeature.ROUTE,hits.isEmpty() ? "Preview matched no published camera candidates" : "Preview matched published camera candidates");
                synchronized (this) { if (token != previewGeneration || mapSurface != 2 || repository.cameras()!=data) return; previewRoadData=data;previewRoadResult=roads;previewHits = hits;previewIntervalMatches=zones; }
                roadDebug("preview",token,roads);
                module.debug(DebugFeature.ROUTE,()->"matched preview generation="+token+" vertices="+index.size()+" hits="+hits.size()+" zones="+zones.size());
                module.debug(DebugFeature.DIRECTION,()->"filter preview generation="+token+" enabled="+filter+" input="+cameras.size()+" retainedAfterRoads="+hits.size());
                refreshView(false);
            } catch (CancellationException ignored) {
                // A new selected preview has priority over stale work.
            } catch (Exception error) { if (token == previewGeneration) module.report(DebugFeature.ROUTE,"Preview route matching unavailable", error); }
        });
    }

    private void roadDebug(String surface,long token,RoadAreas.Result result) {
        module.debug(DebugFeature.ROAD_AREAS,"road-context "+surface+" generation="+token+" raw="+result.decisions().size()+" matched="+result.count(RoadAreas.Decision.MATCHED)
                +" excluded="+result.count(RoadAreas.Decision.DIFFERENT_ROAD)+" unknown="+result.count(RoadAreas.Decision.UNKNOWN));
        if(settings.debugging(DebugFeature.ROAD_AREAS))for(var entry:result.decisions().entrySet())if(RoadContext.known(entry.getKey().camera()))
            module.debug(DebugFeature.ROAD_AREAS,"road-context "+surface+" generation="+token+" candidate="+entry.getKey().camera().id()+" decision="+entry.getValue());
    }
    private List<RouteMatcher.Hit> matchCandidates(RouteMatcher.Index index,List<RouteMatcher.Camera> cameras,boolean filter,BooleanSupplier cancelled) {
        java.util.function.Consumer<RouteMatcher.DirectionEvent> observer=settings.debugging(DebugFeature.DIRECTION)
                ? value->module.debug(DebugFeature.DIRECTION,()->"segment site="+value.id()+" filter="+filter+" accepted="+value.accepted()+" heading="+Math.round(value.heading())):null;
        return EnforcementData.match(index,cameras,30,filter,cancelled,observer);
    }

    private List<RouteMatcher.Point> points(Object line, BooleanSupplier cancelled) throws ReflectiveOperationException {
        List<?> vertices = (List<?>) host.getPoints.invoke(line);
        if (vertices.size() < 2 || vertices.size() > 100000) throw new IllegalArgumentException("Unsupported route geometry");
        List<RouteMatcher.Point> points = new ArrayList<>(vertices.size());
        for (Object vertex : vertices) {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            points.add(new RouteMatcher.Point((double) host.latitude.invoke(vertex), (double) host.longitude.invoke(vertex)));
        }
        return List.copyOf(points);
    }

    double stepDistance(Object raw, double minimum) throws ReflectiveOperationException {
        if (raw == null) return Double.NaN;
        RouteMatcher.Index route = geometry;
        if (route == null || snapshot.pending()) return Double.NaN;
        int vertex = host.stepVertex.getInt(raw);
        Object coordinate = host.stepCoordinate.get(raw);
        if (coordinate == null) return Double.NaN;
        RouteMatcher.Point point = new RouteMatcher.Point((double) host.latitude.invoke(coordinate), (double) host.longitude.invoke(coordinate));
        if (vertex >= 0 && vertex < route.size() && route.meters(vertex) >= minimum - 1
                && RouteMatcher.distance(point, route.point(vertex)) <= 75) return route.meters(vertex);
        return route.position(point, minimum, 75);
    }

    double firstStepDistance() throws ReflectiveOperationException { return stepDistance(nextStep, progress - 15); }
    synchronized void rememberViewModel(Object model) { stepModel = new WeakReference<>(model); }
    private void refreshView() { refreshView(true); }
    private synchronized void refreshView(boolean details) {
        detailsDirty |= details;
        if (refreshPosted) return;
        refreshPosted = true;
        main.post(() -> {
            Object model;
            synchronized (this) {
                model = detailsDirty ? stepModel.get() : null;
                detailsDirty = false; refreshPosted = false;
            }
            updateIntervals();
            adaptive.refresh();
            mapRefresh.run();
            alertRefresh.run();
            hudRefresh.run();
            if (model == null) return;
            try { host.notifyModel.invoke(host.cls("bhfu").getConstructor().newInstance(), model); }
            catch (ReflectiveOperationException error) { module.report(DebugFeature.ROUTE,"Route detail refresh unavailable", error); }
        });
    }

    String statusText() {
        if (!settings.enabled()) return settings.text(R.string.status_disabled);
        Snapshot state = snapshot;
        if (!state.active) return settings.text(R.string.status_idle);
        if (state.pending) return settings.text(R.string.status_pending);
        if (state.failed) return settings.text(R.string.status_failed);
        return settings.text(R.string.status_ready, state.hits.size());
    }

    String detailsText() {
        Snapshot state = snapshot;
        return state.pending || state.failed ? statusText() : settings.text(R.string.no_candidates);
    }
}
