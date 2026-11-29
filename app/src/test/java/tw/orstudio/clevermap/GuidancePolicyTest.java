package tw.orstudio.clevermap;
import org.junit.Test;import static org.junit.Assert.*;
public class GuidancePolicyTest {
 @Test public void imminentAndUnknownPromptsAlwaysKeepPriority(){for(String kind:new String[]{"ACT","OTHER","UNKNOWN","ERROR","SILENT"})assertFalse(GuidancePolicy.mayAppend(kind,100,2));}
 @Test public void nonUrgentQueuedGuidanceCanFollowShortAlertWhenTurnBudgetAllows(){for(String kind:new String[]{"PREPARE","SUCCESS"}){assertTrue(GuidancePolicy.mayAppend(kind,10,2));assertFalse(GuidancePolicy.mayAppend(kind,3,2));assertFalse(GuidancePolicy.mayAppend(kind,Double.NaN,2));}}
 @Test public void noPendingPromptNeedsNoInventedTurnReservation(){assertTrue(GuidancePolicy.mayAppend(null,Double.NaN,2));}
 @Test public void unplayedPreparationTransfersToNextGuidanceButPlayedAudioDoesNot(){var value=new PreparedAudio<>("point-stage",null);value.audio=new Object();assertTrue(value.claim());assertFalse(value.claim());assertTrue(value.release(true));assertTrue(value.claim());value.attempted=true;assertFalse(value.release(true));assertFalse(value.claim());}
 @Test public void invalidPointOrSettingsRetirePreparationEvenDuringNativePrefix(){var value=new PreparedAudio<>("point",null);assertTrue(value.claim());value.discarded=true;assertFalse(value.release(true));assertFalse(value.claim());}
 @Test public void leasedVoiceSurvivesChimeBoundaryButNotARouteOrPointChange(){
  var camera=new RouteMatcher.Camera("one",new RouteMatcher.Point(25,121),"道路","",60);var hit=new RouteMatcher.Hit(camera,1000,0);
  var voice=new AlertPolicy.Notice(hit,2,1,0,AlertPolicy.Mode.RECOVERY,0,0);var chime=new AlertPolicy.Notice(hit,2,1,1000,AlertPolicy.Mode.CHIME,1,0);
  var slot=new PreparedAudio<>("voice",null);assertFalse(slot.holdVoice(voice,chime,true));slot.claim();assertTrue(slot.holdVoice(voice,chime,true));assertTrue(slot.holdVoice(voice,null,true));
  assertFalse(slot.holdVoice(voice,chime,false));assertFalse(slot.holdVoice(voice,new AlertPolicy.Notice(hit,2,2,1000,AlertPolicy.Mode.CHIME,1,0),true));
  assertFalse(slot.holdVoice(voice,new AlertPolicy.Notice(new RouteMatcher.Hit(camera,2000,0),2,1,1000,AlertPolicy.Mode.CHIME,1,0),true));
  slot.release(true);assertFalse(slot.holdVoice(voice,chime,true));
 }
 @Test public void voiceYieldingToChimesUsesTheActualRemainingTime(){
  assertTrue(SpeechTiming.mixedFits(60,19.44,2.1,0));assertFalse(SpeechTiming.mixedFits(60,19.44,2.1,.45));
  assertTrue(SpeechTiming.mixedFits(70,11.11,2.1,.45));assertFalse(SpeechTiming.mixedFits(37,19.44,2.1,.45));
  assertFalse(SpeechTiming.mixedFits(100,10,0,.45));
 }
}
