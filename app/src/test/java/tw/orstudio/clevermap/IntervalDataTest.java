package tw.orstudio.clevermap;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class IntervalDataTest {
    private AegisData.State state(String path,String details,int type) {
        String wire="{\"j\":\""+path+"\"}";
        var entry=new AegisData.Entry("A1",1,type,25,121,0,60,"AVG",details,"道路",wire);
        return new AegisData.State(1,1,0,Map.of("A1",entry));
    }
    private final String path="25,121@25.001,121@25.002,121";
    private final String details="avg_end=25.002@121|avg_len=222|avg_sec=14|end_angle=0";
    @Test public void retainsSourceVerticesAndRejectsReferenceOrMissingRoad() {
        var zones=IntervalData.read(state(path,details,1));assertEquals(1,zones.size());assertEquals(3,zones.get(0).corridor().size());
        assertTrue(IntervalData.read(state("",details,1)).isEmpty());assertTrue(IntervalData.read(state(path,"avg_len=222",1)).isEmpty());
        assertTrue(IntervalData.read(state(path,details,0)).isEmpty());
    }
    @Test public void mismatchedLengthAndEndpointsCannotCreateZone() {
        assertTrue(IntervalData.read(state(path,details.replace("222","2000"),1)).isEmpty());
        assertTrue(IntervalData.read(state(path,details.replace("25.002@121","25.02@121"),1)).isEmpty());
    }
    @Test public void completeEndpointPairDoesNotPermitADifferentMiddleRoad() {
        var zones=IntervalData.read(state(path,details,1));
        var detour=new Index(List.of(new Point(25,121),new Point(25.001,121.001),new Point(25.002,121)));
        assertTrue(IntervalData.match(detour,zones,false,()->false).isEmpty());
    }
    @Test public void categoryAndMovingFiltersAlsoGateIntervalTracking() {
        var state=state(path,details,2);var zones=IntervalData.read(state);assertEquals(1,zones.size());
        assertEquals(1,IntervalData.select(zones,AegisData.cameras(state,true)).size());
        assertTrue(IntervalData.select(zones,AegisData.cameras(state,false)).isEmpty());
        assertTrue(IntervalData.select(zones,List.of()).isEmpty());
    }
    @Test public void navigationCreatedInsideARealCorridorIsExplicitlyIncomplete() {
        var zones=IntervalData.read(state(path,details,1));
        var inside=new Index(List.of(new Point(25.001,121),new Point(25.002,121)));
        var matches=IntervalData.match(inside,zones,true,()->false);assertEquals(1,matches.size());assertTrue(matches.get(0).start()<0);
        var session=new IntervalSession();session.update(1,true,0,1000,1000,1000,matches);
        assertEquals(IntervalSession.Phase.PARTIAL,session.snapshot(1000).phase());assertTrue(Double.isNaN(session.snapshot(1000).averageKph()));
    }
    @Test public void nearbyMiddleEntryOnADifferentRoadDoesNotBecomeAnInterval() {
        var zones=IntervalData.read(state(path,details,1));
        var adjacent=new Index(List.of(new Point(25.001,121.001),new Point(25.002,121)));
        assertTrue(IntervalData.match(adjacent,zones,false,()->false).isEmpty());
    }
}
