package tw.orstudio.clevermap;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

/** Export actual production parsing for old/new comparison; not a simulated parser. */
public class ExportAegisTaxonomy {
    public static void main(String[] args)throws Exception {
        var state=AegisData.decode(Files.readAllBytes(Path.of(args[0])));
        var rows=new JsonArray();var icons=new TreeMap<String,Integer>();
        for(var c:AegisData.cameras(state,true)) {
            var row=new JsonObject();row.addProperty("id",c.id());
            row.addProperty("latitude",c.point().latitude());row.addProperty("longitude",c.point().longitude());
            row.addProperty("address",c.address());row.addProperty("direction",c.direction());row.addProperty("limit",c.limit());
            row.addProperty("kind",c.kind().name());row.addProperty("position",c.position().name());
            row.addProperty("description",c.description());row.addProperty("source",c.source());
            var icon=NavigationHudModel.icon(c);row.addProperty("icon",icon.name());rows.add(row);
            icons.merge(icon.name(),1,Integer::sum);
        }
        var result=new JsonObject();result.addProperty("cursor",state.cursor());result.addProperty("cameras",rows.size());
        result.add("icons",new Gson().toJsonTree(icons));result.add("rows",rows);
        Files.writeString(Path.of(args[1]),new GsonBuilder().setPrettyPrinting().create().toJson(result));
        System.out.println("PASS production export cursor="+state.cursor()+" cameras="+rows.size()+" icons="+icons);
    }
}
