package tw.orstudio.clevermap;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** A bounded, original-geometry extract. Candidate overlap is not physical occupancy. */
final class RoadHeightModel {
    record Area(String id,String structure,double error) {}
    record Binding(String cameraId,String areaId,double latitude,double longitude,boolean physicalVerified,
                   int sourceType,double sourceBearing,RoadContext sourceLevel,String approachSha256) {}
    record Query(List<RoadHeightAssessment.Surface> surfaces) {
        Query {surfaces=List.copyOf(surfaces);}
        Set<String> identities(){Set<String> ids=new HashSet<>();for(var s:surfaces)ids.add(s.id());return Set.copyOf(ids);}
    }
    static final RoadHeightModel EMPTY=new RoadHeightModel();
    private final List<Area> areas;
    private final List<double[]> triangles;
    private final Map<Long,List<Integer>> cells;
    private final Map<String,Binding> bindings;
    final String version;
    final boolean actualDatumVerified,qualityVerified,coverageComplete,publicationCoherent;
    private final double lon0,lat0,scaleX,scaleY;
    private RoadHeightModel(){areas=List.of();triangles=List.of();cells=Map.of();bindings=Map.of();version="";actualDatumVerified=qualityVerified=coverageComplete=publicationCoherent=false;lon0=lat0=0;scaleX=scaleY=1;}
    private RoadHeightModel(List<Area> areas,List<double[]> triangles,Map<String,Binding> bindings,String version,double lon0,double lat0,double scaleX,double scaleY,boolean datum,boolean quality,boolean coverage,boolean coherent)throws IOException {
        this.areas=List.copyOf(areas);this.triangles=List.copyOf(triangles);this.bindings=Map.copyOf(bindings);this.version=version;
        this.lon0=lon0;this.lat0=lat0;this.scaleX=scaleX;this.scaleY=scaleY;actualDatumVerified=datum;qualityVerified=quality;coverageComplete=coverage;publicationCoherent=coherent;
        Map<Long,List<Integer>> index=new HashMap<>();int entries=0;
        for(int i=0;i<triangles.size();i++) {
            double[] t=triangles.get(i);int west=cell(Math.min(t[1],Math.min(t[4],t[7]))),east=cell(Math.max(t[1],Math.max(t[4],t[7]))),south=cell(Math.min(t[2],Math.min(t[5],t[8]))),north=cell(Math.max(t[2],Math.max(t[5],t[8])));
            if((long)(east-west+1)*(north-south+1)>4096)throw new IOException("Unbounded road-height triangle");
            for(int x=west;x<=east;x++)for(int y=south;y<=north;y++){if(++entries>1000000)throw new IOException("Oversized road-height index");index.computeIfAbsent(key(x,y),k->new ArrayList<>()).add(i);}
        }
        cells=Map.copyOf(index);
    }
    boolean available(){return !triangles.isEmpty();}
    int areaCount(){return areas.size();}
    int triangleCount(){return triangles.size();}
    Binding geometryHint(RouteMatcher.Camera camera,AegisData.Entry source) {
        if(source==null||camera.position()!=RouteMatcher.Position.POINT||!camera.id().equals("aegis-"+source.id())
                ||!camera.source().equals("aegis:"+source.type())||!camera.direction().equals("方位角"+source.bearing())
                ||!camera.providerFlags().equals(source.flags())||RoadContext.conflicting(camera))return null;
        Binding hint=bindings.get(source.id());
        if(hint==null||hint.sourceLevel()==null||hint.sourceType()!=source.type()||hint.sourceBearing()!=source.bearing()
                ||hint.latitude()!=source.latitude()||hint.longitude()!=source.longitude()
                ||camera.point().latitude()!=source.latitude()||camera.point().longitude()!=source.longitude()
                ||!RoadContext.of(camera).contains(hint.sourceLevel()))return null;
        try {
            var approach=AegisData.json(source.wire()).getAsJsonObject().get("j");
            if(approach==null||!approach.isJsonPrimitive()||!approach.getAsJsonPrimitive().isString())return null;
            byte[] digest=AegisData.digest(approach.getAsString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex=new StringBuilder(64);
            for(byte b:digest)hex.append(Character.forDigit((b&255)>>>4,16)).append(Character.forDigit(b&15,16));
            return hex.toString().equals(hint.approachSha256())?hint:null;
        }catch(IOException|RuntimeException invalid){return null;}
    }
    Query query(HeightEvidence.Position position,double radius) {
        if(position==null||!position.valid()||!Double.isFinite(radius)||radius<0||radius>100)return new Query(List.of());
        double x=(position.longitude()-lon0)*scaleX,y=(position.latitude()-lat0)*scaleY;
        if(!Double.isFinite(x)||!Double.isFinite(y)||Math.abs(x)>1000000||Math.abs(y)>1000000)return new Query(List.of());
        Set<Integer> candidates=new HashSet<>();
        for(int gx=cell(x-radius);gx<=cell(x+radius);gx++)for(int gy=cell(y-radius);gy<=cell(y+radius);gy++)candidates.addAll(cells.getOrDefault(key(gx,gy),List.of()));
        Map<Integer,double[]> ranges=new TreeMap<>();
        for(int i:candidates) {
            double[] t=triangles.get(i);if(!touches(x,y,radius,t))continue;
            double lo=Math.min(t[3],Math.min(t[6],t[9])),hi=Math.max(t[3],Math.max(t[6],t[9]));
            double[] range=ranges.computeIfAbsent((int)t[0],k->new double[]{Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY});range[0]=Math.min(range[0],lo);range[1]=Math.max(range[1],hi);
        }
        List<RoadHeightAssessment.Surface> result=new ArrayList<>();
        for(var entry:ranges.entrySet()){Area a=areas.get(entry.getKey());result.add(new RoadHeightAssessment.Surface(a.id(),entry.getValue()[0],entry.getValue()[1],a.error()));}
        return new Query(result);
    }
    private static int cell(double v){return (int)Math.floor(v/32);}
    private static long key(int x,int y){return ((long)x<<32)^(y&0xffffffffL);}
    private static double cross(double ax,double ay,double bx,double by,double x,double y){return (bx-ax)*(y-ay)-(by-ay)*(x-ax);}
    private static boolean touches(double x,double y,double r,double[] t) {
        double a=cross(t[1],t[2],t[4],t[5],x,y),b=cross(t[4],t[5],t[7],t[8],x,y),c=cross(t[7],t[8],t[1],t[2],x,y);
        if(a>=0&&b>=0&&c>=0||a<=0&&b<=0&&c<=0)return true;
        return distance(x,y,t[1],t[2],t[4],t[5])<=r||distance(x,y,t[4],t[5],t[7],t[8])<=r||distance(x,y,t[7],t[8],t[1],t[2])<=r;
    }
    private static double distance(double x,double y,double ax,double ay,double bx,double by) {
        double dx=bx-ax,dy=by-ay,d=dx*dx+dy*dy,u=d>0?Math.max(0,Math.min(1,((x-ax)*dx+(y-ay)*dy)/d)):0;
        return Math.hypot(x-ax-u*dx,y-ay-u*dy);
    }
    static RoadHeightModel read(InputStream packed)throws IOException {
        try(InputStream gzip=new GZIPInputStream(packed)) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int read;
            while((read=gzip.read(buffer))!=-1){if(bytes.size()+read>12*1024*1024)throw new IOException("Oversized road-height data");bytes.write(buffer,0,read);}
            byte[] raw=bytes.toByteArray();
            JsonObject root=JsonParser.parseString(new String(raw,StandardCharsets.UTF_8)).getAsJsonObject();
            if(root.get("schema").getAsInt()!=1||root.get("declaredVerticalWkid").getAsInt()!=5773)throw new IOException("Unsupported road-height schema");
            String version=root.get("modelVersion").getAsString();if(version.isEmpty()||version.length()>128)throw new IOException("Invalid road-height version");
            JsonArray ref=root.getAsJsonArray("reference"),scale=root.getAsJsonArray("scale");if(ref.size()!=2||scale.size()!=2)throw new IOException("Invalid road-height reference");
            double lon=number(ref.get(0)),lat=number(ref.get(1)),sx=number(scale.get(0)),sy=number(scale.get(1));
            if(Math.abs(lon)>180||Math.abs(lat)>90||sx<=0||sy<=0||sx>120000||sy>120000)throw new IOException("Invalid road-height projection");
            List<Area> areas=new ArrayList<>();Set<String> identities=new HashSet<>();
            for(JsonElement element:root.getAsJsonArray("areas")) {
                JsonObject a=element.getAsJsonObject();String id=a.get("id").getAsString(),structure=a.get("structure").getAsString();
                double error=a.get("heightError").isJsonNull()?Double.NaN:number(a.get("heightError"));
                if(id.isEmpty()||id.length()>128||structure.length()>128||!identities.add(id)||Double.isFinite(error)&&error<0||areas.size()>=5000)throw new IOException("Invalid road-height identity");
                areas.add(new Area(id,structure,error));
            }
            List<double[]> triangles=new ArrayList<>();
            for(JsonElement element:root.getAsJsonArray("triangles")) {
                JsonArray a=element.getAsJsonArray();if(a.size()!=10||triangles.size()>=100000)throw new IOException("Invalid road-height geometry");
                double[] t=new double[10];for(int i=0;i<10;i++)t[i]=number(a.get(i));
                if(t[0]!=(int)t[0]||t[0]<0||t[0]>=areas.size())throw new IOException("Unknown road-height identity");
                for(int i=1;i<10;i++)if(Math.abs(t[i])>100000)throw new IOException("Invalid road-height vertex");
                if(Math.abs(cross(t[1],t[2],t[4],t[5],t[7],t[8]))<1e-8)throw new IOException("Degenerate road-height geometry");triangles.add(t);
            }
            Map<String,Binding> bindings=new HashMap<>();
            for(JsonElement element:root.getAsJsonArray("bindings")) {
                JsonObject b=element.getAsJsonObject();String id=b.get("cameraId").getAsString(),area=b.get("areaId").getAsString();double by=number(b.get("latitude")),bx=number(b.get("longitude"));
                if(id.isEmpty()||id.length()>128||!identities.contains(area)||Math.abs(by)>90||Math.abs(bx)>180||bindings.containsKey(id)||bindings.size()>=5000)throw new IOException("Invalid road-height binding");
                // Older extracts remain usable for surface queries without source-checked camera hints.
                int type=0;double bearing=Double.NaN;RoadContext level=null;String hash="";
                if(b.has("approachSha256")) {
                    type=b.get("sourceType").getAsInt();bearing=number(b.get("sourceBearing"));
                    level=RoadContext.valueOf(b.get("sourceLevel").getAsString());hash=b.get("approachSha256").getAsString();
                    if(type<1||type>3||bearing<0||bearing>360||level!=RoadContext.UPPER&&level!=RoadContext.LOWER||!hash.matches("[0-9a-f]{64}"))
                        throw new IOException("Invalid camera hint source");
                }
                bindings.put(id,new Binding(id,area,by,bx,b.get("physicalVerified").getAsBoolean(),type,bearing,level,hash));
            }
            if(areas.isEmpty()||triangles.isEmpty())throw new IOException("Empty road-height data");
            return new RoadHeightModel(areas,triangles,bindings,version,lon,lat,sx,sy,root.get("actualDatumVerified").getAsBoolean(),root.get("qualityVerified").getAsBoolean(),root.get("coverageComplete").getAsBoolean(),root.get("publicationCoherent").getAsBoolean());
        }catch(RuntimeException e){throw new IOException("Invalid road-height data",e);}
    }
    private static double number(JsonElement e)throws IOException{double value=e.getAsDouble();if(!Double.isFinite(value))throw new IOException("Nonfinite road-height value");return value;}
}
