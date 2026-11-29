package tw.orstudio.clevermap;

import java.util.*;

/** Conservative extraction: a posted limit alone never establishes technology speed enforcement. */
final class EnforcementSpeech {
    private static final String[] ITEMS={"闖紅燈","超速","未停讓行人","不禮讓行人","違規停車","違規臨停",
            "跨越雙白線","跨越雙黃線","未依規定兩段左轉","未依規定二段左轉","違規迴轉","未依規定車道行駛","違規變換車道","噪音","違規左轉","車距蒐證","攝影蒐證"};
    static List<String> items(String description) {
        if(description==null)return List.of();
        return Arrays.stream(ITEMS).filter(item->affirmed(description,item)).limit(3).collect(java.util.stream.Collectors.toList());
    }
    static boolean measuresSpeed(RouteMatcher.Camera camera) {
        if(camera.source().startsWith("aegis:"))return camera.kind()==RouteMatcher.Kind.SPEED;
        return camera.kind()==RouteMatcher.Kind.SPEED || camera.kind()==RouteMatcher.Kind.TECHNOLOGY
                && affirmed(camera.description(),"超速");
    }
    private static boolean affirmed(String text,String item) {
        int from=0,index;
        while((index=text.indexOf(item,from))>=0) {
            String prefix=text.substring(Math.max(0,index-5),index);
            if(!prefix.matches(".*(?:不含|不包含|不取締|未啟用|不執行|無).{0,2}"))return true;
            from=index+item.length();
        }
        return false;
    }
}
