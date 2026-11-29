package tw.orstudio.clevermap;

import java.util.*;

/** Group equivalent announcements only; the source catalog and visible map points remain intact. */
final class AlertSites {
    static Map<RouteMatcher.Hit,Double> passageEnds(List<RouteMatcher.Hit> raw,List<RouteMatcher.Hit> announcements) {
        Map<RouteMatcher.Hit,Double> result=new HashMap<>();
        for(var hit:announcements) {
            double end=hit.fromStartMeters();
            if(hit.camera().kind()==RouteMatcher.Kind.TECHNOLOGY)for(var other:raw)
                if(sameSite(hit,other))end=Math.max(end,other.fromStartMeters());
            result.put(hit,end);
        }
        return Map.copyOf(result);
    }
    static List<RouteMatcher.Hit> announcements(List<RouteMatcher.Hit> hits) {
        List<RouteMatcher.Hit> result=new ArrayList<>();
        for(var hit:hits) {
            if(hit.camera().kind()==RouteMatcher.Kind.TECHNOLOGY) {
                boolean duplicate=false;
                for(int i=result.size()-1;i>=0;i--) {
                    var previous=result.get(i);
                    if(hit.fromStartMeters()-previous.fromStartMeters()>50)break;
                    if(sameSite(previous,hit)){duplicate=true;break;}
                }
                if(duplicate)continue;
            }
            result.add(hit);
        }
        return List.copyOf(result);
    }
    private static boolean sameSite(RouteMatcher.Hit a,RouteMatcher.Hit b) {
        var x=a.camera();var y=b.camera();
        return x.kind()==RouteMatcher.Kind.TECHNOLOGY && y.kind()==x.kind()
                && x.position()==y.position() && x.limit()==y.limit()
                && !x.address().isBlank() && x.address().strip().equals(y.address().strip())
                && x.description().strip().equals(y.description().strip())
                && Math.abs(a.fromStartMeters()-b.fromStartMeters())<=50
                && RouteMatcher.distance(x.point(),y.point())<=50 && RoadContext.compatible(x,y);
    }
}
