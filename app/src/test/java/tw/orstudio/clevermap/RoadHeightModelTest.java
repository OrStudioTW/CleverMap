package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.GZIPOutputStream;

public class RoadHeightModelTest {
    private JsonObject fixture() {
        return JsonParser.parseString("{\"schema\":1,\"modelVersion\":\"synthetic\",\"declaredVerticalWkid\":5773,\"reference\":[121,25],\"scale\":[100000,110000],\"actualDatumVerified\":false,\"qualityVerified\":false,\"coverageComplete\":false,\"publicationCoherent\":false,\"areas\":[{\"id\":\"lower\",\"structure\":\"0\",\"heightError\":null},{\"id\":\"upper\",\"structure\":\"4\",\"heightError\":null}],\"triangles\":[[0,0,0,4,10,0,5,0,10,6],[1,0,0,12,10,0,13,0,10,14]],\"bindings\":[{\"cameraId\":\"fixture\",\"areaId\":\"lower\",\"latitude\":25,\"longitude\":121,\"physicalVerified\":false}]}").getAsJsonObject();
    }
    private byte[] packed(JsonObject root)throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(var gzip=new GZIPOutputStream(bytes)){gzip.write(root.toString().getBytes(StandardCharsets.UTF_8));}return bytes.toByteArray();
    }
    private RoadHeightModel model()throws IOException{return RoadHeightModel.read(new ByteArrayInputStream(packed(fixture())));}
    private HeightEvidence.Position at(double x,double y){return new HeightEvidence.Position(25+y/110000,121+x/100000);}
    @Test public void overlappingOriginalDecksAreBothRetainedWithConservativeZRanges()throws Exception {
        var m=model();var q=m.query(at(2,2),0);assertEquals(Set.of("lower","upper"),q.identities());assertEquals(4,q.surfaces().get(0).low(),0);assertEquals(6,q.surfaces().get(0).high(),0);assertFalse(m.actualDatumVerified);assertFalse(m.coverageComplete);
    }
    @Test public void horizontalRadiusIncludesEdgeIntersectionsAndCannotBecomeAHardEnvelope()throws Exception {
        var m=model();assertTrue(m.query(at(-1,1),0).surfaces().isEmpty());assertEquals(2,m.query(at(-1,1),2).surfaces().size());assertFalse(m.qualityVerified);
    }
    @Test public void missingAreaOutsideExtractAndInvalidRadiiReturnNoInventedSurface()throws Exception {
        var m=model();assertTrue(m.query(at(100,100),1).surfaces().isEmpty());for(double r:new double[]{Double.NaN,-1,101})assertTrue(m.query(at(2,2),r).surfaces().isEmpty());assertTrue(m.query(HeightEvidence.Position.UNKNOWN,1).surfaces().isEmpty());
    }
    @Test public void badIdentityGeometryAndTruncationDisableTheOptionalModel()throws Exception {
        var f=fixture();f.getAsJsonArray("triangles").get(0).getAsJsonArray().set(0,new JsonPrimitive(2));
        try{RoadHeightModel.read(new ByteArrayInputStream(packed(f)));fail();}catch(IOException expected){}
        f=fixture();f.getAsJsonArray("areas").add(f.getAsJsonArray("areas").get(0));try{RoadHeightModel.read(new ByteArrayInputStream(packed(f)));fail();}catch(IOException expected){}
        byte[] raw=packed(fixture());try{RoadHeightModel.read(new ByteArrayInputStream(Arrays.copyOf(raw,raw.length-5)));fail();}catch(IOException expected){}
    }
    @Test public void legacyBindingWithoutSourceChecksRemainsGeometryOnly()throws Exception {
        var source=source("abc",92,"AEB");
        assertNull(model().geometryHint(camera(source),source));
    }
    private static AegisData.Entry source(String approach,double bearing,String flags) {
        return new AegisData.Entry("fixture",1,1,25,121,bearing,40,flags,"","",new Gson().toJson(Map.of("j",approach)));
    }
    private static RouteMatcher.Camera camera(AegisData.Entry source) {
        return new RouteMatcher.Camera("aegis-fixture",new RouteMatcher.Point(25,121),"","方位角"+source.bearing(),40,
                RouteMatcher.Kind.SPEED,RouteMatcher.Position.POINT,"","aegis:1",source.flags());
    }
    private RoadHeightModel modelWithSourceHint()throws IOException {
        var root=fixture();var hint=root.getAsJsonArray("bindings").get(0).getAsJsonObject();
        hint.addProperty("sourceType",1);hint.addProperty("sourceBearing",92);hint.addProperty("sourceLevel","LOWER");
        hint.addProperty("approachSha256","ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        return RoadHeightModel.read(new ByteArrayInputStream(packed(root)));
    }
    @Test public void cameraGeometryRequiresTheSameSourceApproachBearingAndLevel()throws Exception {
        var m=modelWithSourceHint();var original=source("abc",92,"AEB");
        assertFalse(m.geometryHint(camera(original),original).physicalVerified());
        for(var change:List.of(source("different",92,"AEB"),source("abc",90,"AEB"),source("abc",92,"AEA"),source("abc",92,"AEA;AEB")))
            assertNull(m.geometryHint(camera(change),change));
        assertNull(m.geometryHint(new RouteMatcher.Camera("fixture",new RouteMatcher.Point(25,121),"","",40),original));
        assertNull(m.geometryHint(camera(original),null));
    }
    @Test public void overlappedRouteAtCameraKeepsReminderAndStaleInputClearsCameraContext()throws Exception {
        var m=modelWithSourceHint();var p=at(2,2);
        var fix=new LocationFixes.Snapshot(1,0,0,0,0,1,-1,-1,0,false,LocationFixes.Quality.GOOD,
                new HeightEvidence.Observation(true,32,true,12,.3f,.4f,p));
        var route=new RouteMatcher.Index(List.of(new RouteMatcher.Point(p.latitude(),p.longitude()),new RouteMatcher.Point(p.latitude()+.001,p.longitude())));
        var source=source("abc",92,"AEB");var target=new RouteMatcher.Hit(camera(source),1,3);
        var session=new RoadHeightSession();
        var result=session.evaluateStatus(m,fix,route,1,0,1000,1000,target,source);
        assertEquals(RoadHeightSession.CameraContext.MULTIPLE_SURFACES,result.cameraContext());
        assertEquals(RoadHeightAssessment.Reason.DATUM_UNVERIFIED,result.assessment().reason());
        assertTrue(result.assessment().keepReminder());
        var stale=session.evaluateStatus(m,fix,route,1,0,1000,4001,target,source);
        assertEquals(RoadHeightSession.CameraContext.NO_TARGET,stale.cameraContext());
        assertTrue(stale.assessment().keepReminder());
    }
    @Test public void freshDeviceAndSelectedRouteStillCannotCertifyUnverifiedModel()throws Exception {
        var m=model();var p=at(2,2);var h=new HeightEvidence.Observation(true,32,true,12,.3f,.4f,p);
        var fix=new LocationFixes.Snapshot(1,0,0,0,0,1,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
        var route=new RouteMatcher.Index(List.of(new RouteMatcher.Point(p.latitude(),p.longitude()),new RouteMatcher.Point(p.latitude()+.001,p.longitude())));
        var r=new RoadHeightSession().evaluate(m,fix,route,1,0,1000,1000);assertEquals(RoadHeightAssessment.Reason.DATUM_UNVERIFIED,r.reason());assertTrue(r.keepReminder());assertEquals(2,r.candidates());
    }
    @Test public void samePositionNeverReusesPreviousHeightWhenHeightFlagsDisappear()throws Exception {
        var h=new HeightEvidence.Observation(false,Double.NaN,false,Double.NaN,Float.NaN,Float.NaN,at(2,2));
        var fix=new LocationFixes.Snapshot(2,0,0,0,0,1,-1,-1,0,false,LocationFixes.Quality.GOOD,h);
        assertTrue(new RoadHeightSession().evaluate(model(),fix,null,1,0,1000,1000).keepReminder());
    }
    @Test public void coordinatesAndHeightAreRedactedTogether() {
        var h=new HeightEvidence.Observation(true,987.654,false,Double.NaN,1,Float.NaN,new HeightEvidence.Position(25.123456,121.987654));
        assertFalse(h.toString().contains("987.654"));assertFalse(h.toString().contains("25.123456"));assertFalse(h.position().toString().contains("121.987654"));
    }
    @Test public void packagedPublicModelKeepsAllCurrentTrustGatesClosed()throws Exception {
        try(var in=new FileInputStream("src/main/assets/road-height-model.dat")) {
            var m=RoadHeightModel.read(in);assertTrue(m.areaCount()>400);assertTrue(m.triangleCount()>20000);assertFalse(m.actualDatumVerified);assertFalse(m.qualityVerified);assertFalse(m.coverageComplete);assertFalse(m.publicationCoherent);
            // Known public multi-level location; this proves geometry querying, not a device road-level fix.
            var q=m.query(new HeightEvidence.Position(25.04950,121.53685),3);assertTrue(q.surfaces().size()>=2);assertTrue(q.surfaces().stream().allMatch(s->Double.isNaN(s.error())));
        }
    }
    @Test public void packagedA102HintMatchesBundledSupplierButDoesNotConfirmMonitoredRoad()throws Exception {
        var state=AegisData.decode(Files.readAllBytes(Path.of("src/main/assets/aegis-catalog.bin")));
        var source=state.rows().get("A10212115856");
        var camera=AegisData.cameras(state,false).stream().filter(c->c.id().equals("aegis-A10212115856")).findFirst().orElseThrow();
        try(var in=new FileInputStream("src/main/assets/road-height-model.dat")) {
            var model=RoadHeightModel.read(in);
            var hint=model.geometryHint(camera,source);
            assertNotNull(hint);assertEquals("AREA_97233082_001319_A",hint.areaId());assertFalse(hint.physicalVerified());
            var p=camera.point();
            var path=new RouteMatcher.Index(List.of(new RouteMatcher.Point(p.latitude(),p.longitude()-.001),p));
            var hits=path.match(List.of(camera),20,true);
            assertEquals(1,hits.size());
            var fix=new LocationFixes.Snapshot(1,0,0,0,0,1,-1,-1,0,false,LocationFixes.Quality.GOOD,
                    new HeightEvidence.Observation(true,30,true,5,.3f,.4f,new HeightEvidence.Position(p.latitude(),p.longitude())));
            var result=new RoadHeightSession().evaluateStatus(model,fix,path,1,0,1000,1000,hits.get(0),source);
            assertEquals(RoadHeightSession.CameraContext.GEOMETRY_MATCH,result.cameraContext());
            assertTrue(result.assessment().keepReminder());
        }
    }
}
