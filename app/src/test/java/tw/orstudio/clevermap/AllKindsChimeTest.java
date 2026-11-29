package tw.orstudio.clevermap;
import java.util.*;import org.junit.Test;import static org.junit.Assert.*;import static tw.orstudio.clevermap.RouteMatcher.*;
public class AllKindsChimeTest {
    private Hit hit(Kind kind){return new Hit(new Camera("test",new Point(25,121),"公開路口","",60,kind,kind==Kind.SECTION?Position.START:Position.POINT,"","test"),2000,0);}
    private AlertPolicy.Notice update(AlertPolicy p,Kind kind,double remaining,long now,boolean enabled){return p.update(1,true,2000-remaining,List.of(hit(kind)),k->new int[]{800,400,150},now,20,(h,s,t)->3,true,true,k->k==kind&&enabled,k->.45);}
    @Test public void allThreeTypesCanChimeWithoutThirdSpeechCompletion(){for(var k:Kind.values()){var p=new AlertPolicy();var third=update(p,k,180,0,true);p.retry(third,100);p.retry(third,1100);p.retry(third,2100);assertEquals(AlertPolicy.Mode.CHIME,update(p,k,90,3100,true).mode());}}
    @Test public void disablingOneKindDoesNotTurnItsSpeechIntoChimes(){for(var k:Kind.values())assertNotEquals(AlertPolicy.Mode.CHIME,update(new AlertPolicy(),k,90,0,false).mode());}
    @Test public void eachTypeHasMovementCadenceAndPassLatch(){for(var k:Kind.values()){var p=new AlertPolicy();var n=update(p,k,90,0,true);p.started(n,1910);p.finished(n,1920,500);assertNull(update(p,k,79,600,true));assertEquals(AlertPolicy.Mode.CHIME,update(p,k,50,2600,true).mode());update(p,k,-1,3000,true);assertNull(update(p,k,20,4000,true));}}
    @Test public void stationaryOrPassedPointsDoNotChime(){for(var k:Kind.values()){var p=new AlertPolicy();assertNull(p.update(1,true,1920,List.of(hit(k)),t->new int[]{800,400,150},0,0,(h,s,t)->3,true,false,t->true,t->.45));assertEquals(AlertPolicy.Mode.PASSED,update(p,k,-10,100,true).mode());}}
}
