package tw.orstudio.clevermap;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPInputStream;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Independent road identities, not GPS altitude or physical lane occupancy. Unknown never excludes. */
final class RoadAreas {
    enum Decision { MATCHED, DIFFERENT_ROAD, UNKNOWN }
    enum Structure { BASE, BRIDGE, UNKNOWN }
    record Result(List<Hit> hits,Map<Hit,Decision> decisions) {
        Result {hits=List.copyOf(hits);decisions=Map.copyOf(decisions);}
        long count(Decision d){return decisions.values().stream().filter(v->v==d).count();}
    }
    static final class Way {
        final long id;final Structure structure;final int direction;final List<Point> points;
        final double south,north,west,east;
        private volatile Index index;
        Way(long id,Structure structure,int direction,List<Point> points) {
            this.id=id;this.structure=structure;this.direction=direction;this.points=List.copyOf(points);
            south=points.stream().mapToDouble(Point::latitude).min().orElseThrow();
            north=points.stream().mapToDouble(Point::latitude).max().orElseThrow();
            west=points.stream().mapToDouble(Point::longitude).min().orElseThrow();
            east=points.stream().mapToDouble(Point::longitude).max().orElseThrow();
        }
        synchronized Index index(){if(index==null)index=new Index(points);return index;}
        boolean contains(Window w) {
            double lat=5.01/111195.08,lon=lat/Math.cos(Math.toRadians(w.south));
            return south<=w.south+lat&&north>=w.north-lat&&west<=w.west+lon&&east>=w.east-lon;
        }
    }
    private record Window(List<Point> points,double south,double north,double west,double east) {
        static Window ending(Index index,double end) {
            if(!Double.isFinite(end)||end<100||end>index.meters(index.size()-1)+.01)return null;
            List<Point> p=new ArrayList<>();for(int i=0;i<=5;i++)p.add(index.at(end-100+i*20));
            return new Window(List.copyOf(p),p.stream().mapToDouble(Point::latitude).min().orElseThrow(),
                    p.stream().mapToDouble(Point::latitude).max().orElseThrow(),
                    p.stream().mapToDouble(Point::longitude).min().orElseThrow(),p.stream().mapToDouble(Point::longitude).max().orElseThrow());
        }
    }
    static final class Graph {
        static final Graph EMPTY=new Graph(List.of());
        final List<Way> ways;
        Graph(List<Way> ways){this.ways=List.copyOf(ways);}
        Way unique(Window window,BooleanSupplier cancelled) {
            if(window==null)return null;Way found=null;
            for(Way way:ways) {
                check(cancelled);if(!way.contains(window)||!fits(way,window,cancelled))continue;
                if(found!=null)return null;found=way;
            }
            return found;
        }
    }
    private record Source(Camera camera,Way way) {}
    static final class Catalog {
        static final Catalog EMPTY=new Catalog(List.of(),Graph.EMPTY,Map.of(),Map.of());
        final List<Camera> owner;final Graph graph;final Map<String,Source> sources;
        final Map<Long,Set<RoadContext>> lanes;
        Catalog(List<Camera> owner,Graph graph,Map<String,Source> sources,Map<Long,Set<RoadContext>> lanes) {
            this.owner=owner;this.graph=graph;this.sources=Map.copyOf(sources);
            Map<Long,Set<RoadContext>> copy=new HashMap<>();lanes.forEach((k,v)->copy.put(k,Set.copyOf(v)));this.lanes=Map.copyOf(copy);
        }
    }
    static Catalog read(AegisData.State state,Graph graph,List<Camera> cameras) {
        if(graph.ways.isEmpty())return Catalog.EMPTY;
        Map<String,Source> sources=new HashMap<>();Map<Long,Set<RoadContext>> lanes=new HashMap<>();
        for(Camera camera:cameras) {
            Set<RoadContext> context=RoadContext.of(camera);
            if(camera.position()!=Position.POINT||!camera.id().startsWith("aegis-")||!RoadContext.known(camera)||conflicting(context))continue;
            AegisData.Entry entry=state.rows().get(camera.id().substring("aegis-".length()));
            if(entry==null)continue;
            try {
                String raw=AegisData.json(entry.wire()).getAsJsonObject().get("j").getAsString();
                String[] values=raw.split("@",-1);if(values.length<2||values.length>20000)continue;
                List<Point> points=new ArrayList<>();
                for(String value:values){String[] p=value.split(",",-1);if(p.length!=2)throw new IllegalArgumentException();points.add(CameraData.point(p[0],p[1]));}
                if(distance(points.get(points.size()-1),camera.point())>10)continue;
                Index index=new Index(points);Way way=graph.unique(Window.ending(index,index.meters(index.size()-1)),()->false);
                if(way==null||context.contains(RoadContext.UPPER)&&way.structure!=Structure.BRIDGE
                        ||(context.contains(RoadContext.LOWER)||context.contains(RoadContext.SURFACE))&&way.structure!=Structure.BASE)continue;
                sources.put(camera.id(),new Source(camera,way));
                for(RoadContext lane:List.of(RoadContext.FAST_LANE,RoadContext.SLOW_LANE))if(context.contains(lane))
                    lanes.computeIfAbsent(way.id,k->EnumSet.noneOf(RoadContext.class)).add(lane);
            }catch(IOException|RuntimeException ignored){/* Raw source and coordinate candidate remain intact. */}
        }
        return new Catalog(cameras,graph,sources,lanes);
    }
    static Result match(Index route,List<Hit> raw,Catalog catalog,BooleanSupplier cancelled) {
        List<Hit> retained=new ArrayList<>();Map<Hit,Decision> decisions=new LinkedHashMap<>();
        for(Hit hit:raw) {
            check(cancelled);Decision decision=decide(route,hit,catalog,cancelled);decisions.put(hit,decision);
            if(decision!=Decision.DIFFERENT_ROAD)retained.add(hit);
        }
        return new Result(retained,decisions);
    }
    private static Decision decide(Index route,Hit hit,Catalog catalog,BooleanSupplier cancelled) {
        Source source=catalog.sources.get(hit.camera().id());if(source==null||!source.camera.equals(hit.camera()))return Decision.UNKNOWN;
        Window window=Window.ending(route,hit.fromStartMeters());Way selected=catalog.graph.unique(window,cancelled);
        if(selected==null)return Decision.UNKNOWN;
        if(selected.id==source.way.id)return Decision.MATCHED;
        // A junction, merge, or near-identical centerline is insufficient evidence for exclusion.
        for(Point p:window.points){check(cancelled);if(Double.isFinite(source.way.index().position(p,0,10)))return Decision.UNKNOWN;}
        Set<RoadContext> context=RoadContext.of(hit.camera());
        boolean above=context.contains(RoadContext.UPPER)&&source.way.structure==Structure.BRIDGE&&selected.structure==Structure.BASE;
        boolean below=(context.contains(RoadContext.LOWER)||context.contains(RoadContext.SURFACE))
                &&source.way.structure==Structure.BASE&&selected.structure==Structure.BRIDGE;
        if(above||below)return Decision.DIFFERENT_ROAD;
        // The number of lanes/highway category never supplies FAST/SLOW. Both identities require source anchors.
        Set<RoadContext> own=catalog.lanes.getOrDefault(source.way.id,Set.of()),other=catalog.lanes.getOrDefault(selected.id,Set.of());
        if(own.size()==1&&other.size()==1&&!own.equals(other)&&!Collections.disjoint(context,own))return Decision.DIFFERENT_ROAD;
        return Decision.UNKNOWN; // Including bridge vs bridge: layer numbers are not absolute road floors.
    }
    private static boolean fits(Way way,Window window,BooleanSupplier cancelled) {
        double first=Double.NaN,previous=Double.NaN;int sign=0;
        for(Point p:window.points) {
            check(cancelled);List<Hit> hits=way.index().match(List.of(new Camera("road",p,"","",0)),5,false,cancelled);
            if(hits.size()!=1)return false;double at=hits.get(0).fromStartMeters();
            if(!Double.isFinite(first))first=at;
            else {
                double delta=at-previous;if(Math.abs(delta)<1)return false;
                int next=delta>0?1:-1;if(sign!=0&&next!=sign)return false;sign=next;
            }
            previous=at;
        }
        double span=previous-first;
        return Math.abs(span)>=75&&Math.abs(span)<=125&&(way.direction==0||sign==way.direction);
    }
    private static boolean conflicting(Set<RoadContext> c) {
        return c.contains(RoadContext.UPPER)&&(c.contains(RoadContext.LOWER)||c.contains(RoadContext.SURFACE))
                ||c.contains(RoadContext.FAST_LANE)&&c.contains(RoadContext.SLOW_LANE)
                ||c.contains(RoadContext.FREEWAY)&&c.contains(RoadContext.SURFACE);
    }
    private static void check(BooleanSupplier cancelled){if(cancelled.getAsBoolean())throw new CancellationException();}

    /** Small offline ODbL extract only. Malformed/unsupported assets disable this optional filter. */
    static Graph graph(InputStream packed)throws IOException {
        InputStream bounded=new FilterInputStream(new GZIPInputStream(packed)) {
            int bytes;
            @Override public int read()throws IOException{int v=super.read();if(v!=-1&&++bytes>32*1024*1024)throw new IOException("Oversized road graph");return v;}
            @Override public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,len);if(n>0&&(bytes+=n)>32*1024*1024)throw new IOException("Oversized road graph");return n;}
        };
        try(JsonReader reader=new JsonReader(new InputStreamReader(bounded,StandardCharsets.UTF_8))) {
            int schema=0,total=0;boolean seen=false;Set<Long> ids=new HashSet<>();List<Way> ways=new ArrayList<>();reader.beginObject();
            while(reader.hasNext())switch(reader.nextName()) {
                case "schema" -> schema=reader.nextInt();
                case "ways" -> {
                    if(seen)throw new IOException("Duplicate road graph");seen=true;reader.beginArray();
                    while(reader.hasNext()) {
                        long id=0;Map<String,String> tags=new HashMap<>();List<Point> points=new ArrayList<>();reader.beginObject();
                        while(reader.hasNext())switch(reader.nextName()) {
                            case "id" -> id=reader.nextLong();
                            case "tags" -> {reader.beginObject();while(reader.hasNext()){String k=reader.nextName(),v=reader.nextString();if(k.length()>64||v.length()>1024)throw new IOException("Invalid road tag");tags.put(k,v);}reader.endObject();}
                            case "points" -> {
                                reader.beginArray();while(reader.hasNext()){reader.beginArray();long lat=reader.nextLong(),lon=reader.nextLong();reader.endArray();
                                    Point p=new Point(lat/1e7,lon/1e7);if(p.latitude()<20||p.latitude()>27||p.longitude()<117||p.longitude()>123)throw new IOException("Invalid road coordinate");points.add(p);
                                    if(points.size()>20000||++total>500000)throw new IOException("Oversized road geometry");}reader.endArray();
                            }
                            default -> reader.skipValue();
                        }
                        reader.endObject();if(id<=0||!ids.add(id)||points.size()<2||ways.size()>=50000)throw new IOException("Invalid road identity");
                        String direction=tags.getOrDefault("oneway","");int one=Set.of("yes","1","true").contains(direction)?1:direction.equals("-1")?-1:0;
                        Structure structure=Structure.UNKNOWN;
                        boolean normal=List.of("tunnel","covered","indoor","location").stream().allMatch(k->!tags.containsKey(k)||tags.get(k).equals("no"));
                        String bridge=tags.getOrDefault("bridge",""),layer=tags.getOrDefault("layer","0");
                        if(normal&&Set.of("yes","viaduct").contains(bridge)&&layer.matches("[1-5]"))structure=Structure.BRIDGE;
                        else if(normal&&(bridge.isEmpty()||bridge.equals("no"))&&layer.equals("0"))structure=Structure.BASE;
                        ways.add(new Way(id,structure,one,points));
                    }
                    reader.endArray();
                }
                default -> reader.skipValue();
            }
            reader.endObject();if(schema!=1||!seen||ways.isEmpty()||reader.peek()!=JsonToken.END_DOCUMENT)throw new IOException("Unsupported road graph");
            return new Graph(ways);
        }catch(IllegalStateException|IllegalArgumentException error){throw new IOException("Invalid road graph",error);}
    }
}
