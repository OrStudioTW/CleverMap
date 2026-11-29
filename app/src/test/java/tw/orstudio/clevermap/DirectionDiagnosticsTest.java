package tw.orstudio.clevermap;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class DirectionDiagnosticsTest {
    private final RouteMatcher.Index route=new RouteMatcher.Index(List.of(new RouteMatcher.Point(25,121.5),new RouteMatcher.Point(25.01,121.5)));
    private final List<RouteMatcher.Camera> cameras=List.of(new RouteMatcher.Camera("right",new RouteMatcher.Point(25.005,121.5),"","南往北",60),new RouteMatcher.Camera("wrong",new RouteMatcher.Point(25.006,121.5),"","北往南",60));
    @Test public void recordsHeadingRejectionWithoutChangingResult(){
        List<RouteMatcher.DirectionEvent> events=new ArrayList<>();var expected=route.match(cameras,30,true,()->false);
        assertEquals(expected,route.match(cameras,30,true,()->false,events::add));assertEquals(2,events.size());assertTrue(events.get(0).accepted());assertFalse(events.get(1).accepted());
    }
    @Test public void observerFailureCannotChangeDirectionOrCancelLogic(){
        assertEquals(route.match(cameras,30,true),route.match(cameras,30,true,()->false,v->{throw new IllegalStateException();}));
        assertEquals(2,route.match(cameras,30,false,()->false,v->{throw new IllegalStateException();}).size());
    }
}
