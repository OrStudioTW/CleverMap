package tw.orstudio.clevermap;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class RouteMatcherTest {
    private final Point south = new Point(25, 121.5), north = new Point(25.01, 121.5);
    private Camera camera(String id, double lat, double lon, String direction) {
        return new Camera(id, new Point(lat, lon), "Test location", direction, 60);
    }

    @Test public void matchesInteriorOfLongSegmentWithoutNearbyVertices() {
        var hits = match(List.of(south, north), List.of(camera("a", 25.005, 121.5, "南往北")), 30, true);
        assertEquals(1, hits.size());
        assertEquals(555.9754, hits.get(0).fromStartMeters(), 0.1);
        assertEquals(0, hits.get(0).lateralMeters(), 0.01);
    }
    @Test public void excludesNearbyParallelRoadBeyondThreshold() {
        assertTrue(match(List.of(south, north), List.of(camera("a", 25.005, 121.5005, "雙向")), 30, true).isEmpty());
    }
    @Test public void excludesOpposingDirectionButAllowsFilterOff() {
        var cameras = List.of(camera("a", 25.005, 121.5, "北往南"));
        assertTrue(match(List.of(south, north), cameras, 30, true).isEmpty());
        assertEquals(1, match(List.of(south, north), cameras, 30, false).size());
    }
    @Test public void retainsUnknownDirectionWithoutInventingBearing() {
        assertEquals(1, match(List.of(south, north), List.of(camera("a", 25.005, 121.5, "鏡頭朝向待確認")), 30, true).size());
    }
    @Test public void distinguishesBidirectionalAxes() {
        assertTrue(directionAccepts("南北雙向", 0));
        assertTrue(directionAccepts("南北雙向", 180));
        assertFalse(directionAccepts("東西雙向", 0));
        assertTrue(directionAccepts("東西雙向", 270));
    }
    @Test public void mergesAdjacentSegmentsAtSameCamera() {
        var middle = new Point(25.005, 121.5);
        assertEquals(1, match(List.of(south, middle, north), List.of(camera("a", 25.005, 121.5, "雙向")), 30, true).size());
    }
    @Test public void keepsRepeatedPassesOnReturnJourney() {
        var hits = match(List.of(south, north, south), List.of(camera("a", 25.005, 121.5, "雙向")), 30, true);
        assertEquals(2, hits.size());
        assertTrue(hits.get(1).fromStartMeters() > hits.get(0).fromStartMeters() + 1000);
    }
    @Test public void routeOrderWinsOverInputAndEuclideanDistance() {
        var hits = match(List.of(south, north), List.of(camera("far", 25.009, 121.5, "雙向"),
                camera("near", 25.001, 121.5, "雙向")), 30, true);
        assertEquals("near", hits.get(0).camera().id());
        assertEquals("far", hits.get(1).camera().id());
    }
    @Test public void doesNotProjectCamerasBeyondRouteEndpoint() {
        assertTrue(match(List.of(south, north), List.of(camera("a", 25.011, 121.5, "雙向")), 30, true).isEmpty());
    }
    @Test public void toleratesDuplicateVerticesWithoutNaN() {
        var hits = match(List.of(south, south, north), List.of(camera("a", 25.005, 121.5, "雙向")), 30, true);
        assertEquals(1, hits.size());
        assertTrue(Double.isFinite(hits.get(0).fromStartMeters()));
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsInvalidCoordinates() {
        new Point(Double.NaN, 121);
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsMissingRoute() {
        match(List.of(), List.of(), 30, true);
    }
}
