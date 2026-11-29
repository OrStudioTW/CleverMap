package tw.orstudio.clevermap;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Source-named intersections only; a nearby maneuver or polyline bend is not an intersection. */
final class JunctionSpeech {
    private static final String ROAD="[\\p{IsHan}A-Za-z0-9]{1,32}(?:大道|路|街)(?:[一二三四五六七八九十0-9]{1,4}段)?(?:[0-9]{1,4}巷)?";
    private static final Pattern ADDRESS=Pattern.compile("("+ROAD+")\\s*(?:與|和|及|/|、|交叉)\\s*("+ROAD+")(?:交叉)?(?:路口|口|交會處)?(?:\\([東西南北雙向往至、/ ]+\\))?$");
    private static final Pattern OFFSET=Pattern.compile("附近|鄰近|靠近|距離|[路街]口[前後旁]|[前後]方|[0-9]+(?:公尺|公里|[mM])|交流道|匝道|高架|隧道");
    static boolean named(String address) {
        if(address==null || address.length()>256)return false;
        String text=Normalizer.normalize(address,Normalizer.Form.NFKC).replaceAll("\\s+","");
        if(OFFSET.matcher(text).find())return false;
        var match=ADDRESS.matcher(text);if(!match.find())return false;
        return !road(match.group(1)).equals(road(match.group(2)));
    }
    private static String road(String text) {
        return text.replaceFirst("^(?:[\\p{IsHan}]{1,4}[縣市])?(?:[\\p{IsHan}]{1,4}[區鄉鎮])?","")
                .replaceFirst("[一二三四五六七八九十0-9]+段(?:[0-9]+巷)?$","");
    }
    private static boolean directionKnown(String raw) {
        if(raw==null)return false;
        if(raw.startsWith("方位角"))try{double bearing=Double.parseDouble(raw.substring(3));return Double.isFinite(bearing)&&bearing>=0&&bearing<=360;}
        catch(NumberFormatException ignored){return false;}
        String text=raw.replace(" ","").replace("往","向");
        return text.matches("[北東南西]向") || text.matches(".*(?:南向北|西向東|北向南|東向西).*") || text.matches("(?:南北|北南|東西|西東)?雙向");
    }
    static Set<RouteMatcher.Hit> confirmed(RouteMatcher.Index route,List<RouteMatcher.Hit> hits) {
        if(route==null)return Set.of();
        Set<RouteMatcher.Hit> result=new HashSet<>();
        for(var hit:hits) {
            var camera=hit.camera();
            if(!supports(camera) || !named(camera.address())
                    || !directionKnown(camera.direction()) || !Double.isFinite(hit.lateralMeters()) || hit.lateralMeters()>20)continue;
            // Recheck direction even when the user has disabled the general direction filter.
            if(route.match(List.of(camera),20,true).stream().anyMatch(h->Math.abs(h.fromStartMeters()-hit.fromStartMeters())<=10))result.add(hit);
        }
        return Set.copyOf(result);
    }
    static boolean supports(RouteMatcher.Camera camera){return camera.kind()==RouteMatcher.Kind.TECHNOLOGY || camera.kind()==RouteMatcher.Kind.SPEED&&AegisData.movingType(camera)==0;}
}
