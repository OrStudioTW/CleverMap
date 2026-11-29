package tw.orstudio.clevermap;

import android.view.View;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;

/** Maps-owned car roots have their own native handles, independent of phone surfaces. */
final class CarMapHost {
    final Method controller,start,stop,destroy,content;
    final List<Method> updates;
    final Field navigationState;
    private final Field root;
    private final NativePlaceLayer markers;
    private final NativeIntervalLayer intervals;
    private final ModuleEntry module;
    private final NativeNavigationHud hud;
    private final WeakHashMap<Object,WeakReference<View>> roots=new WeakHashMap<>();
    CarMapHost(Host host,NativePlaceLayer markers,NativeIntervalLayer intervals,NativeNavigationHud hud,ModuleEntry module)throws ReflectiveOperationException {
        this.markers=markers;this.intervals=intervals;this.module=module;
        this.hud=hud;
        controller=host.symbols.carMethod("Controller",host.loader);
        start=host.symbols.carMethod("Start",host.loader);stop=host.symbols.carMethod("Stop",host.loader);
        destroy=host.symbols.carMethod("Destroy",host.loader);content=host.symbols.carMethod("Content",host.loader,View.class);
        root=host.symbols.carRoot(host.loader);
        navigationState=host.symbols.carField("NavState",host.loader);
        updates=host.symbols.carUpdates(host.loader,navigationState.getDeclaringClass());
        if(!root.getDeclaringClass().isAssignableFrom(start.getDeclaringClass())
                ||controller.getReturnType()!=host.cls("bjwk"))throw new NoSuchMethodException("Car map ownership changed");
    }
    boolean active(){for(var ref:roots.values()){View view=ref.get();if(view!=null&&view.isAttachedToWindow())return true;}return false;}
    void attach(Object owner) {
        if(!start.getDeclaringClass().isInstance(owner))return;
        try {
            Object value=root.get(owner);if(!(value instanceof View view))return;
            WeakReference<View> before=roots.get(owner);View old=before==null?null:before.get();
            if(old==view)return;
            if(old!=null)detachLayers(old);
            roots.put(owner,new WeakReference<>(view));
            if(markers!=null)markers.attachCar(view,owner,controller);
            if(intervals!=null)intervals.attachCar(view,owner,controller);
            if(hud!=null)hud.attachCar(view);
            module.debug(DebugFeature.CAR,"Car native map attached");
        }catch(ReflectiveOperationException|RuntimeException error){module.report(DebugFeature.CAR,"Optional car map attachment unavailable",error);}
    }
    void detach(Object owner) {
        var reference=roots.remove(owner);View view=reference==null?null:reference.get();
        if(view!=null){detachLayers(view);module.debug(DebugFeature.CAR,"Car native map detached; own handles released");}
    }
    private void detachLayers(View view){if(markers!=null)markers.detach(view);if(intervals!=null)intervals.detach(view);if(hud!=null)hud.detachCar(view);}
}
