package tw.orstudio.clevermap;

import android.app.Activity;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;

/** Native speedometer anchors remain in their phone/car layout; only their paint changes. */
final class NativeNavigationHud {
    final Method speedUpdate;
    private final Field owner,rawSpeed,roadLimit,units;
    private final Constructor<?> textConstructor;
    private final Class<?> cueType;
    private final Settings settings;
    private final RouteEngine route;
    private final ModuleEntry module;
    private final Handler main=new Handler(Looper.getMainLooper());
    private WeakReference<View> root=new WeakReference<>(null);
    private final WeakHashMap<View,Surface> surfaces=new WeakHashMap<>();
    private final int speedId,sheetId,fullscreensId;
    private List<RouteMatcher.Hit> lastHits;
    private double lastProgress=Double.NaN;
    private RouteMatcher.Hit nearest;
    private float currentSpeed=-1;
    private int currentRoadLimit=-1;
    private String currentUnits="UNKNOWN";
    private WeakReference<TextView> row=new WeakReference<>(null);
    private long sampled=-1,sampleGeneration=Long.MIN_VALUE;
    private boolean posted;
    private final Set<String> events=new HashSet<>();
    private final Runnable tick=()->{posted=false;render();};
    private final ViewTreeObserver.OnGlobalLayoutListener layout=this::render;

    NativeNavigationHud(android.content.Context context,Host host,Settings settings,RouteEngine route,ModuleEntry module)throws ReflectiveOperationException {
        this.settings=settings;this.route=route;this.module=module;
        speedId=NativeUi.resource(context,"id","speedometer");
        sheetId=NativeUi.resource(context,"id","nav_sheet_content");
        fullscreensId=NativeUi.resource(context,"id","fullscreens_group");
        if(speedId==0)throw new NoSuchFieldException("Native speedometer resource");
        Class<?> state=host.cls("aibf");
        rawSpeed=host.field(state,"n",float.class);
        roadLimit=host.field(state,"l",int.class);
        units=host.field(state,"j",host.cls("cizm"));
        speedUpdate=host.symbols.speedUpdate(host.loader);owner=host.symbols.speedOwner(host.loader);
        cueType=host.cls("com.google.android.libraries.geo.navcore.turncard.views.TurnCardStepCueContainerLayout");
        Class<?> nativeText=host.cls("com.google.android.libraries.geo.navcore.turncard.views.TurnCardStepCueTextView");
        if(!LinearLayout.class.isAssignableFrom(cueType) || !TextView.class.isAssignableFrom(nativeText))
            throw new NoSuchMethodException("Native cue column/text ancestry");
        textConstructor=nativeText.getConstructor(android.content.Context.class);
    }
    void observeSpeed(Object caller) {
        try {
            Object state=owner.get(caller);
            if(!rawSpeed.getDeclaringClass().isInstance(state))return;
            float speed=rawSpeed.getFloat(state);int limit=roadLimit.getInt(state);Object unit=units.get(state);
            String name=unit instanceof Enum<?> e?e.name():"UNKNOWN";
            long observed=SystemClock.elapsedRealtime(),generation=route.generation();
            main.post(()->{currentSpeed=speed;currentRoadLimit=limit;currentUnits=name;sampled=observed;sampleGeneration=generation;render();});
        }catch(ReflectiveOperationException error){module.report(DebugFeature.HUD,"Native HUD speed state unavailable",error);}
    }
    void attach(Activity activity) {
        View decor=activity.getWindow().getDecorView();
        if(root.get()==decor)return;
        detach();root=new WeakReference<>(decor);decor.getViewTreeObserver().addOnGlobalLayoutListener(layout);attachSurface(decor,false);render();
    }
    void detach() {
        View old=root.get();if(old!=null && old.getViewTreeObserver().isAlive())old.getViewTreeObserver().removeOnGlobalLayoutListener(layout);
        detachSurface(old);removeRow();root.clear();
        if(surfaces.isEmpty()){main.removeCallbacks(tick);posted=false;}
    }
    void attachCar(View view){attachSurface(view,true);render();}
    void detachCar(View view){detachSurface(view);if(surfaces.isEmpty()){main.removeCallbacks(tick);posted=false;}}
    void refresh(){render();}
    private void event(String value){module.debug(DebugFeature.HUD,value);}
    private void removeRow() {
        TextView text=row.get();if(text!=null && text.getParent() instanceof ViewGroup parent)parent.removeView(text);row.clear();
    }
    private final class Surface {
        final WeakReference<View> view;
        final boolean car;
        final NativeSpeedBadge badge=new NativeSpeedBadge();
        WeakReference<View> paintView=new WeakReference<>(null);
        WeakReference<View> drawRoot=new WeakReference<>(null);
        final ViewTreeObserver.OnPreDrawListener preDraw=()->{safeBadge(this);return true;};
        boolean measured;
        String decision="";
        long decisionAt;
        NavigationHudModel.EnforcementIcon iconKind;
        android.graphics.drawable.Drawable icon;
        Surface(View view,boolean car){this.view=new WeakReference<>(view);this.car=car;}
        void remove(){View paint=paintView.get();if(paint!=null && paint.getParent() instanceof ViewGroup parent)parent.removeView(paint);paintView.clear();}
    }
    private void attachSurface(View view,boolean car) {
        if(surfaces.containsKey(view))return;
        Surface surface=new Surface(view,car);surfaces.put(view,surface);
        view.getViewTreeObserver().addOnPreDrawListener(surface.preDraw);
    }
    private void detachSurface(View view) {
        Surface surface=surfaces.remove(view);if(surface==null)return;
        if(view.getViewTreeObserver().isAlive())view.getViewTreeObserver().removeOnPreDrawListener(surface.preDraw);
        surface.remove();
    }
    private void safeBadge(Surface surface) {
        try{renderBadge(surface);}
        catch(RuntimeException error){hide(surface,"RENDER_ERROR");module.report(DebugFeature.HUD,"Native speed badge unavailable",error);}
    }
    private void decision(Surface surface,String value) {
        long now=SystemClock.uptimeMillis();
        if(value.equals(surface.decision) || !surface.decision.isEmpty() && now-surface.decisionAt<1000)return;
        surface.decision=value;surface.decisionAt=now;
        // Fixed reason codes only: no route, location, place names or speed values.
        module.debug(DebugFeature.HUD,"Speed capsule "+(surface.car?"car":"phone")+": "+value);
    }
    private void hide(Surface surface,String reason){surface.remove();decision(surface,reason);}
    private void speedText(View view,List<String> text) {
        if(!view.isShown() || view.getAlpha()<=0)return;
        if(view instanceof TextView value)text.add(value.getText().toString());
        else if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)speedText(group.getChildAt(i),text);
    }
    private void renderBadge(Surface surface) {
        View source=surface.view.get(),host=source==null?null:source.getRootView();var snapshot=route.snapshot();
        if(surface.drawRoot.get()!=host){surface.remove();surface.drawRoot=new WeakReference<>(host);}
        View target=source==null?null:source.findViewById(speedId);
        if(!(host instanceof ViewGroup group) || !host.isAttachedToWindow()){hide(surface,"NO_ATTACHED_ROOT");return;}
        if(!settings.enabled()){hide(surface,"DISABLED");return;}
        if(!settings.hudCapsule()){hide(surface,"CAPSULE_DISABLED");return;}
        if(!snapshot.active()){hide(surface,"NO_ACTIVE_ROUTE");return;}
        if(target==null){hide(surface,"NO_NATIVE_SPEEDOMETER");return;}
        if(!target.isShown() || target.getWidth()<=0 || target.getHeight()<=0){hide(surface,"NATIVE_SPEEDOMETER_HIDDEN");return;}
        float alpha=1;
        for(View v=target;v!=null;v=v.getParent() instanceof View p?p:null) {
            alpha*=v.getAlpha();if(v==host)break;
        }
        if(alpha<=0){hide(surface,"NATIVE_SPEEDOMETER_TRANSPARENT");return;}
        Matrix toScreen=new Matrix(),fromScreen=new Matrix();
        target.transformMatrixToGlobal(toScreen);host.transformMatrixToGlobal(fromScreen);
        if(!fromScreen.invert(fromScreen)){hide(surface,"INVALID_NATIVE_TRANSFORM");return;}
        toScreen.postConcat(fromScreen);
        RectF rect=new RectF(0,0,target.getWidth(),target.getHeight());toScreen.mapRect(rect);
        String scene=navigationScene(surface,source,rect,fromScreen);
        if(scene!=null){hide(surface,scene);return;}
        // Read this exact native surface. Phone and car presenters can update independently.
        List<String> values=new ArrayList<>(2);speedText(target,values);
        var nativeText=NavigationHudModel.nativeSpeed(values);
        double progress=route.progress();
        if(lastHits!=snapshot.hits() || Double.compare(lastProgress,progress)!=0) {
            lastHits=snapshot.hits();lastProgress=progress;nearest=NavigationHudModel.nearest(lastHits,progress);
        }
        String unavailable=snapshot.pending()?"ROUTE_MATCH_PENDING":snapshot.failed()?"ROUTE_MATCH_FAILED"
                :!Double.isFinite(progress)?"UNKNOWN_ROUTE_PROGRESS":nearest==null?"NO_FORWARD_MATCHED_SITE"
                :!NavigationHudModel.within(nearest,progress,settings.hudDisplayDistance())?"OUTSIDE_DISPLAY_DISTANCE":null;
        // Candidate eligibility controls the upper information, never the native speed capsule itself.
        var hit=unavailable==null?nearest:null;
        var box=NavigationHudModel.badgeBounds(rect.left,rect.top,rect.width(),rect.height());
        if(!surface.measured) {
            surface.measured=true;
            module.debug(DebugFeature.HUD,"Speed capsule native anchor "+(surface.car?"car":"phone")+" viewport="+host.getWidth()+"x"+host.getHeight()
                    +" rect="+rect.toShortString()+" center="+box.bottomCenterX()+","+box.bottomCenterY()+" shift=0,0");
        }
        var camera=hit==null?null:hit.camera();
        String limit=NavigationHudModel.enforcementLimit(camera,nativeText.units());
        var iconKind=NavigationHudModel.icon(camera);
        if(surface.iconKind!=iconKind) {
            surface.iconKind=iconKind;surface.icon=iconKind==null?null:settings.badgeIcon(iconKind);
        }
        var distance=hit==null?null:DistanceFormat.quantity(hit.fromStartMeters()-progress,target.getResources().getConfiguration().getLocales().get(0));
        surface.badge.update(box,
                distance==null?"—":distance.number(),distance==null?"":settings.text(distance.kilometers()?R.string.hud_kilometers:R.string.hud_meters),
                limit.isEmpty()?"—":limit,surface.icon,NavigationHudModel.over(camera,nativeText,limit));
        surface.badge.setAlpha(Math.round(alpha*255));
        View paint=surface.paintView.get();
        if(paint==null) {
            paint=new View(host.getContext());paint.setBackground(surface.badge);
            paint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            group.addView(paint,new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
            surface.paintView=new WeakReference<>(paint);
            module.debug(DebugFeature.HUD,"Speed capsule root view="+host.getClass().getName()+" clip="+host.getClipBounds());
        }
        // A normal root child avoids the car overlay's narrower render bounds.
        // It does not consume input; only changed badge content invalidates it.
        paint.layout(0,0,host.getWidth(),host.getHeight());
        decision(surface,unavailable==null?"VISIBLE":"VISIBLE_"+unavailable);
    }
    private RectF visibleBounds(View view,Matrix fromScreen) {
        if(view==null || !view.isShown() || view.getAlpha()<=0)return null;
        // isShown() checks visibility flags, but does not account for transparent ancestors.
        for(View parent=view.getParent() instanceof View p?p:null;parent!=null;parent=parent.getParent() instanceof View p?p:null)
            if(parent.getAlpha()<=0)return null;
        Rect visible=new Rect();if(!view.getLocalVisibleRect(visible) || visible.isEmpty())return null;
        Matrix matrix=new Matrix();view.transformMatrixToGlobal(matrix);matrix.postConcat(fromScreen);
        RectF bounds=new RectF(visible);matrix.mapRect(bounds);return bounds;
    }
    private String navigationScene(Surface surface,View source,RectF speed,Matrix fromScreen) {
        if(!surface.car && !route.navigationMapVisible())return "NOT_NAVIGATION_MAP";
        if(!surface.car && (sheetId==0 || fullscreensId==0))return "SCENE_RESOURCES_UNAVAILABLE";
        View fullscreens=fullscreensId==0?null:source.findViewById(fullscreensId);
        if(fullscreens instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++) {
            if(visibleBounds(group.getChildAt(i),fromScreen)!=null) {
                return "FULLSCREEN_MAPS_PAGE";
            }
        }
        RectF sheet=visibleBounds(sheetId==0?null:source.findViewById(sheetId),fromScreen);
        if(sheet!=null && RectF.intersects(sheet,speed)) {
            return "EXPANDED_NAVIGATION_SHEET";
        }
        return null;
    }
    private TextView ensureRow(View decor) throws ReflectiveOperationException {
        int turnId=NativeUi.resource(decor.getContext(),"id","current_step_container");
        int cueId=NativeUi.resource(decor.getContext(),"id","top_cue_text");
        View step=turnId==0?null:decor.findViewById(turnId);
        View cue=cueId==0?null:(step==null?decor:step).findViewById(cueId);
        event("cue contract step="+(step!=null)+" text="+(cue instanceof TextView)+" parent="+(cue==null || cue.getParent()==null?"none":cue.getParent().getClass().getName()));
        if(module.debugging(DebugFeature.HUD) && cue==null && events.add("view-contract-inventory"))inventory(decor,0);
        if(!(cue instanceof TextView reference) || !(cue.getParent() instanceof LinearLayout column)
                || !cueType.isInstance(column) || column.getOrientation()!=LinearLayout.VERTICAL || !column.isShown()) {
            removeRow();return null;
        }
        TextView text=row.get();
        if(text==null || text.getParent()!=column) {
            removeRow();text=(TextView)textConstructor.newInstance(column.getContext());
            text.setMaxLines(4);text.setTextSize(TypedValue.COMPLEX_UNIT_SP,12);text.setIncludeFontPadding(false);
            text.setPadding(0,Math.round(4*text.getResources().getDisplayMetrics().density),0,0);
            text.setClickable(false);text.setFocusable(false);text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
            column.addView(text,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
            row=new WeakReference<>(text);event("Native navigation enforcement row attached");
        }
        text.setTextColor(reference.getTextColors());text.setTypeface(reference.getTypeface());
        return text;
    }
    private int inventory(View view,int count) {
        if(count>=80)return count;
        if(view.getId()!=View.NO_ID)try {
            String name=view.getResources().getResourceEntryName(view.getId());
            if(name.matches(".*(turn|instruction|cue|speedometer|road_name).*")) {
                module.debug(DebugFeature.HUD,"native candidate "+name+" "+view.getClass().getName());count++;
            }
        }catch(android.content.res.Resources.NotFoundException ignored){}
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount() && count<80;i++)count=inventory(group.getChildAt(i),count);
        return count;
    }
    private void render() {
        if(Looper.myLooper()!=Looper.getMainLooper()){main.post(this::render);return;}
        View decor=root.get();var snapshot=route.snapshot();
        boolean active=decor!=null && decor.isAttachedToWindow() && settings.enabled() && snapshot.active() && !snapshot.pending() && !snapshot.failed();
        for(var surface:surfaces.values())safeBadge(surface);
        if(!active)removeRow();
        if(surfaces.isEmpty() || !snapshot.active() || !settings.enabled()){main.removeCallbacks(tick);posted=false;return;}
        try {
            long now=SystemClock.elapsedRealtime();
            boolean fresh=sampleGeneration==route.generation() && NavigationHudModel.fresh(currentSpeed,sampled,now);
            double limit=fresh?NavigationHudModel.limitKph(currentRoadLimit,currentUnits):Double.NaN;
            TextView text=active?ensureRow(decor):null;
            if(text!=null) {
                boolean zh=SpeechTiming.chinese(decor.getResources().getConfiguration().getLocales().get(0));
                StringBuilder message=new StringBuilder(zh?"路段限速 ":"Road limit ");
                message.append(Double.isFinite(limit)?Math.round(limit)+(zh?" 公里/小時":" km/h"):(zh?"未提供":"unavailable"));
                for(var hit:NavigationHudModel.upcoming(snapshot.hits(),route.progress()))
                    message.append('\n').append(settings.label(hit.camera())).append(' ').append(settings.distance(hit.fromStartMeters()-route.progress()));
                if(!text.getText().toString().contentEquals(message))text.setText(message);
            }
        }catch(ReflectiveOperationException|RuntimeException error){removeRow();event("Native navigation HUD unavailable: "+error.getClass().getSimpleName());module.report(DebugFeature.HUD,"Native navigation HUD unavailable",error);}
        if(!posted){posted=true;main.postDelayed(tick,500);}
    }
}
