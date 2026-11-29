package tw.orstudio.clevermap;

import android.view.View;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;

/** Own point labels only. A renderer without a native object callback keeps its ordinary marker. */
final class NativePointDetails {
    private final Field backend;
    private final Method label,bind,clear;
    private final Class<?> callback,labeler;
    private final Host host;
    private final ModuleEntry module;
    private final NativeUi ui;
    private final IdentityHashMap<Object,Binding> bindings=new IdentityHashMap<>();
    private final class Binding implements Runnable {
        final Object handle;final WeakReference<View> view;final RouteMatcher.Camera camera;
        Object nativeObject;int attempts;
        Binding(Object handle,View view,RouteMatcher.Camera camera){this.handle=handle;this.view=new WeakReference<>(view);this.camera=camera;}
        @Override public void run(){
            View owner=view.get();if(bindings.get(handle)!=this || owner==null || !owner.isAttachedToWindow())return;
            try {
                Object render=backend.get(handle);
                if(!labeler.isInstance(render))return; // GeoXP returns null; never substitute coordinate hit-testing.
                Object target=label.invoke(render);
                if(target==null){if(++attempts<10)owner.postDelayed(this,100);return;}
                Object listener=Proxy.newProxyInstance(host.loader,new Class<?>[]{callback},(proxy,method,args)->{
                    if(method.getDeclaringClass()==Object.class)return Settings.objectMethod(proxy,method.getName(),args);
                    // Both TAP and LONG_PRESS open the same public announcement, through the host page stack.
                    View tapped=view.get();
                    if(bindings.get(handle)==this && args!=null && args.length==1 && args[0]==nativeObject && tapped!=null)
                        tapped.post(()->{View current=view.get();if(bindings.get(handle)==this && current!=null && current.isAttachedToWindow())ui.openDetails(current.getContext(),camera);});
                    return null;
                });
                bind.invoke(target,listener);nativeObject=target;
                module.debug(DebugFeature.POINT_DETAILS,"Owned point native detail callback bound");
            }catch(ReflectiveOperationException|RuntimeException error){
                if(++attempts<10)owner.postDelayed(this,100);
                else module.report(DebugFeature.POINT_DETAILS,"Optional point detail callback unavailable",error);
            }
        }
    }
    NativePointDetails(Host host,NativeUi ui,ModuleEntry module)throws ReflectiveOperationException {
        this.host=host;this.ui=ui;this.module=module;
        backend=host.field(host.cls("bpap"),"b",Object.class);
        labeler=host.cls("blhv");
        label=host.method(host.cls("blhz"),"j",host.cls("bkhy"));
        callback=host.cls("bjvk");
        var callbacks=Arrays.stream(callback.getMethods()).filter(m->Modifier.isAbstract(m.getModifiers())).collect(java.util.stream.Collectors.toList());
        if(!callback.isInterface() || callbacks.size()!=2 || callbacks.stream().anyMatch(m->m.getReturnType()!=void.class
                || !Arrays.equals(m.getParameterTypes(),new Class<?>[]{Object.class})))throw new NoSuchMethodException("Native point gesture callback shape");
        bind=host.method(host.cls("bkgv"),"g",void.class,callback);
        clear=host.method(host.cls("bkgv"),"e",void.class);
    }
    void attach(Object handle,View view,RouteMatcher.Camera camera){Binding b=new Binding(handle,view,camera);bindings.put(handle,b);b.run();}
    void release(Object handle){
        Binding b=bindings.remove(handle);if(b==null)return;
        View view=b.view.get();if(view!=null)view.removeCallbacks(b);
        if(b.nativeObject!=null)try{clear.invoke(b.nativeObject);}catch(ReflectiveOperationException error){module.report(DebugFeature.POINT_DETAILS,"Owned point detail cleanup unavailable",error);}
    }
}
