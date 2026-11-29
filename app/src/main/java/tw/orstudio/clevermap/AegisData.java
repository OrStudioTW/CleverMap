package tw.orstudio.clevermap;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Provider records stay separate from official audit data, including tombstones. */
final class AegisData {
    static final int MAX=8*1024*1024;
    private static final Gson JSON=new GsonBuilder().setStrictness(Strictness.STRICT).create();
    record Entry(String id,int sequence,int type,double latitude,double longitude,double bearing,int limit,
                 String flags,String details,String address,String wire) {}
    record State(int base,int cursor,long checkedAt,Map<String,Entry> rows) {
        State {rows=Collections.unmodifiableMap(new LinkedHashMap<>(rows));}
    }
    static JsonElement json(String text)throws IOException {
        try{return JSON.fromJson(text,JsonElement.class);}
        catch(JsonParseException|IllegalArgumentException error){throw new IOException("Invalid provider JSON",error);}
    }
    static Entry entry(JsonElement element)throws IOException {
        try {
            JsonObject o=element.getAsJsonObject();String id=o.get("a").getAsString();
            int type=integer(o,"d"),seq=integer(o,"o"),limit=type==0&&!o.has("i")?0:integer(o,"i");
            double lat=type==0&&!o.has("g")?0:o.get("g").getAsDouble(),lon=type==0&&!o.has("f")?0:o.get("f").getAsDouble(),
                    bearing=type==0&&!o.has("h")?0:o.get("h").getAsDouble();
            if(!id.matches("[A-Za-z0-9_-]{1,96}") || seq<0 || !Set.of(0,1,2,3,5,6,7,9).contains(type)
                    || limit<0 || limit>130 || !Double.isFinite(bearing) || bearing<0 || bearing>360
                    || type!=0 && (!Double.isFinite(lat)||!Double.isFinite(lon)||lat<20||lat>27||lon<117||lon>123))
                throw new IOException("Invalid provider record");
            return new Entry(id,seq,type,lat,lon,bearing,limit,text(o,"m"),text(o,"n"),text(o,"p"),JSON.toJson(o));
        }catch(IllegalStateException|NullPointerException|NumberFormatException error){throw new IOException("Incomplete provider record",error);}
    }
    private static int integer(JsonObject o,String key)throws IOException {
        String value=o.get(key).getAsString();
        if(!value.matches("[0-9]{1,9}"))throw new IOException("Invalid provider integer");
        return Integer.parseInt(value);
    }
    private static String text(JsonObject o,String key)throws IOException {
        String value=o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsString():"";
        if(value.length()>200000)throw new IOException("Oversized provider text");return value;
    }
    static State apply(State current,JsonElement response,long checked)throws IOException {
        if(response==null)throw new IOException("Empty provider response");
        if(response.isJsonObject()) {
            JsonObject object=response.getAsJsonObject();
            if(object.size()==1 && object.has("ret") && object.get("ret").isJsonPrimitive()
                    && object.get("ret").getAsString().equals("empty"))
                return new State(current.base,current.cursor,checked,current.rows);
            throw new IOException("Provider rejected update");
        }
        if(!response.isJsonArray() || response.getAsJsonArray().size()>20000)throw new IOException("Invalid update envelope");
        List<Entry> updates=new ArrayList<>();
        for(JsonElement value:response.getAsJsonArray())updates.add(entry(value));
        if(updates.isEmpty())throw new IOException("Unconfirmed empty update");
        updates.sort(Comparator.comparingInt(Entry::sequence));
        Map<String,Entry> rows=new LinkedHashMap<>(current.rows);int cursor=current.cursor;
        Map<String,Entry> seen=new HashMap<>();
        for(Entry value:updates) {
            Entry conflict=seen.put(value.id+"/"+value.sequence,value);
            if(conflict!=null&&!json(conflict.wire).equals(json(value.wire)))throw new IOException("Conflicting provider update");
            if(value.sequence>current.cursor) {rows.put(value.id,value);cursor=Math.max(cursor,value.sequence);}
        }
        if(rows.size()>20000)throw new IOException("Oversized provider catalog");
        State next=new State(current.base,cursor,checked,rows);
        if(cameras(next,true).isEmpty())throw new IOException("Update removed all usable points");
        return next;
    }
    static byte[] encode(State state)throws IOException {
        JsonObject object=new JsonObject();object.addProperty("base",state.base);object.addProperty("cursor",state.cursor);object.addProperty("checkedAt",state.checkedAt);
        JsonArray array=new JsonArray();for(Entry e:state.rows.values())array.add(json(e.wire));object.add("rows",array);
        byte[] raw=JSON.toJson(object).getBytes(StandardCharsets.UTF_8);if(raw.length>MAX)throw new IOException("Oversized provider cache");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream header=new DataOutputStream(bytes);header.writeInt(0x41454731);header.writeInt(raw.length);header.write(digest(raw));
        try(GZIPOutputStream gzip=new GZIPOutputStream(bytes)){gzip.write(raw);}return bytes.toByteArray();
    }
    static State decode(byte[] bytes)throws IOException {
        if(bytes.length>MAX)throw new IOException("Oversized provider cache");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))) {
            if(in.readInt()!=0x41454731)throw new IOException("Unknown provider cache");int size=in.readInt();
            if(size<=0||size>MAX)throw new IOException("Invalid provider cache size");byte[] hash=new byte[32];in.readFully(hash);
            byte[] raw;try(GZIPInputStream gzip=new GZIPInputStream(in)){raw=bounded(gzip);}
            if(raw.length!=size||!MessageDigest.isEqual(hash,digest(raw)))throw new IOException("Damaged provider cache");
            JsonObject o=json(new String(raw,StandardCharsets.UTF_8)).getAsJsonObject();
            int base=integer(o,"base"),cursor=integer(o,"cursor");long checked=o.get("checkedAt").getAsLong();
            JsonArray values=o.getAsJsonArray("rows");if(checked<0||cursor<base||values.size()>20000)throw new IOException("Invalid provider cache metadata");
            Map<String,Entry> rows=new LinkedHashMap<>();
            for(JsonElement v:values){Entry e=entry(v);if(e.sequence>cursor||rows.putIfAbsent(e.id,e)!=null)throw new IOException("Invalid provider cache identity");}
            State state=new State(base,cursor,checked,rows);if(cameras(state,true).isEmpty())throw new IOException("No usable provider records");return state;
        }catch(IllegalStateException|NullPointerException|JsonParseException error){throw new IOException("Invalid provider cache",error);}
    }
    static byte[] bounded(InputStream in)throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
        while((n=in.read(buffer))!=-1){if(bytes.size()+n>MAX)throw new IOException("Oversized provider response");bytes.write(buffer,0,n);}return bytes.toByteArray();
    }
    static byte[] digest(byte[] bytes) {try{return MessageDigest.getInstance("SHA-256").digest(bytes);}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}}
    static List<Camera> cameras(State state,boolean moving) {
        List<Camera> out=new ArrayList<>();
        for(Entry e:state.rows.values()) {
            if(e.type<1||e.type>3||!moving&&e.type!=1)continue;
            Set<String> flags=new HashSet<>(Arrays.asList(e.flags.split(";")));
            Kind kind=flags.contains("AVG")?Kind.SECTION:flags.stream().anyMatch(Set.of("ANR","AMD","ABR","ADL","ADT","ANP","ACC")::contains)?Kind.TECHNOLOGY:e.limit>0?Kind.SPEED:null;
            if(kind==null)continue; // Unmapped zero-limit reminders are retained raw, never invented as enforcement.
            String category=e.type==1?"固定式":e.type==2?"移動式":"經常出沒點";
            List<String> rules=new ArrayList<>();if(flags.contains("ANR"))rules.add("噪音取締");if(flags.contains("ABR"))rules.add("闖紅燈");if(flags.contains("ADL"))rules.add("違規左轉");if(flags.contains("ADT"))rules.add("車距蒐證");if(flags.contains("ANP"))rules.add("違規停車／臨停");if(flags.contains("ACC"))rules.add("攝影蒐證");
            if(flags.contains("AMD"))rules.add("科技執法（未詳列項目）");
            String description="神盾類型："+category+(rules.isEmpty()?"":"；"+String.join("、",rules));
            Point end=kind==Kind.SECTION?end(e.details):null;
            String id="aegis-"+e.id,source="aegis:"+e.type;
            String address=e.address.isBlank()?"未提供道路名稱":e.address;
            out.add(new Camera(id,new Point(e.latitude,e.longitude),address,"方位角"+e.bearing,e.limit,kind,
                    kind==Kind.SECTION?(end==null?Position.REFERENCE:Position.START):Position.POINT,description,source,e.flags));
            if(end!=null)out.add(new Camera(id+"-end",end,address,"方位角"+endBearing(e.details,e.bearing),e.limit,Kind.SECTION,Position.END,description,source,e.flags));
        }
        return List.copyOf(out);
    }
    private static String parameter(String text,String key) {
        for(String v:text.split("\\|"))if(v.startsWith(key+"="))return v.substring(key.length()+1);return "";
    }
    private static Point end(String detail) {
        try{String[] pair=parameter(detail,"avg_end").split("@");if(pair.length!=2)return null;return CameraData.point(pair[0],pair[1]);}
        catch(IOException|IllegalArgumentException ignored){return null;}
    }
    private static double endBearing(String detail,double fallback) {
        try{double v=Double.parseDouble(parameter(detail,"end_angle"));return Double.isFinite(v)&&v>=0&&v<=360?v:fallback;}
        catch(NumberFormatException ignored){return fallback;}
    }
    static int movingType(Camera camera) {return camera.source().equals("aegis:2")?2:camera.source().equals("aegis:3")?3:0;}
}
