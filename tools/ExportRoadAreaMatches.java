package tw.orstudio.clevermap;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/** Replays only explicitly captured public routes through the actual production matcher. */
public final class ExportRoadAreaMatches {
    public static void main(String[] args)throws Exception {
        long start=System.nanoTime();
        var state=AegisData.decode(Files.readAllBytes(Path.of(args[0])));var cameras=AegisData.cameras(state,true);
        RoadAreas.Graph graph;try(var in=Files.newInputStream(Path.of(args[1]))){graph=RoadAreas.graph(in);}
        var catalog=RoadAreas.read(state,graph,cameras);long prepared=System.nanoTime();var output=new JsonArray();
        try(var files=Files.list(Path.of(args[2]))) {
            for(var file:files.filter(p->p.toString().endsWith(".json")).sorted().toList()) {
                var json=JsonParser.parseString(Files.readString(file)).getAsJsonObject();List<RouteMatcher.Point> points=new ArrayList<>();
                for(var p:json.getAsJsonArray("points")){var a=p.getAsJsonArray();points.add(new RouteMatcher.Point(a.get(0).getAsDouble(),a.get(1).getAsDouble()));}
                var route=new RouteMatcher.Index(points);var raw=EnforcementData.match(route,cameras,30,true,()->false);
                var checked=RoadAreas.match(route,raw,catalog,()->false);var row=new JsonObject();row.addProperty("profile",json.get("profile").getAsString());
                row.addProperty("rawCandidates",raw.size());row.addProperty("retained",checked.hits().size());var decisions=new JsonArray();
                for(var entry:checked.decisions().entrySet())if(RoadContext.known(entry.getKey().camera())) {
                    var d=new JsonObject();d.addProperty("id",entry.getKey().camera().id());d.addProperty("flags",entry.getKey().camera().providerFlags());
                    d.addProperty("decision",entry.getValue().name());decisions.add(d);
                }
                row.add("knownContextDecisions",decisions);output.add(row);
            }
        }
        var result=new JsonObject();result.addProperty("ways",graph.ways.size());result.addProperty("sourceRoadBindings",catalog.sources.size());
        result.addProperty("prepareMillis",(prepared-start)/1000000);result.addProperty("totalMillis",(System.nanoTime()-start)/1000000);result.add("routes",output);
        Files.writeString(Path.of(args[3]),new GsonBuilder().setPrettyPrinting().create().toJson(result));
        System.out.println("Production ways="+graph.ways.size()+" bindings="+catalog.sources.size()+" prepareMs="+(prepared-start)/1000000+" totalMs="+(System.nanoTime()-start)/1000000);
        for(var row:output)System.out.println(row);
    }
}
