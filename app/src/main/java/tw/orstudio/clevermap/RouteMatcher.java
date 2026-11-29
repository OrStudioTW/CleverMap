package tw.orstudio.clevermap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Geometry-only candidate matching. Does not establish lane or road-level identity. */
public final class RouteMatcher {
    public record DirectionEvent(String id,boolean accepted,double heading) {}
    private static final double METERS_PER_DEGREE = 111195.08;
    public record Point(double latitude, double longitude) {
        public Point {
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                    || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180)
                throw new IllegalArgumentException("Invalid coordinate");
        }
    }
    public enum Kind { SPEED, TECHNOLOGY, SECTION }
    public enum Position { POINT, REFERENCE, START, END }
    public record Camera(String id, Point point, String address, String direction, int limit,
                         Kind kind, Position position, String description, String source, String providerFlags) {
        public Camera(String id, Point point, String address, String direction, int limit,
                      Kind kind, Position position, String description, String source) {
            this(id,point,address,direction,limit,kind,position,description,source,"");
        }
        public Camera(String id, Point point, String address, String direction, int limit) {
            this(id, point, address, direction, limit, Kind.SPEED, Position.POINT, "", "7320");
        }
    }
    public record Hit(Camera camera, double fromStartMeters, double lateralMeters) {}

    public static List<Hit> match(List<Point> route, List<Camera> cameras, double tolerance,
                                  boolean filterDirection) {
        return new Index(route).match(cameras, tolerance, filterDirection);
    }

    /** A route is indexed once off the UI thread; step queries reuse its segment bounds and distances. */
    public static final class Index {
        private final List<Point> route;
        private final double[] distances;
        private final Branch root;
        public Index(List<Point> route) { this(route, () -> false); }
        public Index(List<Point> route, BooleanSupplier cancelled) {
            if (route.size() < 2) throw new IllegalArgumentException("Invalid route");
            this.route = List.copyOf(route);
            distances = new double[route.size()];
            for (int i = 1; i < route.size(); i++) {
                if ((i & 255) == 0) check(cancelled);
                distances[i] = distances[i - 1] + distance(route.get(i - 1), route.get(i));
            }
            root = build(1, route.size(), cancelled);
        }
        public int size() { return route.size(); }
        public Point point(int vertex) { return route.get(vertex); }
        public double meters(int vertex) { return distances[vertex]; }
        public List<Point> slice(double start,double end) {
            if(!Double.isFinite(start)||!Double.isFinite(end)||start<0||end<=start||end>distances[distances.length-1]+.01)
                throw new IllegalArgumentException("Invalid path slice");
            List<Point> result=new ArrayList<>();result.add(at(start));
            for(int i=1;i<route.size()-1;i++)if(distances[i]>start && distances[i]<end)result.add(route.get(i));
            result.add(at(end));return List.copyOf(result);
        }
        public Point at(double along) {
            if(!Double.isFinite(along)||along<0||along>distances[distances.length-1]+.01)throw new IllegalArgumentException("Invalid path position");
            int found=java.util.Arrays.binarySearch(distances,along);
            if(found>=0)return route.get(found);
            int upper=-found-1;if(upper>=route.size())return route.get(route.size()-1);
            int lower=Math.max(0,upper-1);double span=distances[upper]-distances[lower];
            double t=span>0?(along-distances[lower])/span:0;Point a=route.get(lower),b=route.get(upper);
            return new Point(a.latitude+(b.latitude-a.latitude)*t,a.longitude+(b.longitude-a.longitude)*t);
        }
        public List<Hit> match(List<Camera> cameras, double tolerance, boolean filterDirection) {
            return match(cameras, tolerance, filterDirection, () -> false);
        }
        public List<Hit> match(List<Camera> cameras, double tolerance, boolean filterDirection, BooleanSupplier cancelled) {
            return match(cameras,tolerance,filterDirection,cancelled,null);
        }
        public List<Hit> match(List<Camera> cameras,double tolerance,boolean filterDirection,BooleanSupplier cancelled,java.util.function.Consumer<DirectionEvent> observer) {
            if (tolerance <= 0 || !Double.isFinite(tolerance)) throw new IllegalArgumentException("Invalid tolerance");
            List<Hit> hits = new ArrayList<>();
            for (Camera camera : cameras) {
                check(cancelled);
                Hit occurrence = null;
                double longitudeScale = METERS_PER_DEGREE * Math.cos(Math.toRadians(camera.point.latitude));
                for (int i : candidates(camera.point, tolerance, cancelled)) {
                    if ((i & 255) == 0) check(cancelled);
                    Point a = route.get(i - 1), b = route.get(i), p = camera.point;
                    double dx = (b.longitude - a.longitude) * longitudeScale;
                    double dy = (b.latitude - a.latitude) * METERS_PER_DEGREE;
                    double px = (p.longitude - a.longitude) * longitudeScale;
                    double py = (p.latitude - a.latitude) * METERS_PER_DEGREE;
                    double squared = dx * dx + dy * dy;
                    if (squared < 0.01) continue;
                    double t = Math.max(0, Math.min(1, (px * dx + py * dy) / squared));
                    double lateral = Math.hypot(px - t * dx, py - t * dy);
                    if (lateral > tolerance) continue;
                    double heading = (Math.toDegrees(Math.atan2(dx, dy)) + 360) % 360;
                    boolean accepted=!filterDirection || directionAccepts(camera.direction,heading);
                    if(observer!=null)try{observer.accept(new DirectionEvent(camera.id,accepted,heading));}catch(RuntimeException ignored){/* Diagnostics cannot change the match. */}
                    if(!accepted)continue;
                    double along = distances[i - 1] + t * (distances[i] - distances[i - 1]);
                    Hit candidate = new Hit(camera, along, lateral);
                    if (occurrence != null && along - occurrence.fromStartMeters > 120) { hits.add(occurrence); occurrence = null; }
                    if (occurrence == null || lateral < occurrence.lateralMeters) occurrence = candidate;
                }
                if (occurrence != null) hits.add(occurrence);
            }
            hits.sort(Comparator.comparingDouble(Hit::fromStartMeters).thenComparing(h -> h.camera.id));
            return List.copyOf(hits);
        }
        public double position(Point point, double minimum, double tolerance) {
            return match(List.of(new Camera("step", point, "", "", 0)), tolerance, false).stream()
                    .filter(hit -> hit.fromStartMeters >= minimum - 1)
                    .min(Comparator.comparingDouble(Hit::lateralMeters).thenComparingDouble(Hit::fromStartMeters))
                    .map(Hit::fromStartMeters).orElse(Double.NaN);
        }
        List<Integer> candidates(Point point, double tolerance, BooleanSupplier cancelled) {
            List<Integer> result = new ArrayList<>();
            double latitude = tolerance / METERS_PER_DEGREE;
            double longitude = latitude / Math.max(1e-12, Math.abs(Math.cos(Math.toRadians(point.latitude))));
            collect(root, point.latitude - latitude, point.latitude + latitude, point.longitude - longitude, point.longitude + longitude, result, cancelled);
            return result;
        }
        private void collect(Branch branch, double south, double north, double west, double east, List<Integer> result, BooleanSupplier cancelled) {
            check(cancelled);
            if (branch.north < south || branch.south > north || branch.east < west || branch.west > east) return;
            if (branch.left != null) { collect(branch.left,south,north,west,east,result,cancelled); collect(branch.right,south,north,west,east,result,cancelled); }
            else for (int i=branch.start;i<branch.end;i++) result.add(i);
        }
        private Branch build(int start, int end, BooleanSupplier cancelled) {
            check(cancelled);
            Branch left = null, right = null;
            double south=90,north=-90,west=180,east=-180;
            if (end-start > 16) {
                int middle=(start+end)>>>1;
                left=build(start,middle,cancelled);right=build(middle,end,cancelled);
                south=Math.min(left.south,right.south);north=Math.max(left.north,right.north);
                west=Math.min(left.west,right.west);east=Math.max(left.east,right.east);
            } else for(int i=start-1;i<end;i++) {
                Point p=route.get(i);south=Math.min(south,p.latitude);north=Math.max(north,p.latitude);
                west=Math.min(west,p.longitude);east=Math.max(east,p.longitude);
            }
            return new Branch(start,end,south,north,west,east,left,right);
        }
        private record Branch(int start,int end,double south,double north,double west,double east,Branch left,Branch right) {}
    }
    private static void check(BooleanSupplier cancelled) { if (cancelled.getAsBoolean()) throw new CancellationException(); }

    public static double distance(Point a, Point b) {
        double x = (b.longitude - a.longitude) * Math.cos(Math.toRadians((a.latitude + b.latitude) / 2));
        return Math.hypot(x, b.latitude - a.latitude) * METERS_PER_DEGREE;
    }

    public static double[] cumulative(List<Point> route) {
        double[] result = new double[route.size()];
        for (int i = 1; i < route.size(); i++) result[i] = result[i - 1] + distance(route.get(i - 1), route.get(i));
        return result;
    }

    /** Monotonic fallback for step anchors when the native vertex offset is not usable. */
    public static double position(List<Point> route, Point point, double minimum, double tolerance) {
        return new Index(route).position(point, minimum, tolerance);
    }

    static boolean directionAccepts(String raw, double heading) {
        if(raw.startsWith("方位角"))try {
            double bearing=Double.parseDouble(raw.substring(3));
            return Double.isFinite(bearing)&&bearing>=0&&bearing<=360&&near(heading,bearing);
        }catch(NumberFormatException ignored){return false;}
        String direction = raw.replace(" ", "").replace("往", "向");
        if (direction.contains("雙向")) {
            if (direction.contains("南北") || direction.contains("北南"))
                return near(heading, 0) || near(heading, 180);
            if (direction.contains("東西") || direction.contains("西東"))
                return near(heading, 90) || near(heading, 270);
            return true;
        }
        String[] patterns = {"南向北", "西向東", "北向南", "東向西"};
        for (int i = 0; i < patterns.length; i++)
            if (direction.contains(patterns[i])) return near(heading, i * 90);
        if (direction.matches("[北東南西]向")) return near(heading, "北東南西".indexOf(direction.charAt(0)) * 90);
        // Unknown descriptions remain candidates, explicitly marked by the UI.
        return true;
    }

    private static boolean near(double actual, double expected) {
        double delta = Math.abs(actual - expected) % 360;
        return Math.min(delta, 360 - delta) <= 65;
    }
}
