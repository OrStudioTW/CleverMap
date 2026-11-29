package tw.orstudio.clevermap;
import com.google.gson.*;
import org.junit.*;
import static org.junit.Assert.*;
import java.nio.file.*;
import java.util.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Actual public native route captures and independent OSM/source data, not synthetic proof of a road test. */
public class RoadAreasPublicRoutesTest {
    private static List<Camera> cameras;private static RoadAreas.Catalog catalog;
    @BeforeClass public static void load()throws Exception {
        var state=AegisData.decode(Files.readAllBytes(Path.of("src/main/assets/aegis-catalog.bin")));cameras=AegisData.cameras(state,true);
        RoadAreas.Graph graph;try(var in=Files.newInputStream(Path.of("src/main/assets/road-context-roads.bin"))){graph=RoadAreas.graph(in);}
        assertEquals(25098,graph.ways.size());catalog=RoadAreas.read(state,graph,cameras);assertFalse(catalog.sources.isEmpty());
    }
    private RoadAreas.Result route(String profile)throws Exception {
        var v=JsonParser.parseString(new String(Files.readAllBytes(Path.of("src/test/resources/road-areas",profile+".json")),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();List<Point> p=new ArrayList<>();
        for(var row:v.getAsJsonArray("points")){var a=row.getAsJsonArray();p.add(new Point(a.get(0).getAsDouble(),a.get(1).getAsDouble()));}
        var index=new Index(p);return RoadAreas.match(index,EnforcementData.match(index,cameras,30,true,()->false),catalog,()->false);
    }
    private void decision(RoadAreas.Result result,String id,RoadAreas.Decision expected) {
        var values=result.decisions().entrySet().stream().filter(e->e.getKey().camera().id().equals("aegis-"+id)).toList();assertFalse(id,values.isEmpty());
        for(var entry:values)assertEquals(id,expected,entry.getValue());
        assertEquals(expected!=RoadAreas.Decision.DIFFERENT_ROAD,result.hits().stream().anyMatch(h->h.camera().id().equals("aegis-"+id)));
    }
    @Test public void slowCarriagewayExcludesNearbyFastCameraAndKeepsSlow()throws Exception {
        var r=route("heping-east-main");decision(r,"A30300005200",RoadAreas.Decision.DIFFERENT_ROAD);decision(r,"A30300005300",RoadAreas.Decision.MATCHED);
    }
    @Test public void surfaceRouteExcludesNearbyUpperCamera()throws Exception {decision(route("jianguo-south-short"),"A30300007100",RoadAreas.Decision.DIFFERENT_ROAD);}
    @Test public void upperRouteKeepsUpperCamera()throws Exception {decision(route("jianguo-south-long"),"A30300007100",RoadAreas.Decision.MATCHED);}
    @Test public void bridgeRouteExcludesNearbyLowerCamerasAndKeepsUpper()throws Exception {
        var r=route("xinsheng-south-long");decision(r,"A30300006700",RoadAreas.Decision.DIFFERENT_ROAD);decision(r,"U71025114123",RoadAreas.Decision.DIFFERENT_ROAD);decision(r,"A30300007100",RoadAreas.Decision.MATCHED);
    }
    @Test public void twoElevatedLevelsRemainUnknown()throws Exception {decision(route("xinsheng-south-short"),"U80111123036",RoadAreas.Decision.UNKNOWN);}
}
