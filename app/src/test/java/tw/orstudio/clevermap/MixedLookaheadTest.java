package tw.orstudio.clevermap;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MixedLookaheadTest {
 private final RouteMatcher.Hit hit=new RouteMatcher.Hit(new RouteMatcher.Camera("one",new RouteMatcher.Point(25,121),"道路","",60),1000,0);
 private final List<RouteMatcher.Hit> hits=List.of(hit);
 private final java.util.function.Function<RouteMatcher.Kind,int[]> distances=k->new int[]{800,400,150};
 private final AlertPolicy.Lead lead=(h,s,t)->2;
 @Test public void prefetchDoesNotAdvanceStandaloneTriggerOrConsumeTheStage(){
  var p=new AlertPolicy();assertNull(p.update(1,true,0,hits,distances,0,20,lead,false,false));
  var preview=p.anticipate(1,0,hits,distances,0,20,lead);assertNotNull(preview);assertEquals(0,preview.stage());
  assertTrue(p.ready(preview,1,0));assertFalse(p.valid(preview,1,0,0));
  assertNull(p.update(1,true,0,hits,distances,1,20,lead,false,false));
  assertEquals(0,p.update(1,true,180,hits,distances,1000,20,lead,false,false).stage());
 }
 @Test public void onlyNextUncompletedStageIsPreparedAndOldRoutesAreRejected(){
  var p=new AlertPolicy();p.update(1,true,0,hits,distances,0,20,lead,false,false);
  p.consume(new AlertPolicy.Notice(hit,0,1,0));
  var preview=p.anticipate(1,440,hits,distances,2000,20,lead);assertNotNull(preview);assertEquals(1,preview.stage());
  assertNull(p.anticipate(2,440,hits,distances,2000,20,lead));assertNull(p.anticipate(1,440,hits,distances,2000,0,lead));
 }
 @Test public void anticipationRespectsRetryBackoffAndNeverCreatesPostpassSpeech(){
  var p=new AlertPolicy();var notice=p.update(1,true,180,hits,distances,0,20,lead,false,false);p.retry(notice,0);
  assertNull(p.anticipate(1,180,hits,distances,500,20,lead));
  assertEquals(AlertPolicy.Mode.RECOVERY,p.anticipate(1,180,hits,distances,1001,20,lead).mode());
  assertNull(p.anticipate(1,1010,hits,distances,2000,20,lead));
 }
 @Test public void actualNativePrefixAndTailDefineTheCombinationWindow(){
  assertTrue(SpeechTiming.combineWindow(237,150,11.11,5.6,2.1));
  assertFalse(SpeechTiming.combineWindow(400,150,11.11,5.6,2.1));
  assertFalse(SpeechTiming.combineWindow(237,150,11.11,-1,2.1));
  assertFalse(SpeechTiming.combineWindow(160,150,0,5.6,2.1));assertTrue(SpeechTiming.combineWindow(140,150,0,5.6,2.1));
 }
}
