package tw.orstudio.clevermap;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import static tw.orstudio.clevermap.RouteMatcher.*;
import static tw.orstudio.clevermap.VehicleProfiles.*;

public class VehicleProfilesTest {
    @Test public void allVerifiedInputsMatchFourNativeProfilesAndDrivingUnion() {
        for (int c=1;c<=3;c++) for (String b:List.of("031001","001001",""))
            for (String flags:List.of("","ALS","ALF","AEA","ALS;ALF","ALS;AEA","AEA;AEB")) {
                Row row=new Row(c,b,flags);
                boolean car=!flags.contains("ALS"), heavy=c!=1||b.startsWith("031"),
                        scooter=c==3&&!flags.contains("ALF")&&!flags.contains("AEA");
                assertEquals(Decision.ALLOW,row.test(Profile.FULL));
                assertEquals(car,row.test(Profile.CAR)==Decision.ALLOW);
                assertEquals(heavy,row.test(Profile.HEAVY)==Decision.ALLOW);
                assertEquals(scooter,row.test(Profile.SCOOTER)==Decision.ALLOW);
                assertEquals(car||heavy,row.test(TravelMode.DRIVE)==Decision.ALLOW);
                assertEquals(scooter,row.test(TravelMode.TWO_WHEELER)==Decision.ALLOW);
            }
    }
    @Test public void heavyUnionIntentionallyRetainsItsSlowRoadCandidates() {
        assertEquals(Decision.DENY,new Row(3,"001","ALS").test(Profile.CAR));
        assertEquals(Decision.ALLOW,new Row(3,"001","ALS").test(TravelMode.DRIVE));
        assertEquals(Decision.DENY,new Row(1,"001","ALS").test(TravelMode.DRIVE));
        assertEquals(Decision.ALLOW,new Row(1,"031001","ALS").test(TravelMode.DRIVE));
    }
    @Test public void rawVehicleClassificationIsIndependentOfCameraTypeAndAddress() {
        Row row=read("{\"c\":3,\"d\":1,\"b\":\"001\",\"p\":\"031not-a-road-code\",\"m\":\"ALS\"}");
        assertEquals(Decision.ALLOW,row.test(TravelMode.TWO_WHEELER));
        assertEquals(Decision.DENY,read("{\"c\":1,\"d\":3,\"b\":\"001\",\"p\":\"031\",\"m\":\"ALS\"}").test(TravelMode.DRIVE));
    }
    @Test public void malformedOrFutureClassificationDoesNotInventARejection() {
        for (String wire:List.of("{}","{\"c\":0}","{\"c\":4}","{\"c\":true}","{\"c\":1.5}","broken"))
            assertEquals(wire,Decision.UNKNOWN,read(wire).test(TravelMode.TWO_WHEELER));
        assertEquals(Decision.UNKNOWN,new Row(1,null,"ALS").test(TravelMode.DRIVE));
        assertEquals(Decision.UNKNOWN,new Row(3,"",null).test(TravelMode.TWO_WHEELER));
    }
    private Camera camera(String id,Position position,String source) {
        return new Camera(id,new Point(25,121),"","",60,Kind.SECTION,position,"",source,"AVG");
    }
    private AegisData.State state(String wire) {
        return new AegisData.State(0,1,0,Map.of("point",new AegisData.Entry("point",1,1,25,121,0,60,"AVG","","",wire)));
    }
    @Test public void endpointsAndIntervalSelectionUseSameSourceClassification() {
        Camera start=camera("aegis-point",Position.START,"aegis:1"),end=camera("aegis-point-end",Position.END,"aegis:1");
        List<Camera> data=List.of(start,end);
        var catalog=read(state("{\"c\":1,\"b\":\"001\",\"m\":\"AVG\"}"),data);
        assertEquals(data,catalog.select(data,data,TravelMode.DRIVE));
        assertTrue(catalog.select(data,data,TravelMode.TWO_WHEELER).isEmpty());
        assertTrue(IntervalData.select(List.of(new IntervalData.Zone(start.id(),"",start.point(),end.point(),0,0,60,100,0,List.of(),null)),
                catalog.select(data,data,TravelMode.TWO_WHEELER)).isEmpty());
    }
    @Test public void missingOfficialAndMismatchedPublicationRemainConservative() {
        Camera known=camera("aegis-point",Position.START,"aegis:1"),official=camera("npa-1",Position.POINT,"npa"),missing=camera("aegis-missing",Position.POINT,"aegis:1");
        List<Camera> data=List.of(known,official,missing);
        var catalog=read(state("{\"c\":1,\"b\":\"001\",\"m\":\"AVG\"}"),data);
        assertEquals(List.of(official,missing),catalog.select(data,data,TravelMode.TWO_WHEELER));
        List<Camera> different=new ArrayList<>(data);
        assertSame(data,catalog.select(different,data,TravelMode.TWO_WHEELER));
        assertTrue(catalog.select(data,data,TravelMode.OTHER).isEmpty());
        assertTrue(catalog.select(data,data,TravelMode.UNKNOWN).isEmpty());
    }
}
