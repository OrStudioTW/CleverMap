package tw.orstudio.clevermap;

import java.util.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Independent official audit; geographic candidates never become provider records. */
final class AegisAudit {
    record Result(int missing,int limitConflicts) {}
    static Result inspect(List<Camera> primary,List<Camera> official) {
        Map<Long,List<Camera>> cells=new HashMap<>();
        for(Camera c:primary)cells.computeIfAbsent(key(c.point()),k->new ArrayList<>()).add(c);
        int missing=0,conflicts=0;
        for(Camera c:official) {
            int lat=(int)Math.floor(c.point().latitude()/.002),lon=(int)Math.floor(c.point().longitude()/.002);
            Camera nearest=null;double best=Double.POSITIVE_INFINITY;
            for(int y=lat-1;y<=lat+1;y++)for(int x=lon-1;x<=lon+1;x++)for(Camera p:cells.getOrDefault(key(y,x),List.of())) {
                if(c.kind()!=p.kind())continue;double d=RouteMatcher.distance(c.point(),p.point());
                if(d<best){best=d;nearest=p;}
            }
            if(best>100)missing++;
            else if(best<=25 && nearest!=null && c.limit()>0 && nearest.limit()>0 && c.limit()!=nearest.limit())conflicts++;
        }
        return new Result(missing,conflicts);
    }
    private static long key(Point point){return key((int)Math.floor(point.latitude()/.002),(int)Math.floor(point.longitude()/.002));}
    private static long key(int y,int x){return ((long)y<<32)|(x&0xffffffffL);}
    static boolean mayRefresh(boolean missing,boolean refreshedThisCycle,boolean windowOpen,String key,String attemptedKey) {
        return missing&&!refreshedThisCycle&&windowOpen&&!key.equals(attemptedKey);
    }
}
