package tw.orstudio.clevermap;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class NativeSoundServiceTest {
    static class Manager {public Object listeners=new HashSet<>();}
    static class Service {public Manager manager;Service(Manager m){manager=m;}}
    static class Listener {public Service service;Listener(Service s){service=s;}}
    static Object find(Manager manager)throws Exception {
        return NativeAlertHost.soundService(manager,Manager.class.getField("listeners"),Listener.class.getField("service"),Service.class.getField("manager"));
    }
    @SuppressWarnings("unchecked") static void add(Manager m,Object v){((Collection<Object>)m.listeners).add(v);}
    @Test public void quietServiceDoesNotRequireAudioJob()throws Exception {
        Manager m=new Manager();Service s=new Service(m);add(m,new Listener(s));assertSame(s,find(m));
    }
    @Test public void lateLookupUsesAlreadyRegisteredListener()throws Exception {
        Manager m=new Manager();Service s=new Service(m);add(m,new Object());add(m,new Listener(s));add(m,new Listener(s));assertSame(s,find(m));
    }
    @Test public void foreignManagerAndRemovedListenerAreRejected()throws Exception {
        Manager m=new Manager();add(m,new Listener(new Service(new Manager())));assertNull(find(m));
        ((Collection<?>)m.listeners).clear();assertNull(find(m));
    }
    @Test public void ambiguousServicesRemainUnknown()throws Exception {
        Manager m=new Manager();add(m,new Listener(new Service(m)));add(m,new Listener(new Service(m)));assertNull(find(m));
    }
    @Test public void missingAndUnknownEntriesRemainUnknown()throws Exception {
        assertNull(find(null));Manager m=new Manager();add(m,null);add(m,new Listener(null));add(m,new Object());assertNull(find(m));m.listeners=null;assertNull(find(m));
    }
}
