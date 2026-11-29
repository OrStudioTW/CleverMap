package tw.orstudio.clevermap;

import org.junit.Test;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class RouteIndexTest {
    @Test public void randomizedLoopMatchesFrozenPreviousAlgorithmIncludingRepeatedPasses() {
        Random random = new Random(102);
        List<Point> route = new ArrayList<>();
        for (int i=0;i<2000;i++) route.add(new Point(25 + .02*Math.sin(i*.01),121.5 + .02*Math.sin(i*.02)));
        List<Camera> cameras = new ArrayList<>();
        String[] directions = {"雙向","南往北","東往西","未知","東西雙向"};
        for (int i=0;i<300;i++) {
            Point p = route.get(random.nextInt(route.size()));
            cameras.add(new Camera("p"+i,new Point(p.latitude() + (random.nextDouble()-.5)*.001,
                    p.longitude() + (random.nextDouble()-.5)*.001),"synthetic",directions[i%5],60));
        }
        Index index = new Index(route);
        for (boolean filter : List.of(false,true)) for(double tolerance: List.of(5.0,30.0,75.0)) {
            List<Hit> before = BruteForceRoute.match(route,cameras,tolerance,filter);
            assertFalse(before.isEmpty());
            assertEquals(before,index.match(cameras,tolerance,filter));
        }
    }
    @Test public void longRoutePrunesDistantSegmentsWithoutDroppingPositiveCandidates() {
        List<Point> route = new ArrayList<>();
        for(int i=0;i<=40000;i++) route.add(new Point(23+1.45*i/40000,120.2));
        Index index = new Index(route);
        Point middle = route.get(20000);
        assertTrue(index.candidates(middle,75,()->false).size()<100);
        var camera = new Camera("positive",middle,"synthetic","",60);
        assertEquals(BruteForceRoute.match(route,List.of(camera),30,false),index.match(List.of(camera),30,false));
        assertEquals(index.meters(20000),index.position(middle,0,75),.001);
        assertTrue(index.candidates(new Point(25,122),75,()->false).isEmpty());
    }
    @Test public void repeatedStepAnchorsRetainFutureOccurrenceAndExactMinimumSemantics() {
        var a=new Point(23,120);var b=new Point(23,120.01);
        var route=List.of(a,b,a,b,a);
        Index index=new Index(route);
        for(double minimum:List.of(0.0,1000.0,2000.0,3000.0,5000.0)) {
            double expected=BruteForceRoute.position(route,a,minimum,75);
            assertEquals(expected,index.position(a,minimum,75),.00001);
        }
    }
    @Test(expected=CancellationException.class) public void supersededIndexBuildCancelsBeforeCompletion() {
        var route=new ArrayList<Point>();for(int i=0;i<40000;i++)route.add(new Point(23+i*.00001,120));
        AtomicInteger polls=new AtomicInteger();
        new Index(route,()->polls.incrementAndGet()>4);
    }
    @Test(expected=CancellationException.class) public void supersededMatchingCancelsInsideTreeQuery() {
        var route=new ArrayList<Point>();for(int i=0;i<40000;i++)route.add(new Point(23+i*.00001,120));
        Index index=new Index(route);AtomicInteger polls=new AtomicInteger();
        index.match(List.of(new Camera("cancel",route.get(20000),"","",60)),30,false,()->polls.incrementAndGet()>4);
    }
}
