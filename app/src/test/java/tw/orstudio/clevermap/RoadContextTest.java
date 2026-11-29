package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class RoadContextTest {
    private RouteMatcher.Camera camera(String flags) {
        return new RouteMatcher.Camera("id", new RouteMatcher.Point(23,120), "addr", "", 60, RouteMatcher.Kind.TECHNOLOGY, RouteMatcher.Position.POINT, "desc", "aegis:1", flags);
    }
    @Test public void unknownDoesNotGroupWithKnown() {
        assertFalse(RoadContext.compatible(camera(""), camera("AEA")));
        assertFalse(RoadContext.compatible(camera("AEA"), camera("")));
    }
    @Test public void contradictoryUpperLowerDoesNotGroup() {
        assertFalse(RoadContext.compatible(camera("AEA;AEB"), camera("AEA")));
        assertFalse(RoadContext.compatible(camera("AEA;AEB"), camera("AEB")));
    }
    @Test public void exactKnownContextGroups() {
        assertTrue(RoadContext.compatible(camera("AEA;AFW"), camera("AEA;AFW")));
    }
    @Test public void unknownOnlyGroupsUnknown() {
        assertTrue(RoadContext.compatible(camera(""), camera("")));
    }
    @Test public void knownStatus() {
        assertTrue(RoadContext.known(camera("AKF")));
        assertFalse(RoadContext.known(camera("")));
    }
    @Test public void eachSourceFlagStaysSeparateFromEnforcementAndOtherDimensions() {
        assertEquals(Set.of(RoadContext.UPPER,RoadContext.FREEWAY,RoadContext.FAST_LANE),RoadContext.of(camera(" AEA ; AFW ;ALF;ABR")));
        assertEquals(Set.of(RoadContext.LOWER,RoadContext.SURFACE,RoadContext.SLOW_LANE),RoadContext.of(camera("AEB;AKF;ALS")));
        assertFalse(RoadContext.compatible(camera("AEA;ALF"),camera("AEA;ALS")));
        assertFalse(RoadContext.compatible(camera("AEA;AFW"),camera("AEA")));
        assertFalse(RoadContext.compatible(camera("ALF;ALS"),camera("ALF;ALS")));
        assertTrue(RoadContext.conflicting(camera("ALF;ALS")));
        assertFalse(RoadContext.conflicting(camera("AEA;AKF")));
        assertEquals(Set.of(RoadContext.UNKNOWN),RoadContext.of(camera("XAEA;ABR;unknown")));
    }
    @Test public void nearbySameAddressCamerasOnDifferentLevelsAreNeverCollapsed() {
        var upper=camera("AEA;AMD");var lower=camera("AEB;AMD");var unknown=camera("AMD");
        for(var b:List.of(lower,unknown,camera("AEA;AEB;AMD"))) {
            var hits=List.of(new RouteMatcher.Hit(upper,100,0),new RouteMatcher.Hit(b,101,0));
            assertEquals(2,AlertSites.announcements(hits).size());
            assertEquals(100,AlertSites.passageEnds(hits,hits).get(hits.get(0)),0);
        }
        var same=List.of(new RouteMatcher.Hit(upper,100,0),new RouteMatcher.Hit(camera("AEA;AMD"),101,0));
        assertEquals(1,AlertSites.announcements(same).size());
    }
}
