package tw.orstudio.clevermap;

import java.util.*;

/** Explicit enforcement items are independent of road attributes and posted limits. */
final class EnforcementDetails {
    enum Item { RED_LIGHT, LEFT_TURN, DISTANCE, PARKING, NOISE, VIDEO }
    private static final Map<Item,String> FLAGS=Map.of(Item.RED_LIGHT,"ABR",Item.LEFT_TURN,"ADL",
            Item.DISTANCE,"ADT",Item.PARKING,"ANP",Item.NOISE,"ANR",Item.VIDEO,"ACC");
    static Set<String> flags(RouteMatcher.Camera camera) {
        if(!camera.source().startsWith("aegis:"))return Set.of();
        var flags=new HashSet<String>();
        for(String value:camera.providerFlags().split(";"))if(!value.isBlank())flags.add(value.strip());
        return Set.copyOf(flags);
    }
    static List<Item> items(RouteMatcher.Camera camera) {
        var flags=flags(camera);var result=new ArrayList<Item>();
        for(Item item:Item.values()) {
            if(camera.source().startsWith("aegis:")) {
                if(flags.contains(FLAGS.get(item)))result.add(item);
            } else if(switch(item) {
                case RED_LIGHT->affirmed(camera.description(),"闖紅燈");
                case LEFT_TURN->affirmed(camera.description(),"違規左轉");
                case DISTANCE->List.of("車距蒐證","車距執法","未保持安全距離","未保持行車安全距離",
                        "未依規定保持安全距離","未依規定保持行車安全距離","未保持安全車距","未保持車距")
                        .stream().anyMatch(s->affirmed(camera.description(),s));
                case PARKING->affirmed(camera.description(),"違規停車")||affirmed(camera.description(),"違規臨停");
                case NOISE->affirmed(camera.description(),"噪音取締")||affirmed(camera.description(),"噪音偵測");
                case VIDEO->affirmed(camera.description(),"攝影蒐證");
            })result.add(item);
        }
        return List.copyOf(result);
    }
    static boolean multiple(RouteMatcher.Camera camera) {
        return flags(camera).contains("AMD")||items(camera).size()>1;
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
