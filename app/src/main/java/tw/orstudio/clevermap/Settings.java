package tw.orstudio.clevermap;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import java.lang.reflect.Proxy;
import java.lang.ref.WeakReference;

final class Settings {
    static final String ENABLED = "enabled", DETAILS = "route_details", DIRECTION = "direction_filter",
            AUTO_UPDATE = "auto_update", MARKERS = "map_markers", SPEED = "kind_speed",
            TECHNOLOGY = "kind_technology", SECTION = "kind_section";
    final SharedPreferences values;
    private final Resources moduleResources;
    private Resources text;
    private final Host host;
    private final Runnable changed;
    private final java.util.Map<String,WeakReference<Object>> dataRows = new java.util.LinkedHashMap<>();
    private WeakReference<Object> intervalRow = new WeakReference<>(null);
    private String intervalRowSummary="";
    private WeakReference<Object> adaptiveRow=new WeakReference<>(null);
    private String adaptiveRowSummary="";
    private WeakReference<Object> heightRow=new WeakReference<>(null);
    private String heightRowSummary="";
    private java.util.function.Supplier<RoadHeightSession.Status> heightAssessment=()->RoadHeightSession.Status.unknown(RoadHeightAssessment.Reason.INACTIVE);
    void heightAssessment(java.util.function.Supplier<RoadHeightSession.Status> value){heightAssessment=value;}
    private boolean navigationAvailable,detailsAvailable,markersAvailable;
    private AlertPreferences alertPreferences;
    private boolean alertsAvailable;
    private boolean chimesAvailable;
    private DiagnosticLog diagnostics;
    private java.util.function.Consumer<DebugFeature> debugChanged=feature->{};
    void diagnostics(DiagnosticLog log,java.util.function.Consumer<DebugFeature> changed){diagnostics=log;debugChanged=changed;}
    boolean debugging(DebugFeature feature){return values.getBoolean(feature.key(),false);}
    void trace(DebugFeature feature,java.util.function.Supplier<String> event){if(diagnostics!=null)diagnostics.event(feature,event);}
    void preferenceChanged(String key,String value,DebugFeature feature){
        trace(DebugFeature.SETTINGS,()->"selection key="+key+" value="+value);
        trace(feature,()->"configuration key="+key+" value="+value);
    }
    static final int[] DEFAULT_DISTANCES={800,400,150};
    static String distanceKey(RouteMatcher.Kind kind,int stage){return "alert_"+kind.name().toLowerCase(java.util.Locale.ROOT)+"_"+stage;}
    boolean alerts(){return alertsAvailable && values.getBoolean("voice_alerts",false);}
    boolean saySpeed(){return values.getBoolean("alert_say_speed",true);}
    boolean sayState(){return values.getBoolean("alert_say_state",true);}
    boolean sayPassed(){return values.getBoolean("alert_say_passed",false);}
    boolean voiceDebug(){return values.getBoolean("alert_debug",false);}
    SpeechRate speechRate(){return SpeechRate.selected(values.getString("voice_rate","1"));}
    boolean intervalEstimate(){return enabled()&&values.getBoolean(SECTION,true)&&values.getBoolean("interval_estimate",false);}
    boolean intervalRange(){return enabled()&&markers()&&values.getBoolean(SECTION,true)&&values.getBoolean("interval_range",false);}
    SpeechMode speechMode(String sound){return SpeechMode.active(values.getBoolean("alert_mixed",true),values.getBoolean("alert_single",true),sound);}
    static String chimeKey(RouteMatcher.Kind kind){return kind==RouteMatcher.Kind.SPEED?"alert_chimes":"alert_chimes_"+kind.name().toLowerCase(java.util.Locale.ROOT);}
    static String toneKey(RouteMatcher.Kind kind){return kind==RouteMatcher.Kind.SPEED?"alert_chime_tone":"alert_chime_tone_"+kind.name().toLowerCase(java.util.Locale.ROOT);}
    boolean chimes(RouteMatcher.Kind kind){return chimesAvailable && values.getBoolean(chimeKey(kind),true);}
    ProximityTone tone(RouteMatcher.Kind kind){return ProximityTone.selected(values.getString(toneKey(kind),values.getString("alert_chime_tone","1")));}
    boolean chimes(){return chimes(RouteMatcher.Kind.SPEED);}
    ProximityTone tone(){return tone(RouteMatcher.Kind.SPEED);}
    void enableAlerts(boolean sounds,java.util.function.BiConsumer<Context,ProximityTone> preview)throws ReflectiveOperationException {alertPreferences=new AlertPreferences(host,this,changed,preview);alertsAvailable=true;chimesAvailable=sounds;}
    int[] alertDistances(RouteMatcher.Kind kind) {
        if(!values.getBoolean("alert_kind_"+kind.name(),true))return new int[0];
        int[] distances=new int[3];
        for(int i=0;i<3;i++)try {distances[i]=Integer.parseInt(values.getString(distanceKey(kind,i),Integer.toString(DEFAULT_DISTANCES[i])));}
        catch(NumberFormatException ignored){distances[i]=0;}
        return AlertPolicy.thresholds(distances);
    }

    Settings(Context context, Resources moduleResources, Host host, Runnable changed) {
        values = context.getSharedPreferences("clevermap.settings", Context.MODE_PRIVATE);
        if(!values.contains("alert_mixed") || !values.contains("alert_single")) {
            var migration=values.edit();
            if(!values.contains("alert_mixed"))migration.putBoolean("alert_mixed",SpeechMode.migratedMixed(values.getString("alert_speech_mode","mixed")));
            // The previous mixed option already supported alerts-only gaps; preserve that behavior.
            if(!values.contains("alert_single"))migration.putBoolean("alert_single",true);
            migration.apply();
        }
        this.moduleResources = moduleResources;
        useConfiguration(context);
        this.host = host;
        this.changed = changed;
    }

    boolean enabled() { return values.getBoolean(ENABLED, true); }
    boolean details() { return values.getBoolean(DETAILS, true); }
    boolean direction() { return values.getBoolean(DIRECTION, true); }
    boolean autoUpdate() { return values.getBoolean(AUTO_UPDATE, true); }
    boolean aegisPrimary() {return values.getBoolean("aegis_primary",true);}
    boolean markers() { return values.getBoolean(MARKERS, true); }
    int hudDisplayDistance(){return NavigationHudModel.displayDistance(values.getString("hud_display_distance","1000"));}
    boolean hudCapsule(){return values.getBoolean("hud_capsule",true);}
    boolean adaptiveLocation(){return values.getBoolean("adaptive_location",true);}
    int matchingKey() {
        int bits=0;
        for(String key:new String[]{ENABLED,DIRECTION,SPEED,TECHNOLOGY,SECTION,"aegis_primary","aegis_moving"})bits=(bits<<1)|(values.getBoolean(key,true)?1:0);
        return bits;
    }
    void compatibility(boolean navigation,boolean details,boolean markers) {navigationAvailable=navigation;detailsAvailable=details;markersAvailable=markers;}
    java.util.List<RouteMatcher.Camera> selected(java.util.List<RouteMatcher.Camera> cameras) {
        boolean speed = values.getBoolean(SPEED, true), tech = values.getBoolean(TECHNOLOGY, true), section = values.getBoolean(SECTION, true);
        boolean moving=values.getBoolean("aegis_moving",true);
        return EnforcementData.select(cameras, speed, tech, section).stream().filter(c->moving||AegisData.movingType(c)==0).collect(java.util.stream.Collectors.toList());
    }
    String text(int id, Object... args) { return text.getString(id, args); }
    android.graphics.drawable.Drawable enforcementIcon() {
        android.graphics.drawable.Drawable icon=text.getDrawable(R.drawable.festerblitzer,null).mutate();
        icon.setTint(text.getColor(R.color.enforcement_icon,null));
        return icon;
    }
    android.graphics.drawable.Drawable badgeIcon(NavigationHudModel.EnforcementIcon kind) {
        int id=switch(kind) {
            case DISTANCE->R.drawable.enforcement_distance;
            case FIXED->R.drawable.festerblitzer;
            case FREQUENT->R.drawable.mobilerblitzer;
            case SECTION->R.drawable.sectioncontrol;
            case TECHNOLOGY->R.drawable.festerblitzer;
            case RED_LIGHT->R.drawable.enforcement_red_light;
            case LEFT_TURN->R.drawable.enforcement_left_turn;
            case PARKING->R.drawable.enforcement_parking;
            case NOISE->R.drawable.enforcement_noise;
            case VIDEO->R.drawable.enforcement_video;
        };
        return text.getDrawable(id,null).mutate();
    }
    @SuppressWarnings("deprecation")
    android.graphics.drawable.Drawable mapIcon(NavigationHudModel.EnforcementIcon kind,Resources hostResources) {
        int id=switch(kind) {
            case DISTANCE->R.drawable.map_enforcement_distance;
            case FIXED->R.drawable.map_festerblitzer;
            case FREQUENT->R.drawable.map_mobilerblitzer;
            case SECTION->R.drawable.map_sectioncontrol;
            case TECHNOLOGY->R.drawable.map_festerblitzer;
            case RED_LIGHT->R.drawable.map_enforcement_red_light;
            case LEFT_TURN->R.drawable.map_enforcement_left_turn;
            case PARKING->R.drawable.map_enforcement_parking;
            case NOISE->R.drawable.map_enforcement_noise;
            case VIDEO->R.drawable.map_enforcement_video;
        };
        Resources icons=new Resources(moduleResources.getAssets(),hostResources.getDisplayMetrics(),
                new android.content.res.Configuration(hostResources.getConfiguration()));
        return icons.getDrawable(id,null).mutate();
    }
    android.graphics.Bitmap routeIcon(NavigationHudModel.EnforcementIcon kind,Resources hostResources) {
        int size=Math.max(1,Math.round(24*hostResources.getDisplayMetrics().density));
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
        var icon=mapIcon(kind,hostResources);
        icon.setBounds(0,0,size,size);icon.draw(new android.graphics.Canvas(bitmap));
        return bitmap;
    }
    String pageTitle(android.os.Bundle args) {
        if(args!=null && args.containsKey(NativeUi.DETAIL_ID))return text(R.string.point_details);
        String page=args==null?null:args.getString(NativeUi.SETTINGS_PAGE);
        return text("alerts".equals(page)?R.string.speed_alert_menu:"updates".equals(page)?R.string.update_status:"debug".equals(page)?R.string.debug_log_info:R.string.camera_title);
    }
    String distance(double meters) {
        DistanceFormat.Quantity quantity = DistanceFormat.quantity(meters, text.getConfiguration().getLocales().get(0));
        return text(quantity.kilometers() ? R.string.distance_kilometers : R.string.distance_meters, quantity.number());
    }
    String label(RouteMatcher.Camera camera) {
        String basic=basicLabel(camera);
        if(camera.kind()!=RouteMatcher.Kind.TECHNOLOGY)return basic;
        String items=enforcementItems(camera);
        return items.isEmpty()?basic:basic+" · "+items;
    }
    private String basicLabel(RouteMatcher.Camera camera) {
        int moving=AegisData.movingType(camera);
        if(camera.kind()==RouteMatcher.Kind.SPEED && moving>0)return text(moving==2?R.string.type_mobile:R.string.type_frequent);
        return text(switch (camera.kind()) {
            case SPEED -> R.string.type_speed;
            case TECHNOLOGY -> R.string.type_technology;
            case SECTION -> switch (camera.position()) {
                case START -> R.string.type_section_start;
                case END -> R.string.type_section_end;
                default -> R.string.type_section_reference;
            };
        });
    }

    String enforcementItems(RouteMatcher.Camera camera) {
        var items=new java.util.ArrayList<String>();
        for(var item:EnforcementDetails.items(camera))items.add(text(switch(item) {
            case RED_LIGHT->R.string.enforcement_red_light;
            case LEFT_TURN->R.string.enforcement_left_turn;
            case DISTANCE->R.string.enforcement_distance;
            case PARKING->R.string.enforcement_parking;
            case NOISE->R.string.enforcement_noise;
            case VIDEO->R.string.enforcement_video;
        }));
        if(EnforcementDetails.flags(camera).contains("AMD"))items.add(text(R.string.enforcement_multiple));
        return String.join("、",items);
    }
    String roadContext(RouteMatcher.Camera camera) {
        var items=new java.util.ArrayList<String>();
        for(var item:RoadContext.of(camera))if(item!=RoadContext.UNKNOWN)items.add(text(switch(item) {
            case UPPER->R.string.road_upper;
            case LOWER->R.string.road_lower;
            case FREEWAY->R.string.road_freeway;
            case SURFACE->R.string.road_surface;
            case FAST_LANE->R.string.road_fast_lane;
            case SLOW_LANE->R.string.road_slow_lane;
            default->throw new IllegalArgumentException("Unknown context");
        }));
        String result=String.join(" · ",items);
        return RoadContext.conflicting(camera)?text(R.string.road_conflict,result):result;
    }
    String mapLabel(RouteMatcher.Camera camera) {
        String label;
        if(camera.kind()==RouteMatcher.Kind.SPEED)label=camera.limit()>0?Integer.toString(camera.limit()):basicLabel(camera);
        else if(camera.kind()==RouteMatcher.Kind.TECHNOLOGY && EnforcementDetails.multiple(camera))label=basicLabel(camera)+" · "+text(R.string.enforcement_multiple_short);
        else label=label(camera);
        String road=roadContext(camera);
        return road.isEmpty()?label:label+"\n"+road;
    }

    @SuppressWarnings("deprecation")
    void useConfiguration(Context hostContext) {
        if (text != null && text.getConfiguration().equals(hostContext.getResources().getConfiguration())
                && text.getDisplayMetrics().equals(hostContext.getResources().getDisplayMetrics())) return;
        // Maps can use an app-specific language different from the system language.
        // Use an isolated string resource view; do not mutate Maps or global module resources.
        // Creating a package context by name is blocked by host package visibility on Android 16.
        text = new Resources(moduleResources.getAssets(), hostContext.getResources().getDisplayMetrics(),
                new android.content.res.Configuration(hostContext.getResources().getConfiguration()));
    }

    void populate(Object page, RouteEngine engine) throws ReflectiveOperationException {
        trace(DebugFeature.SETTINGS,()->"native page populate");
        Context context = (Context) host.context.invoke(page);
        useConfiguration(context);
        Object manager = host.pageManager.get(page);
        Object screen = host.createScreen.invoke(manager, context);
        android.os.Bundle pageArguments=(android.os.Bundle)host.arguments.get(page);
        String pointId=pageArguments==null?null:pageArguments.getString(NativeUi.DETAIL_ID);
        if(pointId!=null) {
            Object information=category(context,screen,R.string.point_details);
            RouteMatcher.Camera camera=engine.repository().cameras().stream().filter(c->pointId.equals(c.id())).findFirst().orElse(null);
            if(camera!=null) {
                row(context,information,R.string.point_details,label(camera));
                row(context,information,R.string.point_address,camera.address());
                row(context,information,R.string.point_direction,camera.direction().isBlank()?text(R.string.direction_unknown):camera.direction());
                row(context,information,R.string.point_limit,camera.limit()>0?camera.limit()+" km/h":text(R.string.limit_unknown));
                row(context,information,R.string.point_description,camera.description().isBlank()?text(R.string.limit_unknown):camera.description());
                String items=enforcementItems(camera);
                if(!items.isEmpty())row(context,information,R.string.point_enforcement_items,items);
                String road=roadContext(camera);
                row(context,information,R.string.point_road_context,road.isEmpty()?text(R.string.road_unknown):road);
                row(context,information,R.string.point_road_match,text(switch(engine.roadDecision(camera)) {
                    case MATCHED->R.string.road_match_confirmed;
                    case DIFFERENT_ROAD->R.string.road_match_different;
                    case UNKNOWN->R.string.road_match_unknown;
                }));
                String source=camera.source().startsWith("aegis:")?text(R.string.aegis_source):"data.gov.tw/"+camera.source();
                if(RoadContext.known(camera))source+=" · "+text(R.string.road_data_attribution);
                row(context,information,R.string.point_source,source);
                row(context,information,R.string.point_coordinates,camera.point().latitude()+", "+camera.point().longitude());
            } else row(context,information,R.string.point_details,text(R.string.no_candidates));
            row(context,information,R.string.point_limits,text(R.string.point_limits_summary));
            host.setScreen.invoke(page,screen);return;
        }
        String destination=pageArguments==null?null:pageArguments.getString(NativeUi.SETTINGS_PAGE);
        if("alerts".equals(destination)) {
            populateAlertTypes(context,screen);
            host.setScreen.invoke(page,screen);return;
        }
        if("debug".equals(destination)) {
            Object logs=category(context,screen,R.string.debug_log_info);
            for(var feature:DebugFeature.values())toggle(context,logs,feature.key(),debugTitle(feature),
                    feature==DebugFeature.VOICE?R.string.alert_debug_summary:R.string.debug_feature_summary,false);
            host.setScreen.invoke(page,screen);return;
        }
        if("updates".equals(destination)) {
            dataRows.clear();String previous="";Object group=null;
            for(CameraRepository.StatusRow value:engine.repository().statusRows()) {
                if(!value.group().equals(previous)){group=category(context,screen,value.group());previous=value.group();}
                dataRows.put(value.key(),new WeakReference<>(row(context,group,value.title(),value.summary())));
            }
            Object attribution=category(context,screen,R.string.data_license);
            row(context,attribution,R.string.data_license,text(R.string.data_license_summary));
            row(context,attribution,R.string.road_data_source,text(R.string.road_data_license_summary));
            host.setScreen.invoke(page,screen);return;
        }
        // Every row is a real preference class from the installed Maps classloader.
        Object controls = category(context, screen, R.string.settings_general);
        toggle(context, controls, ENABLED, R.string.setting_enabled, R.string.setting_enabled_summary);
        toggle(context, controls, MARKERS, R.string.setting_markers, R.string.setting_markers_summary);
        toggle(context, controls, DETAILS, R.string.setting_details, R.string.setting_details_summary);
        toggle(context, controls, DIRECTION, R.string.setting_direction, R.string.setting_direction_summary);
        toggle(context,controls,"adaptive_location",R.string.adaptive_location,R.string.adaptive_location_summary);
        menu(context,controls,R.string.speed_alert_menu,R.string.speed_alert_menu_summary,"alerts");
        Object hud=category(context,screen,R.string.hud_settings);
        toggle(context,hud,"hud_capsule",R.string.hud_capsule,R.string.hud_capsule_summary);
        AlertPreferences display=alertPreferences!=null?alertPreferences:new AlertPreferences(host,this,changed,(unused,tone)->{});
        display.addHudDistance(context,hud);
        Object alerts=category(context,screen,R.string.alert_settings);
        if(alertsAvailable) {
            toggle(context,alerts,"alert_mixed",R.string.alert_mode_mixed,R.string.alert_mode_mixed_summary);
            toggle(context,alerts,"alert_single",R.string.alert_mode_single,R.string.alert_mode_single_summary);
            alertPreferences.addSpeechRate(context,alerts);
            toggle(context,alerts,"voice_alerts",R.string.alert_enable,R.string.alert_enable_summary,false);
            toggle(context,alerts,"alert_say_speed",R.string.alert_say_speed,R.string.alert_speed_summary);
            toggle(context,alerts,"alert_say_state",R.string.alert_say_state,R.string.alert_state_summary);
            toggle(context,alerts,"alert_say_passed",R.string.alert_say_passed,R.string.alert_passed_summary,false);
        } else row(context,alerts,R.string.alert_enable,text(R.string.alert_unavailable));
        Object information = category(context, screen, R.string.settings_data);
        toggle(context, information,"aegis_primary",R.string.aegis_primary,R.string.aegis_primary_summary);
        toggle(context, information, AUTO_UPDATE, R.string.setting_auto_update, R.string.setting_auto_update_summary);
        Object update = host.preferenceConstructor.newInstance(context);
        host.persistent.setBoolean(update, false);
        host.setTitle.invoke(update, text(R.string.update_now));
        host.setSummary.invoke(update, text(R.string.update_now_summary));
        Object click = Proxy.newProxyInstance(host.loader, new Class<?>[]{host.click}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            engine.repository().update();
            return true;
        });
        host.setClickListener.invoke(update, click);
        host.addPreference.invoke(information, update);
        menu(context,information,R.string.update_status,R.string.update_status_summary,"updates");
        Object debug=category(context,screen,R.string.settings_debug);
        menu(context,debug,R.string.debug_log_info,R.string.debug_log_info_summary,"debug");
        row(context, debug, R.string.route_status, engine.statusText());
        row(context, debug, R.string.compatibility_status, text(R.string.compatibility_summary,
                availability(navigationAvailable),availability(detailsAvailable),availability(markersAvailable)));
        intervalRowSummary=intervalSummary(engine.intervalSnapshot());
        intervalRow=new WeakReference<>(row(context,debug,R.string.interval_status,intervalRowSummary));
        adaptiveRowSummary=engine.locationSummary();
        adaptiveRow=new WeakReference<>(row(context,debug,R.string.adaptive_location_status,adaptiveRowSummary));
        heightRowSummary=engine.heightSummary();
        heightRow=new WeakReference<>(row(context,debug,R.string.height_status,heightRowSummary));
        host.setScreen.invoke(page, screen);
    }
    private void populateAlertTypes(Context context,Object screen) throws ReflectiveOperationException {
        for(var kind:RouteMatcher.Kind.values()) {
            int title=switch(kind){case SPEED->R.string.setting_speed;case TECHNOLOGY->R.string.setting_technology;case SECTION->R.string.setting_section;};
            Object group=category(context,screen,title);
            String key=switch(kind){case SPEED->SPEED;case TECHNOLOGY->TECHNOLOGY;case SECTION->SECTION;};
            int summary=switch(kind){case SPEED->R.string.setting_speed_summary;case TECHNOLOGY->R.string.setting_technology_summary;case SECTION->R.string.setting_section_summary;};
            toggle(context,group,key,title,summary);
            if(kind==RouteMatcher.Kind.SPEED)toggle(context,group,"aegis_moving",R.string.aegis_moving,R.string.aegis_moving_summary);
            if(alertsAvailable) {
                toggle(context,group,"alert_kind_"+kind.name(),R.string.alert_kind,R.string.alert_kind_summary);
                for(int i=0;i<3;i++)alertPreferences.add(context,group,kind,i);
                if(chimesAvailable) {
                    int chimeTitle=switch(kind){case SPEED->R.string.alert_chime_enable;case TECHNOLOGY->R.string.alert_chime_technology;case SECTION->R.string.alert_chime_section;};
                    toggle(context,group,chimeKey(kind),chimeTitle,R.string.alert_chime_summary);
                    alertPreferences.addTone(context,group,kind);
                }
            } else row(context,group,R.string.alert_kind,text(R.string.alert_unavailable));
            if(kind==RouteMatcher.Kind.SECTION) {
                toggle(context,group,"interval_estimate",R.string.interval_estimate,R.string.interval_estimate_summary,false);
                toggle(context,group,"interval_range",R.string.interval_range,R.string.interval_range_summary,false);
            }
        }
    }
    private int debugTitle(DebugFeature feature){return switch(feature){
        case COMPATIBILITY->R.string.debug_compatibility;
        case SETTINGS->R.string.debug_settings;
        case AEGIS->R.string.debug_aegis;
        case OFFICIAL_DATA->R.string.debug_official_data;
        case SOURCE_SELECTION->R.string.debug_source_selection;
        case ROUTE->R.string.debug_route;
        case DIRECTION->R.string.debug_direction;
        case ROAD_AREAS->R.string.debug_road_areas;
        case MARKERS->R.string.debug_markers;
        case MARKER_STYLE->R.string.debug_marker_style;
        case ROUTE_DETAILS->R.string.debug_route_details;
        case POINT_DETAILS->R.string.debug_point_details;
        case HUD->R.string.debug_hud;
        case VOICE->R.string.alert_debug;
        case CHIMES->R.string.debug_chimes;
        case SPEECH_RATE->R.string.debug_speech_rate;
        case INTERVAL->R.string.debug_interval;
        case INTERVAL_PATH->R.string.debug_interval_path;
        case LOCATION->R.string.debug_location;
        case CAR->R.string.debug_car;
    };}
    private String availability(boolean ready){return text(ready?R.string.feature_available:R.string.feature_unavailable);}

    void refreshData(CameraRepository repository) {
        for(CameraRepository.StatusRow value:repository.statusRows()) {
            WeakReference<Object> reference=dataRows.get(value.key());
            Object row=reference==null?null:reference.get();if(row==null)continue;
            try { host.setSummary.invoke(row, value.summary()); }
            catch (ReflectiveOperationException ignored) { reference.clear(); }
        }
    }
    String intervalSummary(IntervalSession.Snapshot value) {
        if(!intervalEstimate())return text(R.string.interval_off);
        long seconds=value.elapsedMillis()/1000;String elapsed=String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
        if(value.phase()==IntervalSession.Phase.TRACKING && !Double.isFinite(value.averageKph()))return text(R.string.interval_calculating,elapsed);
        String speed=Double.isFinite(value.averageKph())?Long.toString(Math.round(value.averageKph())):text(R.string.limit_unknown);
        return switch(value.phase()) {
            case TRACKING->text(R.string.interval_tracking,elapsed,speed);
            case COMPLETE->text(R.string.interval_complete,elapsed,speed);
            case PARTIAL->text(R.string.interval_partial);
            case INVALID->text(R.string.interval_invalid);
            case IDLE->text(R.string.interval_idle);
        };
    }
    void refreshInterval(IntervalSession.Snapshot state) {
        Object row=intervalRow.get();if(row==null)return;String next=intervalSummary(state);if(next.equals(intervalRowSummary))return;
        try{host.setSummary.invoke(row,next);intervalRowSummary=next;}catch(ReflectiveOperationException error){intervalRow.clear();}
    }
    String adaptiveSummary(AdaptiveLocationSession.Status status) {
        if(!adaptiveLocation())return text(R.string.adaptive_off);
        if(status.reason().equals("PERMISSION"))return text(R.string.adaptive_unavailable);
        if(status.decision().mode()==AdaptiveLocationPolicy.Mode.OFF)return text(R.string.adaptive_idle);
        int mode=switch(status.decision().mode()){case NEAR->R.string.adaptive_near;case APPROACH->R.string.adaptive_approach;default->R.string.adaptive_normal;};
        int quality=switch(status.fixes().quality()){case GOOD->R.string.adaptive_fix_good;case LOW->R.string.adaptive_fix_low;case STALE->R.string.adaptive_fix_stale;default->R.string.adaptive_fix_unknown;};
        String request=status.requestedMillis()==0?text(R.string.adaptive_original):text(R.string.adaptive_request,status.requestedMillis());
        return text(R.string.adaptive_status_summary,text(mode),request,text(quality));
    }
    void refreshAdaptive(AdaptiveLocationSession.Status status) {
        Object row=adaptiveRow.get();String next=adaptiveSummary(status);
        if(row!=null&&!next.equals(adaptiveRowSummary))try{host.setSummary.invoke(row,next);adaptiveRowSummary=next;}catch(ReflectiveOperationException error){adaptiveRow.clear();}
        row=heightRow.get();next=heightSummary(status);
        if(row!=null&&!next.equals(heightRowSummary))try{host.setSummary.invoke(row,next);heightRowSummary=next;}catch(ReflectiveOperationException error){heightRow.clear();}
    }
    String heightSummary(AdaptiveLocationSession.Status status) {
        int id;
        if(!adaptiveLocation()||status.decision().mode()==AdaptiveLocationPolicy.Mode.OFF||!status.observing())id=R.string.height_inactive;
        else id=switch(HeightEvidence.status(status.fixes())) {
            case NO_FIX->R.string.height_waiting;
            case MISSING_HEIGHT->R.string.height_missing;
            case STALE->R.string.height_stale;
            case MOCK->R.string.height_mock;
            default->{
                var height=status.fixes().height();
                boolean accuracy=height.hasAltitude()&&Float.isFinite(height.verticalAccuracyMeters())
                        ||height.hasMslAltitude()&&Float.isFinite(height.mslAccuracyMeters());
                yield accuracy?R.string.height_available:R.string.height_accuracy_missing;
            }
        };
        var height=heightAssessment.get();var assessment=height.assessment();
        String road=switch(assessment.reason()) {
            case LOADING->text(R.string.height_road_loading);
            case NO_MODEL,NO_SURFACES->text(R.string.height_road_missing);
            case DATUM_UNVERIFIED->text(R.string.height_road_datum_unverified,assessment.candidates());
            case MULTIPLE_OR_NO_FIT->text(R.string.height_road_ambiguous);
            case ROUTE_CONFLICT->text(R.string.height_road_conflict);
            default->assessment.candidates()>0?text(R.string.height_road_candidates,assessment.candidates()):text(R.string.height_road_unknown);
        };
        String summary=text(R.string.height_status_summary,text(id),road);
        int camera=switch(height.cameraContext()) {
            case NO_TARGET->0;
            case UNVERIFIED->R.string.height_camera_unverified;
            case OUTSIDE_MODEL->R.string.height_camera_outside;
            case MULTIPLE_SURFACES->R.string.height_camera_multiple;
            case GEOMETRY_MATCH->R.string.height_camera_geometry_match;
            case DIFFERENT_SURFACE->R.string.height_camera_geometry_differs;
        };
        return camera==0?summary:text(R.string.height_status_summary,summary,text(camera));
    }

    private Object category(Context context, Object screen, int title) throws ReflectiveOperationException {
        return category(context,screen,text(title));
    }
    private Object category(Context context, Object screen, String title) throws ReflectiveOperationException {
        Object category = host.categoryConstructor.newInstance(context, null);
        host.setTitle.invoke(category, title);
        host.addPreference.invoke(screen, category);
        return category;
    }

    private Object row(Context context, Object category, int title, String summary) throws ReflectiveOperationException {
        return row(context,category,text(title),summary);
    }
    private Object row(Context context, Object category, String title, String summary) throws ReflectiveOperationException {
        Object row = host.preferenceConstructor.newInstance(context);
        host.persistent.setBoolean(row, false);
        host.setTitle.invoke(row, title);
        host.setSummary.invoke(row, summary);
        // Informational rows have no click action or external destination.
        host.setSelectable.invoke(row, false);
        host.addPreference.invoke(category, row);
        return row;
    }

    private void menu(Context context,Object parent,int title,int summary,String destination) throws ReflectiveOperationException {
        Object item=host.preferenceConstructor.newInstance(context);
        host.persistent.setBoolean(item,false);
        host.setKey.invoke(item,"clevermap.page."+destination);
        host.setTitle.invoke(item,text(title));host.setSummary.invoke(item,text(summary));
        Object listener=Proxy.newProxyInstance(host.loader,new Class<?>[]{host.click},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class)return objectMethod(proxy,method.getName(),args);
            NativeUi.openSettings(context,host,destination);return true;
        });
        host.setClickListener.invoke(item,listener);host.addPreference.invoke(parent,item);
    }

    private void toggle(Context context, Object parent, String key, int title, int summary)
            throws ReflectiveOperationException {
        toggle(context,parent,key,title,summary,true);
    }
    private void toggle(Context context, Object parent, String key, int title, int summary,boolean defaultValue)
            throws ReflectiveOperationException {
        Object toggle = host.toggleConstructor.newInstance(context);
        host.persistent.setBoolean(toggle, false);
        host.setKey.invoke(toggle, "clevermap." + key);
        host.setTitle.invoke(toggle, text(title));
        host.setSummary.invoke(toggle, text(summary));
        host.setChecked.invoke(toggle, values.getBoolean(key, defaultValue));
        Object listener = Proxy.newProxyInstance(host.loader, new Class<?>[]{host.change}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method.getName(), args);
            if (args == null || args.length != 2 || !(args[1] instanceof Boolean value)) return false;
            if (!values.edit().putBoolean(key, value).commit()) return false;
            DebugFeature feature=DebugFeature.fromKey(key);
            if(feature!=null){if(diagnostics!=null)diagnostics.control(feature,value);if(value)debugChanged.accept(feature);}
            else {trace(DebugFeature.SETTINGS,()->"toggle key="+key+" enabled="+value);changed.run();}
            return true;
        });
        host.setChangeListener.invoke(toggle, listener);
        host.addPreference.invoke(parent, toggle);
    }

    static Object objectMethod(Object proxy, String name, Object[] args) {
        return switch (name) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "CleverMap native model";
            default -> null;
        };
    }
}
