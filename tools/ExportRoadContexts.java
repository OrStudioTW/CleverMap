package tw.orstudio.clevermap;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/** Exercise actual production parsing against the retained provider snapshot. */
public final class ExportRoadContexts {
    public static void main(String[] args)throws Exception {
        var state=AegisData.decode(Files.readAllBytes(Path.of(args[0])));
        var rows=new JsonArray();var counts=new TreeMap<String,Integer>();
        for(var camera:AegisData.cameras(state,true)) {
            var row=new JsonObject();row.addProperty("id",camera.id());
            row.addProperty("latitude",camera.point().latitude());row.addProperty("longitude",camera.point().longitude());
            row.addProperty("address",camera.address());row.addProperty("direction",camera.direction());
            row.addProperty("limit",camera.limit());row.addProperty("kind",camera.kind().name());
            row.addProperty("position",camera.position().name());row.addProperty("description",camera.description());
            row.addProperty("source",camera.source());row.addProperty("providerFlags",camera.providerFlags());
            row.addProperty("icon",NavigationHudModel.icon(camera).name());
            row.addProperty("speedEnforcement",EnforcementSpeech.measuresSpeed(camera));
            row.add("roadContext",new Gson().toJsonTree(RoadContext.of(camera)));
            row.addProperty("roadConflict",RoadContext.conflicting(camera));
            row.add("enforcementItems",new Gson().toJsonTree(EnforcementDetails.items(camera)));
            rows.add(row);for(var road:RoadContext.of(camera))counts.merge(road.name(),1,Integer::sum);
        }
        var result=new JsonObject();result.addProperty("cursor",state.cursor());result.addProperty("cameras",rows.size());
        result.add("roadCounts",new Gson().toJsonTree(counts));result.add("rows",rows);
        Files.writeString(Path.of(args[1]),new GsonBuilder().setPrettyPrinting().create().toJson(result));
        System.out.println("PASS production cameras="+rows.size()+" road tags="+counts);
    }
}
