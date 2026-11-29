package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class StepPlacementTest {
    @Test public void longRouteKeepsEveryReminderAndDividerAnchor() {
        var boundaries = new ArrayList<StepPlacement.Boundary>();
        var hits = new ArrayList<RouteMatcher.Hit>();
        for (int i=0;i<10000;i++) {
            boundaries.add(new StepPlacement.Boundary(2*i,i*100+100));
            hits.add(hit("camera"+i,i*100+50));
        }
        var result=StepPlacement.place(boundaries,hits,0);
        assertEquals(10000,result.size());
        for(int i=0;i<result.size();i++) {
            assertEquals(2*i,result.get(i).row());assertTrue(result.get(i).anchored());
            assertEquals("camera"+i,result.get(i).hit().camera().id());
        }
    }
    @Test public void subMeterBackwardBoundaryPreservesPreviousFirstMatchSemantics() {
        var result=StepPlacement.place(List.of(new StepPlacement.Boundary(1,100),new StepPlacement.Boundary(2,99.5),
                new StepPlacement.Boundary(3,200)),List.of(hit("a",99.8),hit("b",100.1)),0);
        assertEquals(List.of(1,3),result.stream().map(StepPlacement.Placement::row).toList());
    }
    private static RouteMatcher.Hit hit(String id, double distance) {
        return new RouteMatcher.Hit(new RouteMatcher.Camera(id, new RouteMatcher.Point(23, 120), "test only", "", 60), distance, 0);
    }
    @Test public void camerasAppearBeforeTheirNextManeuverAndPreserveSameSegmentOrder() {
        var p = StepPlacement.place(List.of(new StepPlacement.Boundary(0, 130), new StepPlacement.Boundary(1, 320),
                new StepPlacement.Boundary(3, 1400)), List.of(hit("a", 80), hit("b", 200), hit("c", 250), hit("d", 900)), 0);
        assertEquals(List.of(0, 1, 1, 3), p.stream().map(StepPlacement.Placement::row).toList());
        assertEquals(List.of("a", "b", "c", "d"), p.stream().map(v -> v.hit().camera().id()).toList());
        assertTrue(p.stream().allMatch(StepPlacement.Placement::anchored));
    }
    @Test public void passedCamerasAreRemovedButRepeatedFutureOccurrencesRemain() {
        var p = StepPlacement.place(List.of(new StepPlacement.Boundary(4, 500)), List.of(hit("same", 20), hit("same", 450)), 100);
        assertEquals(1, p.size()); assertEquals(450, p.get(0).hit().fromStartMeters(), 0);
    }
    @Test public void unknownAnchorsAreExplicitlyUnplaced() {
        var p = StepPlacement.place(List.of(new StepPlacement.Boundary(1, Double.NaN)), List.of(hit("a", 100)), 0);
        assertEquals(0, p.get(0).row()); assertFalse(p.get(0).anchored());
    }
    @Test public void backwardsStepBoundariesCannotAttachCamerasToWrongIntersection() {
        var p = StepPlacement.place(List.of(new StepPlacement.Boundary(1, 200), new StepPlacement.Boundary(3, 100),
                new StepPlacement.Boundary(5, 500)), List.of(hit("a", 300)), 0);
        assertEquals(5, p.get(0).row());
    }
    @Test public void stepAnchorFallbackKeepsTheFutureOccurrenceOnALoop() {
        var a = new RouteMatcher.Point(23, 120);
        var b = new RouteMatcher.Point(23, 120.01);
        var route = List.of(a, b, a, b);
        double[] distance = RouteMatcher.cumulative(route);
        assertEquals(distance[2], RouteMatcher.position(route, a, distance[1], 5), 1);
    }
}
