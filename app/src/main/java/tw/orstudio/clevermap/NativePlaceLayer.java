package tw.orstudio.clevermap;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.*;

/** Persistent native point labels. No ViewOverlay, screen projection, or camera polling. */
final class NativePlaceLayer {
    private final MapHost map;
    private final NativePlaceHost nativeHost;
    private final Settings settings;
    private final RouteEngine engine;
    private final ModuleEntry module;
    private NativePointDetails details;
    private final WeakHashMap<View,Layer> layers = new WeakHashMap<>();

    NativePlaceLayer(MapHost map, NativePlaceHost nativeHost, Settings settings, RouteEngine engine, ModuleEntry module) {
        this.map=map;this.nativeHost=nativeHost;this.settings=settings;this.engine=engine;this.module=module;
    }
    void setDetails(NativePointDetails value){details=value;}
    void attach(View view) {
        attach(view,null,null);
    }
    void attachCar(View view,Object delegate,java.lang.reflect.Method getter){attach(view,delegate,getter);}
    private void attach(View view,Object delegate,java.lang.reflect.Method getter) {
        if (layers.containsKey(view)) return;
        Layer layer=new Layer(view,delegate,getter);layers.put(view,layer);
        view.getViewTreeObserver().addOnPreDrawListener(layer);
        layer.sync();
    }
    void detach(View view) {
        Layer layer=layers.remove(view);
        if (layer==null) return;
        layer.detached=true;view.removeCallbacks(layer);
        if (view.getViewTreeObserver().isAlive()) view.getViewTreeObserver().removeOnPreDrawListener(layer);
        layer.close();
    }
    void refresh() { for (Layer layer:new ArrayList<>(layers.values())) layer.sync(); }

    private final class Layer implements ViewTreeObserver.OnPreDrawListener,Runnable {
        private final WeakReference<View> owner;
        private final Map<String,Object> styles=new HashMap<>();
        private Object controller,seed;
        private OwnedPlaces<Object> places;
        private Configuration configuration;
        private Resources renderResources;
        private final int speedId;
        private List<RouteMatcher.Hit> lastHits;
        private double lastProgress=Double.NaN;
        private MarkerAppearance.Motion lastMotion;
        private final Runnable speedExpiry=this::sync;
        private boolean detached,scheduled,failed;
        private final WeakReference<Object> car;
        private final java.lang.reflect.Method carController;
        Layer(View view,Object delegate,java.lang.reflect.Method getter) { owner=new WeakReference<>(view);car=new WeakReference<>(delegate);carController=getter;speedId=NativeUi.resource(view.getContext(),"id","speedometer"); }
        private List<RouteMatcher.Hit> hits(){return carController==null?engine.mapHits():engine.carMapHits();}
        private boolean passed(RouteMatcher.Hit hit){return carController==null?engine.isPassed(hit):engine.carIsPassed(hit);}
        @Override public boolean onPreDraw() { sync();return true; }

        void sync() {
            View view=owner.get();
            if (detached || view==null || !view.isAttachedToWindow()) return;
            try {
                Object delegate=car.get();if(carController!=null&&delegate==null){close();return;}
                Object next=carController==null?map.controller.invoke(view):carController.invoke(delegate);
                Configuration current=new Configuration(view.getResources().getConfiguration());
                boolean night=night(view,speedId);
                current.uiMode=(current.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|(night?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
                if (next!=controller || !current.equals(configuration)) {
                    if (!close()) return;
                    controller=next;configuration=new Configuration(current);failed=false;
                    renderResources=new Resources(view.getResources().getAssets(),view.getResources().getDisplayMetrics(),current);
                }
                List<RouteMatcher.Hit> hits=hits();
                double progress=engine.progress();
                long now=SystemClock.elapsedRealtime();var motion=engine.markerMotion(carController!=null,now);
                if (hits==lastHits && Double.compare(progress,lastProgress)==0 && motion==lastMotion) return;
                if(motion!=lastMotion) {
                    view.removeCallbacks(speedExpiry);
                    if(motion!=MarkerAppearance.Motion.UNKNOWN)view.postDelayed(speedExpiry,Math.max(1,motion.sampledAt()+3001-now));
                }
                lastHits=hits;lastProgress=progress;lastMotion=motion;
                if (controller==null || failed) return;
                settings.useConfiguration(view.getContext());
                List<OwnedPlaces.Place> desired=OwnedPlaces.cameras(hits,this::passed,settings::mapLabel,c->MarkerAppearance.state(c,motion,now));
                if (desired.isEmpty() && places==null) return;
                if (places==null) {
                    seed=nativeHost.session(controller);
                    places=new OwnedPlaces<>(new OwnedPlaces.Backend<>() {
                        @Override public Object create(OwnedPlaces.Place place) throws Exception {
                            Object style=styles.get(place.styleKey());
                            View current=owner.get();
                            if (current==null || detached) throw new IllegalStateException("Map container detached");
                            if (style==null) { style=nativeHost.style(bitmap(renderResources,place));styles.put(place.styleKey(),style);
                                module.debug(DebugFeature.MARKER_STYLE,()->"style site="+place.id()+" icon="+place.icon()+" state="+place.state()+" night="+((renderResources.getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES)); }
                            Object handle=nativeHost.create(seed,style,place);
                            if(details!=null && carController==null) {
                                var camera=engine.mapHits().stream().map(RouteMatcher.Hit::camera).filter(c->c.id().equals(place.id())).findFirst().orElse(null);
                                if(camera!=null)details.attach(handle,current,camera);
                            }
                            module.debug(DebugFeature.MARKERS,"Native point-label handle created");
                            return handle;
                        }
                        @Override public void release(Object handle) throws Exception {
                            if(details!=null)details.release(handle);
                            nativeHost.release.invoke(handle);
                            module.debug(DebugFeature.MARKERS,"Native point-label handle released");
                        }
                    });
                }
                places.desired(desired);
                schedule();
            } catch (Exception error) { fail(error); }
        }
        private void schedule() {
            View view=owner.get();
            if (!detached && !scheduled && places!=null && places.pending() && view!=null) {
                scheduled=true;view.postOnAnimation(this);
            }
        }
        @Override public void run() {
            scheduled=false;
            if (detached || failed || places==null) return;
            try {
                long end=SystemClock.uptimeMillis()+4;
                int operations=0;
                while (places.pending() && operations++<16) {
                    places.drainOne();
                    if (SystemClock.uptimeMillis()>=end) break;
                }
                if (!places.pending()) {
                    module.debug(DebugFeature.MARKERS,(carController==null?"Native":"Car native")+" point-label handles owned: "+places.size());
                    if (places.size()==0) { places=null;seed=null;styles.clear(); }
                }
                schedule();
            } catch (Exception error) { fail(error); }
        }
        private void fail(Exception error) {
            module.report(DebugFeature.MARKERS,"Native point-label injection unavailable",error);
            close();failed=true;
        }
        private boolean close() {
            View view=owner.get();if (view!=null) {view.removeCallbacks(this);view.removeCallbacks(speedExpiry);}
            scheduled=false;
            try { if (places!=null) places.clear(); }
            catch (Exception error) { module.report(DebugFeature.MARKERS,"Native point-label cleanup unavailable",error);return false; }
            places=null;seed=null;styles.clear();lastHits=null;lastProgress=Double.NaN;lastMotion=null;renderResources=null;
            return true;
        }
    }

    /** One raster per icon/label/configuration, retained by the host's shared style resources. */
    private static boolean night(View view,int speedId) {
        View root=view.getRootView();
        // Maps can theme navigation without changing MapViewContainer's Resources.
        // Read the original native speed text, never the module's own badge paint.
        Boolean actual=speedId==0?null:nativeTextNight(root.findViewById(speedId));
        return actual!=null?actual:(root.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }
    private static Boolean nativeTextNight(View view) {
        if(view==null || !view.isShown() || view.getAlpha()<=0)return null;
        if(view instanceof TextView text) {
            String value=text.getText().toString().trim().toLowerCase(Locale.ROOT);
            if(!value.isEmpty() && (value.codePointCount(0,value.length())<=3 && value.codePoints().allMatch(Character::isDigit)
                    || Set.of("km/h","kmh","kph","mph","mi/h").contains(value)))return MarkerAppearance.nativeTextNight(text.getCurrentTextColor());
        } else if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++) {
            Boolean night=nativeTextNight(group.getChildAt(i));if(night!=null)return night;
        }
        return null;
    }
    private Bitmap bitmap(Resources resources,OwnedPlaces.Place place) {
        return NativeMarkerBitmap.draw(resources,place,settings.mapIcon(place.icon(),resources));
    }
}
