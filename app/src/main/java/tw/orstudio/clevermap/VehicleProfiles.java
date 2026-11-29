package tw.orstudio.clevermap;

import com.google.gson.JsonObject;
import java.util.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Verified provider Q1 predicates. c/b are raw provider fields, never camera d/address p. */
final class VehicleProfiles {
    enum Profile { FULL, CAR, HEAVY, SCOOTER }
    enum Decision { ALLOW, DENY, UNKNOWN }
    record Row(int c, String b, String flags) {
        Decision test(Profile profile) {
            if (profile == Profile.FULL) return Decision.ALLOW;
            if (c < 1 || c > 3) return Decision.UNKNOWN;
            return switch (profile) {
                case CAR -> flags == null ? Decision.UNKNOWN : decision(!flags.contains("ALS"));
                case HEAVY -> c != 1 ? Decision.ALLOW : b == null ? Decision.UNKNOWN : decision(b.startsWith("031"));
                case SCOOTER -> c != 3 ? Decision.DENY : flags == null ? Decision.UNKNOWN
                        : decision(!flags.contains("ALF") && !flags.contains("AEA"));
                case FULL -> Decision.ALLOW;
            };
        }
        Decision test(TravelMode mode) {
            if (mode == TravelMode.TWO_WHEELER) return test(Profile.SCOOTER);
            if (mode != TravelMode.DRIVE) return Decision.DENY;
            Decision car=test(Profile.CAR), heavy=test(Profile.HEAVY);
            return car==Decision.ALLOW || heavy==Decision.ALLOW ? Decision.ALLOW
                    : car==Decision.DENY && heavy==Decision.DENY ? Decision.DENY : Decision.UNKNOWN;
        }
    }
    private static Decision decision(boolean value) { return value ? Decision.ALLOW : Decision.DENY; }
    static Row read(String wire) {
        try {
            JsonObject object=AegisData.json(wire).getAsJsonObject();
            String c=text(object,"c");
            return new Row(c!=null && c.matches("[123]") ? Integer.parseInt(c) : 0,
                    string(object,"b"),string(object,"m"));
        } catch (java.io.IOException | RuntimeException ignored) { return new Row(0,null,null); }
    }
    private static String text(JsonObject object,String key) {
        var value=object.get(key);
        return value!=null && value.isJsonPrimitive() && !value.getAsJsonPrimitive().isBoolean() ? value.getAsString() : null;
    }
    private static String string(JsonObject object,String key) {
        var value=object.get(key);
        return value!=null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }
    static final class Catalog {
        static final Catalog EMPTY=new Catalog(List.of(),Map.of());
        final List<Camera> owner;
        private final Map<String,Row> rows;
        private Catalog(List<Camera> owner,Map<String,Row> rows) { this.owner=owner;this.rows=Map.copyOf(rows); }
        List<Camera> select(List<Camera> data,List<Camera> candidates,TravelMode mode) {
            if (!mode.enabled()) return List.of();
            if (owner!=data) return candidates; // Updating data cannot borrow another snapshot's classifications.
            return candidates.stream().filter(camera -> {
                Row row=rows.get(camera.id());
                return row==null || row.test(mode)!=Decision.DENY;
            }).collect(java.util.stream.Collectors.toList());
        }
    }
    static Catalog read(AegisData.State state,List<Camera> owner) {
        Map<String,Row> rows=new HashMap<>();
        for (var entry:state.rows().values()) {
            Row row=read(entry.wire());String id="aegis-"+entry.id();
            rows.put(id,row);
            // Generated section endpoints inherit the original provider record's vehicle restrictions.
            if (Arrays.asList(entry.flags().split(";")).contains("AVG")) rows.put(id+"-end",row);
        }
        return new Catalog(owner,rows);
    }
}
