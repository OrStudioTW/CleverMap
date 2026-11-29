package tw.orstudio.clevermap;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class JunctionSpeechTest {
    private final Index route=new Index(List.of(new Point(25,121),new Point(25.02,121)));
    private Camera camera(String address,String direction,Kind kind,String source,double longitude) {
        return new Camera("published",new Point(25.01,longitude),address,direction,60,kind,Position.POINT,"闖紅燈",source);
    }
    private Set<Hit> classify(Camera camera){return JunctionSpeech.confirmed(route,route.match(List.of(camera),30,false));}
    @Test public void twoNamedRoadsAtAnIntersectionAreRequired() {
        for(String text:List.of("中華北路與文賢路口","臺南市北區中華北路一段與文賢路","中華北路／文賢路（北向）","民權街和民族路交叉口"))assertTrue(text,JunctionSpeech.named(text));
        for(String text:List.of("文賢路口","文賢路123號","中華北路彎道","未知路口","中華北路與中華北路","中華北路一段與中華北路二段"))assertFalse(text,JunctionSpeech.named(text));
    }
    @Test public void offsetsAndUncertainLocationsNeverBecomeTheIntersection() {
        for(String text:List.of("中華北路與文賢路口前50公尺","中華北路與文賢路口附近","靠近中華北路與文賢路","中華北路與文賢路口後方","中華北路與文賢路高架下","中華北路與文賢路往市區100m"))assertFalse(text,JunctionSpeech.named(text));
        assertFalse(JunctionSpeech.named(null));assertFalse(JunctionSpeech.named("路".repeat(300)));
    }
    @Test public void selectedRouteAndKnownCorrectDirectionAreBothRequired() {
        assertEquals(1,classify(camera("中華北路與文賢路口","方位角0",Kind.TECHNOLOGY,"aegis:3",121)).size());
        assertEquals(1,classify(camera("中華北路與文賢路口","北向",Kind.SPEED,"7320",121)).size());
        for(String direction:List.of("南向","方位角180","方位角NaN","未知","","雙向不詳","方位角-1"))assertTrue(direction,classify(camera("中華北路與文賢路口",direction,Kind.SPEED,"7320",121)).isEmpty());
    }
    @Test public void nearbyCrossingRoadAndDisabledGeneralFilterCannotConfirmIt() {
        assertTrue(classify(camera("中華北路與文賢路口","東向",Kind.TECHNOLOGY,"test",121)).isEmpty());
        assertTrue(classify(camera("中華北路與文賢路口","北向",Kind.SPEED,"test",121.00025)).isEmpty());
        assertTrue(classify(camera("中華北路與文賢路口","北向",Kind.SPEED,"test",121.001)).isEmpty());
    }
    @Test public void missingSourceProofAndDifferentPointTypesStayUnchanged() {
        assertTrue(classify(camera("中華北路123號","北向",Kind.SPEED,"test",121)).isEmpty());
        assertTrue(classify(camera("中華北路與文賢路口","北向",Kind.SPEED,"aegis:2",121)).isEmpty());
        assertTrue(classify(camera("中華北路與文賢路口","北向",Kind.SECTION,"test",121)).isEmpty());
        assertTrue(JunctionSpeech.confirmed(null,List.of()).isEmpty());
    }
    @Test public void confirmationIsBoundToTheSamePassAlongTheRoute() {
        var camera=camera("中華北路與文賢路口","北向",Kind.SPEED,"test",121);
        assertTrue(JunctionSpeech.confirmed(route,List.of(new Hit(camera,100,0))).isEmpty());
    }
}
