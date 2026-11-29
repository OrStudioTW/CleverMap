package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class AegisDataTest {
    @Test public void sourceDistanceFlagsBecomeTechnologyAndPreserveCoordinatesAndPostedLimit()throws Exception {
        var state=shipped();int distance=0;
        for(var camera:AegisData.cameras(state,true)) {
            String id=camera.id().substring("aegis-".length()).replaceFirst("-end$","");
            var raw=state.rows().get(id);assertNotNull(raw);
            assertEquals(raw.flags(),camera.providerFlags());
            if(Arrays.asList(raw.flags().split(";")).contains("ADT")) {
                distance++;assertEquals(NavigationHudModel.EnforcementIcon.DISTANCE,NavigationHudModel.icon(camera));
                assertEquals(raw.limit(),camera.limit());assertEquals(RouteMatcher.Kind.TECHNOLOGY,camera.kind());
                assertEquals(raw.latitude(),camera.point().latitude(),0);assertEquals(raw.longitude(),camera.point().longitude(),0);
                assertTrue(camera.description().contains("車距蒐證"));
                assertFalse(EnforcementSpeech.measuresSpeed(camera));
            }
        }
        assertEquals(40,distance);
    }
    @Test public void explicitTechnologyItemsIncludingZeroLimitUseTechnologySwitchAndNeverInventSpeedEnforcement()throws Exception {
        for(String flags:List.of("ABR","ADL","ADT","ANP","ANR","ACC"))for(int limit:new int[]{0,60}) {
            String json=update("item",1,1,23.1).replace("\"m\":\"\"","\"m\":\""+flags+"\"").replace("\"i\":60","\"i\":"+limit);
            var e=AegisData.entry(AegisData.json(json));
            var state=new AegisData.State(0,1,0,Map.of("item",e));
            var cameras=AegisData.cameras(state,true);assertEquals(1,cameras.size());
            var c=cameras.get(0);assertEquals(RouteMatcher.Kind.TECHNOLOGY,c.kind());assertEquals(limit,c.limit());
            assertTrue(EnforcementData.select(cameras,true,false,true).isEmpty());
            assertEquals(cameras,EnforcementData.select(cameras,false,true,false));
            assertFalse(EnforcementSpeech.measuresSpeed(c));
            for(Locale locale:List.of(Locale.TAIWAN,Locale.ENGLISH)) {
                String speech=AlertMessage.text(c,300,30,0,0,locale,true,true);
                assertFalse(speech,speech.contains("超速")||speech.contains("Over the")||speech.contains("speed limit"));
            }
        }
    }
    private static AegisData.State shipped()throws Exception{return AegisData.decode(Files.readAllBytes(Path.of("src/main/assets/aegis-catalog.bin")));}
    private static AegisData.State base()throws Exception{return AegisData.decode(Files.readAllBytes(Path.of("src/test/resources/aegis-base.bin")));}
    private static String update(String id,int seq,int type,double latitude) {
        return "{\"a\":\""+id+"\",\"o\":"+seq+",\"d\":"+type+",\"g\":"+latitude+",\"f\":120.2,\"h\":85,\"i\":60,\"m\":\"\",\"n\":\"\",\"p\":\"test\"}";
    }
    @Test public void realSnapshotPreservesTombstonesAndValidActiveRecords()throws Exception {
        var s=shipped();assertEquals(6654,s.cursor());assertEquals(8562,s.rows().size());
        assertEquals(1074,s.rows().values().stream().filter(e->e.type()==0).count());
        assertEquals(0,s.rows().get("A31800005300").type());
        var points=AegisData.cameras(s,true);assertTrue(points.size()>6000);
        assertTrue(points.stream().allMatch(c->c.id().startsWith("aegis-")&&c.source().startsWith("aegis:")));
        assertFalse(points.stream().anyMatch(c->c.id().contains("A31800005300")));
    }
    @Test public void realEncryptedServerDeltaRebuildsTheShippedCatalog()throws Exception {
        var old=base();String encrypted=new String(Files.readAllBytes(Path.of("src/test/resources/aegis-response.txt")),java.nio.charset.StandardCharsets.UTF_8);
        var next=AegisData.apply(old,AegisData.json(AegisClient.decode(encrypted)),1234);
        assertEquals(6597,old.cursor());assertEquals(8530,old.rows().size());
        assertEquals(6654,next.cursor());assertEquals(8562,next.rows().size());
        assertEquals(AegisData.cameras(shipped(),true),AegisData.cameras(next,true));
        assertEquals(next,AegisData.decode(AegisData.encode(next)));
        var replay=AegisData.apply(next,AegisData.json(AegisClient.decode(encrypted)),1235);
        assertEquals(next.rows(),replay.rows());assertEquals(next.cursor(),replay.cursor());
    }
    @Test public void onlyExplicitNoUpdateResponseAdvancesCheckTime()throws Exception {
        var s=shipped();var next=AegisData.apply(s,AegisData.json("{\"ret\":\"empty\"}"),99);
        assertEquals(s.rows(),next.rows());assertEquals(s.cursor(),next.cursor());assertEquals(99,next.checkedAt());
        for(String bad:List.of("{\"ret\":\"denied\"}","[]","null","{\"ret\":\"empty\",\"error\":true}")) {
            try{AegisData.apply(s,AegisData.json(bad),100);fail(bad);}catch(IOException expected){}
        }
        assertEquals(0,s.checkedAt());
    }
    @Test public void malformedBatchCannotPartiallyReplaceCatalog()throws Exception {
        var s=shipped();var original=s.rows();
        String response="["+update("NEW_POINT",6655,1,23)+","+update("BAD_POINT",6656,1,99)+"]";
        try{AegisData.apply(s,AegisData.json(response),10);fail();}catch(IOException expected){}
        assertSame(original,s.rows());assertFalse(s.rows().containsKey("NEW_POINT"));assertEquals(6654,s.cursor());
    }
    @Test public void deletionIsRetainedAndStaleReplayCannotResurrectIt()throws Exception {
        var s=shipped();String id=s.rows().values().stream().filter(e->e.type()==1).findFirst().orElseThrow().id();
        var deleted=AegisData.apply(s,AegisData.json("["+update(id,6655,0,0)+"]"),1);
        assertEquals(0,deleted.rows().get(id).type());
        assertFalse(AegisData.cameras(deleted,true).stream().anyMatch(c->c.id().equals("aegis-"+id)));
        var stale=AegisData.apply(deleted,AegisData.json("["+update(id,6654,1,23)+"]"),2);
        assertEquals(0,stale.rows().get(id).type());assertEquals(6655,stale.cursor());
    }
    @Test public void providerCanExplicitlyReenableAtANewerSequence()throws Exception {
        var s=shipped();var deleted=AegisData.apply(s,AegisData.json("["+update("REOPEN",6655,0,0)+"]"),1);
        var next=AegisData.apply(deleted,AegisData.json("["+update("REOPEN",6656,1,23)+"]"),2);
        assertTrue(AegisData.cameras(next,true).stream().anyMatch(c->c.id().equals("aegis-REOPEN")));
    }
    @Test public void conflictingSameSequenceInOneResponseIsRejected()throws Exception {
        try{AegisData.apply(shipped(),AegisData.json("["+update("AMBIGUOUS",6655,1,23)+","+update("AMBIGUOUS",6655,1,24)+"]"),1);fail();}
        catch(IOException expected){}
    }
    @Test public void damagedCacheCannotReplaceTheSnapshot()throws Exception {
        byte[] bytes=AegisData.encode(shipped());bytes[50]^=1;
        try{AegisData.decode(bytes);fail();}catch(IOException expected){}
    }
    @Test public void minimalTombstoneNeedsOnlyIdentityTypeAndSequence()throws Exception {
        var next=AegisData.apply(shipped(),AegisData.json("[{\"a\":\"MINIMAL_DELETE\",\"d\":0,\"o\":6655}]"),1);
        assertEquals(0,next.rows().get("MINIMAL_DELETE").type());
        assertEquals(next,AegisData.decode(AegisData.encode(next)));
    }
    @Test public void duplicateFieldsInDifferentOrderAreNotConflictingUpdates()throws Exception {
        String row=update("SAME_POINT",6655,1,23);
        var reordered=AegisData.json(row).getAsJsonObject();var reverse=new com.google.gson.JsonObject();
        var keys=new ArrayList<>(reordered.keySet());Collections.reverse(keys);for(String k:keys)reverse.add(k,reordered.get(k));
        var next=AegisData.apply(shipped(),AegisData.json("["+row+","+reverse+"]"),1);
        assertEquals(6655,next.rows().get("SAME_POINT").sequence());
    }
    @Test public void noiseContentDoesNotBecomeSpeedEnforcement()throws Exception {
        var noise=AegisData.cameras(shipped(),true).stream().filter(c->c.id().equals("aegis-A31017115452")).findFirst().orElseThrow();
        assertEquals(RouteMatcher.Kind.TECHNOLOGY,noise.kind());assertFalse(EnforcementSpeech.measuresSpeed(noise));
        String spoken=AlertMessage.text(noise,1000,30,100,100,Locale.TAIWAN,true,true);
        assertTrue(spoken.contains("取締噪音"));assertFalse(spoken.contains("超速"));assertFalse(spoken.contains("速限"));
        assertTrue(AlertMessage.text(noise,1000,30,100,100,Locale.US,true,true).contains("noise violations"));
    }
    @Test public void movingPointsAreSeparatelySelectableAndNamed()throws Exception {
        var all=AegisData.cameras(shipped(),true);var fixed=AegisData.cameras(shipped(),false);
        assertTrue(all.size()>fixed.size());assertTrue(fixed.stream().allMatch(c->AegisData.movingType(c)==0));
        var moving=all.stream().filter(c->c.kind()==RouteMatcher.Kind.SPEED&&AegisData.movingType(c)==3).findFirst().orElseThrow();
        String spoken=AlertMessage.text(moving,1000,0,100,100,Locale.TAIWAN,true,true);
        assertTrue(spoken.contains("測速出沒點"));assertFalse(spoken.contains("測速照相"));
    }
    @Test public void declaredIntervalEndsAreExplicitPointsNotAnInventedCorridor()throws Exception {
        var points=AegisData.cameras(shipped(),true);var ends=points.stream().filter(c->c.position()==RouteMatcher.Position.END).toList();
        assertFalse(ends.isEmpty());
        for(var end:ends)assertTrue(points.stream().anyMatch(start->(start.id()+"-end").equals(end.id())&&start.position()==RouteMatcher.Position.START));
    }
    @Test public void numericBearingsRejectOppositeTravel() {
        assertTrue(RouteMatcher.directionAccepts("方位角85.0",90));assertFalse(RouteMatcher.directionAccepts("方位角85.0",270));
        assertTrue(RouteMatcher.directionAccepts("方位角355",5));assertFalse(RouteMatcher.directionAccepts("方位角NaN",5));
    }
}
