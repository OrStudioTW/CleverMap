package tw.orstudio.clevermap;

import java.util.*;

/** Owns only this module's handles. Desired state can change while a batch is being applied. */
final class OwnedPlaces<H> {
    record Place(String id, RouteMatcher.Point point, String label, NavigationHudModel.EnforcementIcon icon,AlertPolicy.SpeedState state) {
        Place(String id,RouteMatcher.Point point,String label,NavigationHudModel.EnforcementIcon icon){this(id,point,label,icon,AlertPolicy.SpeedState.UNKNOWN);}
        String styleKey(){return icon.name()+":"+state.name()+":"+label;}
    }
    interface Backend<H> {
        H create(Place place) throws Exception;
        void release(H handle) throws Exception;
    }
    private record Entry<H>(Place place, H handle) {}
    private final Backend<H> backend;
    private final Map<String,Entry<H>> owned = new LinkedHashMap<>();
    private final ArrayDeque<String> removals = new ArrayDeque<>();
    private final ArrayDeque<Place> additions = new ArrayDeque<>();

    OwnedPlaces(Backend<H> backend) { this.backend = backend; }
    void desired(List<Place> places) {
        Map<String,Place> desired = new LinkedHashMap<>();
        for (Place place : places) {
            if (desired.put(place.id,place) != null) throw new IllegalArgumentException("Duplicate place ID");
        }
        removals.clear(); additions.clear();
        for (var entry : owned.entrySet())
            if (!entry.getValue().place.equals(desired.get(entry.getKey()))) removals.add(entry.getKey());
        for (Place place : desired.values()) {
            Entry<H> current = owned.get(place.id);
            if (current == null || !current.place.equals(place)) additions.add(place);
        }
    }
    boolean pending() { return !removals.isEmpty() || !additions.isEmpty(); }
    int size() { return owned.size(); }
    void drainOne() throws Exception {
        if (!removals.isEmpty()) {
            String id = removals.peek();
            backend.release(owned.get(id).handle);
            owned.remove(id); removals.remove();
        } else if (!additions.isEmpty()) {
            Place place = additions.peek();
            H handle = backend.create(place);
            owned.put(place.id,new Entry<>(place,handle)); additions.remove();
        }
    }
    void clear() throws Exception {
        removals.clear(); additions.clear();
        Exception failure = null;
        var entries = owned.values().iterator();
        while (entries.hasNext()) {
            try { backend.release(entries.next().handle); entries.remove(); }
            catch (Exception error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        }
        if (failure != null) throw failure;
    }

    static List<Place> cameras(List<RouteMatcher.Hit> hits, java.util.function.Predicate<RouteMatcher.Hit> passed,
                                java.util.function.Function<RouteMatcher.Camera,String> label) {
        return cameras(hits,passed,label,c->AlertPolicy.SpeedState.UNKNOWN);
    }
    static List<Place> cameras(List<RouteMatcher.Hit> hits, java.util.function.Predicate<RouteMatcher.Hit> passed,
                                java.util.function.Function<RouteMatcher.Camera,String> label,
                                java.util.function.Function<RouteMatcher.Camera,AlertPolicy.SpeedState> state) {
        Map<String,RouteMatcher.Hit> latest = new LinkedHashMap<>();
        for (var hit : hits) latest.merge(hit.camera().id(),hit,
                (a,b) -> a.fromStartMeters() >= b.fromStartMeters() ? a : b);
        List<Place> places = new ArrayList<>(latest.size());
        for (var hit : latest.values()) if (!passed.test(hit))
            places.add(new Place(hit.camera().id(),hit.camera().point(),label.apply(hit.camera()),NavigationHudModel.icon(hit.camera()),state.apply(hit.camera())));
        return List.copyOf(places);
    }
}
