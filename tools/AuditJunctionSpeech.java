package tw.orstudio.clevermap;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.GsonBuilder;

/** Run the production classifier and message formatter on preserved real source records. */
class AuditJunctionSpeech {
    public static void main(String[] args)throws Exception {
        Path root=Path.of(args[0]),out=Path.of(args[1]);Files.createDirectories(out);
        var cameras=AegisData.cameras(AegisData.decode(Files.readAllBytes(root.resolve("app/src/main/assets/aegis-catalog.bin"))),true);
        var route=new RouteMatcher.Index(Files.readAllLines(root.resolve("work/route-enhancements/research-20261109/device/public-route.csv")).stream().filter(s->!s.isBlank()).map(s->{String[] pair=s.split(",");return new RouteMatcher.Point(Double.parseDouble(pair[0]),Double.parseDouble(pair[1]));}).toList());
        var hits=EnforcementData.match(route,cameras,30,true,()->false);var confirmed=JunctionSpeech.confirmed(route,hits);
        List<Map<String,Object>> rows=new ArrayList<>();
        for(var hit:AlertSites.announcements(hits)) {
            var c=hit.camera();boolean junction=confirmed.contains(hit);Map<String,Object> row=new LinkedHashMap<>();
            row.put("id",c.id());row.put("kind",c.kind());row.put("address",c.address());row.put("direction",c.direction());row.put("fromStartMeters",hit.fromStartMeters());row.put("lateralMeters",hit.lateralMeters());row.put("named",JunctionSpeech.named(c.address()));row.put("confirmed",junction);
            row.put("first",AlertMessage.staged(c,1000,40/3.6f,0,0,Locale.TAIWAN,true,true,0,AlertPolicy.Mode.APPROACH,junction));
            row.put("secondMixed",AlertMessage.mixed(c,1,AlertPolicy.Mode.APPROACH,300,40/3.6f,0,0,Locale.TAIWAN,true,true,false,junction));
            row.put("thirdMixed",AlertMessage.mixed(c,2,AlertPolicy.Mode.APPROACH,150,40/3.6f,0,0,Locale.TAIWAN,true,true,false,junction));rows.add(row);
        }
        var result=new LinkedHashMap<String,Object>();result.put("sourceCameras",cameras.size());result.put("sourceNamedJunctions",cameras.stream().filter(c->JunctionSpeech.named(c.address())).count());result.put("routeHits",hits.size());result.put("confirmedRouteHits",confirmed.size());result.put("announcements",rows);result.put("notRoadIdentityProof",true);
        Files.writeString(out.resolve("production-source-audit.json"),new GsonBuilder().setPrettyPrinting().create().toJson(result)+"\n",StandardCharsets.UTF_8);
        System.out.println("PASS real catalog classification source="+cameras.size()+" route="+hits.size()+" confirmed="+confirmed.size());
    }
}
