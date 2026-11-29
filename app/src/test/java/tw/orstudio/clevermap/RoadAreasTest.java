package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.zip.GZIPOutputStream;
import static tw.orstudio.clevermap.RouteMatcher.*;

public class RoadAreasTest {
    private Point p(double x,double y){return new Point(23+y/111195.08,120+x/(111195.08*Math.cos(Math.toRadians(23))));}
    private List<Point> line(double x,double start,double end){return List.of(p(x,start),p(x,end));}
    private RoadAreas.Way way(long id,double x,RoadAreas.Structure s){return new RoadAreas.Way(id,s,1,line(x,-200,600));}
    private Camera camera(String id,double x,double y,String flags){return new Camera("aegis-"+id,p(x,y),"","方位角0",60,Kind.SPEED,Position.POINT,"","aegis:1",flags);}
    private AegisData.State state(List<Camera> cameras){
        Map<String,AegisData.Entry> rows=new HashMap<>();
        for(Camera c:cameras){String id=c.id().substring(6);List<Point> q=line((c.point().longitude()-120)*111195.08*Math.cos(Math.toRadians(23)),(c.point().latitude()-23)*111195.08-400,(c.point().latitude()-23)*111195.08);
            String raw="{\"j\":\""+q.get(0).latitude()+","+q.get(0).longitude()+"@"+q.get(1).latitude()+","+q.get(1).longitude()+"\"}";
            rows.put(id,new AegisData.Entry(id,1,1,c.point().latitude(),c.point().longitude(),0,60,c.providerFlags(),"","",raw));}
        return new AegisData.State(0,1,0,rows);
    }
    private RoadAreas.Result match(Camera camera,RoadAreas.Structure own,RoadAreas.Structure selected){
        var cameras=List.of(camera);var graph=new RoadAreas.Graph(List.of(way(1,0,own),way(2,20,selected)));
        var route=new Index(line(20,0,500));var raw=route.match(cameras,30,true);assertEquals(1,raw.size());
        return RoadAreas.match(route,raw,RoadAreas.read(state(cameras),graph,cameras),()->false);
    }
    @Test public void nearbyUpperPointIsExcludedOnVerifiedBaseRoad(){
        var r=match(camera("a",0,300,"AEA"),RoadAreas.Structure.BRIDGE,RoadAreas.Structure.BASE);
        assertTrue(r.hits().isEmpty());assertEquals(1,r.count(RoadAreas.Decision.DIFFERENT_ROAD));
    }
    @Test public void nearbyLowerPointIsExcludedOnVerifiedBridge(){assertTrue(match(camera("a",0,300,"AEB"),RoadAreas.Structure.BASE,RoadAreas.Structure.BRIDGE).hits().isEmpty());}
    @Test public void sameRoadIsRetainedAndConfirmed(){
        var c=camera("a",0,300,"AEA");var cameras=List.of(c);var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BRIDGE)));
        var route=new Index(line(0,0,500));var r=RoadAreas.match(route,route.match(cameras,30,true),RoadAreas.read(state(cameras),graph,cameras),()->false);
        assertEquals(1,r.hits().size());assertEquals(1,r.count(RoadAreas.Decision.MATCHED));
    }
    @Test public void bridgeVersusBridgeDoesNotInferAbsoluteFloors(){
        var r=match(camera("a",0,300,"AEA"),RoadAreas.Structure.BRIDGE,RoadAreas.Structure.BRIDGE);
        assertEquals(1,r.hits().size());assertEquals(1,r.count(RoadAreas.Decision.UNKNOWN));
    }
    @Test public void fastSlowNeedSeparateSourceAnchorsAndKeepCorrectCarriageway(){
        var fast=camera("fast",0,300,"ALF");var slow=camera("slow",20,350,"ALS");var cameras=List.of(fast,slow);
        var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BASE),way(2,20,RoadAreas.Structure.BASE)));
        var route=new Index(line(20,0,500));var r=RoadAreas.match(route,route.match(cameras,30,true),RoadAreas.read(state(cameras),graph,cameras),()->false);
        assertEquals(List.of(slow),r.hits().stream().map(Hit::camera).toList());
        assertEquals(1,r.count(RoadAreas.Decision.DIFFERENT_ROAD));assertEquals(1,r.count(RoadAreas.Decision.MATCHED));
    }
    @Test public void roadCategoryAloneDoesNotInventFastSlow(){
        var r=match(camera("a",0,300,"ALF"),RoadAreas.Structure.BASE,RoadAreas.Structure.BASE);
        assertEquals(1,r.hits().size());assertEquals(1,r.count(RoadAreas.Decision.UNKNOWN));
    }
    @Test public void sourceLaneConflictOnSameWayRemainsUnknown(){
        var fast=camera("f",0,300,"ALF");var sameWaySlow=camera("s",0,350,"ALS");var otherSlow=camera("o",20,350,"ALS");var cameras=List.of(fast,sameWaySlow,otherSlow);
        var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BASE),way(2,20,RoadAreas.Structure.BASE)));
        var route=new Index(line(20,0,500));var raw=route.match(List.of(fast),30,true);var r=RoadAreas.match(route,raw,RoadAreas.read(state(cameras),graph,cameras),()->false);
        assertEquals(1,r.hits().size());assertEquals(1,r.count(RoadAreas.Decision.UNKNOWN));
    }
    @Test public void overlappingRoadIdentitiesCannotExclude(){
        var c=camera("a",0,300,"AEA");var cameras=List.of(c);
        var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BRIDGE),way(2,20,RoadAreas.Structure.BASE),way(3,20,RoadAreas.Structure.BRIDGE)));
        var route=new Index(line(20,0,500));var r=RoadAreas.match(route,route.match(cameras,30,true),RoadAreas.read(state(cameras),graph,cameras),()->false);
        assertEquals(1,r.hits().size());assertEquals(1,r.count(RoadAreas.Decision.UNKNOWN));
    }
    @Test public void shortRoutePrefixAndMissingGraphRetainCandidates(){
        var c=camera("a",0,50,"AEA");var cameras=List.of(c);var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BRIDGE),way(2,20,RoadAreas.Structure.BASE)));
        var route=new Index(line(20,0,500));var raw=route.match(cameras,30,true);
        assertEquals(raw,RoadAreas.match(route,raw,RoadAreas.read(state(cameras),graph,cameras),()->false).hits());
        assertEquals(raw,RoadAreas.match(route,raw,RoadAreas.Catalog.EMPTY,()->false).hits());
    }
    @Test public void changedCameraRecordCannotReuseOldRoadAssociation(){
        var c=camera("a",0,300,"AEA");var cameras=List.of(c);var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BRIDGE),way(2,20,RoadAreas.Structure.BASE)));
        var catalog=RoadAreas.read(state(cameras),graph,cameras);assertSame(cameras,catalog.owner);
        var changed=new Camera(c.id(),c.point(),"changed",c.direction(),c.limit(),c.kind(),c.position(),c.description(),c.source(),c.providerFlags());
        var route=new Index(line(20,0,500));var raw=route.match(List.of(changed),30,true);assertEquals(raw,RoadAreas.match(route,raw,catalog,()->false).hits());
    }
    @Test public void contradictoryAndUnsupportedSourceStayUnknown(){
        for(String flags:List.of("AEA;AEB","AEA;AKF","ALF;ALS","AFW;AKF","unknown","")) {
            var c=camera("a",0,300,flags);var cameras=List.of(c);var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BRIDGE),way(2,20,RoadAreas.Structure.BASE)));
            var route=new Index(line(20,0,500));var raw=route.match(cameras,30,true);assertEquals(raw,RoadAreas.match(route,raw,RoadAreas.read(state(cameras),graph,cameras),()->false).hits());
        }
    }
    @Test public void malformedApproachDoesNotDeleteCamera(){
        var c=camera("a",0,300,"AEA");var cameras=List.of(c);var old=state(cameras).rows().get("a");
        for(String path:List.of("","0,0@23,120","23,120@bad","NaN,120@23,120")) {
            var entry=new AegisData.Entry(old.id(),1,1,old.latitude(),old.longitude(),0,60,"AEA","","","{\"j\":\""+path+"\"}");
            var graph=new RoadAreas.Graph(List.of(way(1,0,RoadAreas.Structure.BRIDGE),way(2,20,RoadAreas.Structure.BASE)));var route=new Index(line(20,0,500));var raw=route.match(cameras,30,true);
            assertEquals(raw,RoadAreas.match(route,raw,RoadAreas.read(new AegisData.State(0,1,0,Map.of("a",entry)),graph,cameras),()->false).hits());
        }
    }
    @Test public void cancellationNeverReturnsPartialExclusions(){
        var c=camera("a",0,300,"AEA");var route=new Index(line(20,0,500));
        try{RoadAreas.match(route,route.match(List.of(c),30,true),RoadAreas.Catalog.EMPTY,()->true);fail();}catch(CancellationException expected){}
    }
    @Test public void graphRejectsDuplicateIdentitiesAndUnsupportedSchema()throws Exception {
        String way="{\"id\":1,\"tags\":{},\"points\":[[230000000,1200000000],[230010000,1200000000]]}";
        for(String bad:List.of("{\"schema\":2,\"ways\":["+way+"]}","{\"schema\":1,\"ways\":["+way+","+way+"]}","{\"schema\":1,\"ways\":[]}")) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();try(var gzip=new GZIPOutputStream(out)){gzip.write(bad.getBytes(StandardCharsets.UTF_8));}
            try{RoadAreas.graph(new ByteArrayInputStream(out.toByteArray()));fail(bad);}catch(IOException expected){}
        }
    }
}
