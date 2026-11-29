package tw.orstudio.clevermap;

import android.view.*;
import java.lang.ref.WeakReference;
import java.util.*;

/** Bounded native additions; only source-confirmed paths matching the selected route are drawn. */
final class NativeIntervalLayer {
    private final MapHost map;private final NativeIntervalHost host;private final Settings settings;private final RouteEngine engine;private final ModuleEntry module;
    private final WeakHashMap<View,Layer> layers=new WeakHashMap<>();
    NativeIntervalLayer(MapHost map,NativeIntervalHost host,Settings settings,RouteEngine engine,ModuleEntry module){this.map=map;this.host=host;this.settings=settings;this.engine=engine;this.module=module;}
    void attach(View view){attach(view,null,null);}
    void attachCar(View view,Object delegate,java.lang.reflect.Method getter){attach(view,delegate,getter);}
    private void attach(View view,Object delegate,java.lang.reflect.Method getter){if(layers.containsKey(view))return;var layer=new Layer(view,delegate,getter);layers.put(view,layer);view.getViewTreeObserver().addOnPreDrawListener(layer);layer.sync();}
    void detach(View view){var layer=layers.remove(view);if(layer==null)return;layer.closed=true;view.removeCallbacks(layer);if(view.getViewTreeObserver().isAlive())view.getViewTreeObserver().removeOnPreDrawListener(layer);layer.clear();}
    void refresh(){for(var layer:new ArrayList<>(layers.values()))layer.sync();}
    private record Line(IntervalData.Zone zone,int color){}
    private final class Layer implements ViewTreeObserver.OnPreDrawListener,Runnable {
        final WeakReference<View> owner;final Map<String,Object> handles=new LinkedHashMap<>();final Map<String,Line> drawn=new HashMap<>();
        Map<String,Line> desired=Map.of();Object controller;List<IntervalData.Match> previous;String state="";boolean closed,scheduled,failed;
        final WeakReference<Object> car;final java.lang.reflect.Method carController;
        Layer(View view,Object delegate,java.lang.reflect.Method getter){owner=new WeakReference<>(view);car=new WeakReference<>(delegate);carController=getter;}
        boolean passed(IntervalData.Match match){return carController==null?engine.intervalPassed(match):engine.carIntervalPassed(match);}
        public boolean onPreDraw(){sync();return true;}
        void sync(){
            View view=owner.get();if(closed||view==null||!view.isAttachedToWindow())return;
            try {
                Object delegate=car.get();if(carController!=null&&delegate==null){clear();return;}
                Object next=carController==null?map.controller.invoke(view):carController.invoke(delegate);
                if(next!=controller){if(!clear())return;controller=next;previous=null;failed=false;}
                var ranges=settings.intervalRange()?(carController==null?engine.intervalRanges():engine.carIntervalRanges()):List.<IntervalData.Match>of();
                var session=engine.intervalSnapshot();String status=session.phase()+":"+(session.match()==null?"":session.match().zone().id())+":"+(Double.isFinite(session.averageKph())&&session.match()!=null&&session.match().zone().limit()>0&&session.averageKph()>session.match().zone().limit()+1);
                status+=":"+ranges.stream().filter(this::passed).count();
                if(ranges==previous && status.equals(state))return;previous=ranges;state=status;
                Map<String,Line> wanted=new LinkedHashMap<>();
                for(var match:ranges) {
                    int color=passed(match)?0xaa757575:0xaa1565c0;
                    if(session.match()!=null && session.match().zone().id().equals(match.zone().id()))color=switch(session.phase()) {
                        case TRACKING->Double.isFinite(session.averageKph())&&match.zone().limit()>0&&session.averageKph()>match.zone().limit()+1?0xaad32f2f:0xaaef6c00;
                        case COMPLETE,INVALID,PARTIAL->0xaa757575;default->color;
                    };
                    wanted.put(match.zone().id()+":"+Math.round(match.start()),new Line(match.zone(),color));
                }
                desired=wanted;
                if(!failed && controller!=null && !scheduled){scheduled=true;view.postOnAnimation(this);}
            }catch(ReflectiveOperationException|RuntimeException error){failed=true;clear();module.report(DebugFeature.INTERVAL_PATH,"Optional interval path unavailable",error);}
        }
        public void run(){
            scheduled=false;View view=owner.get();if(closed||failed||view==null)return;
            try {
                int operations=0;
                for(String key:new ArrayList<>(handles.keySet()))if(!Objects.equals(drawn.get(key),desired.get(key))){host.release.invoke(handles.get(key));handles.remove(key);drawn.remove(key);module.debug(DebugFeature.INTERVAL_PATH,"Native interval path released");if(++operations>=2)break;}
                for(var entry:desired.entrySet())if(operations<2 && !handles.containsKey(entry.getKey())) {
                    Object handle=host.create(controller,entry.getValue().zone().corridor(),entry.getValue().color());handles.put(entry.getKey(),handle);drawn.put(entry.getKey(),entry.getValue());module.debug(DebugFeature.INTERVAL_PATH,"Native interval path created");operations++;
                }
                if(!drawn.equals(desired)){scheduled=true;view.postOnAnimation(this);}
                if(settings.debugging(DebugFeature.INTERVAL_PATH))module.debug(DebugFeature.INTERVAL_PATH,"interval paths owned="+handles.size()+" desired="+desired.size()+" phase="+engine.intervalSnapshot().phase());
            }catch(ReflectiveOperationException|RuntimeException error){failed=true;clear();module.report(DebugFeature.INTERVAL_PATH,"Optional interval path rendering unavailable",error);}
        }
        boolean clear(){
            for(String key:new ArrayList<>(handles.keySet()))try{host.release.invoke(handles.get(key));handles.remove(key);drawn.remove(key);module.debug(DebugFeature.INTERVAL_PATH,"Native interval path released");}
            catch(ReflectiveOperationException|RuntimeException error){module.report(DebugFeature.INTERVAL_PATH,"Own interval path release unavailable",error);}
            if(settings.debugging(DebugFeature.INTERVAL_PATH))module.debug(DebugFeature.INTERVAL_PATH,"interval paths cleared owned="+handles.size());
            return handles.isEmpty();
        }
    }
}
