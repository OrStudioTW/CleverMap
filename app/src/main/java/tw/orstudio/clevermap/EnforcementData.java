package tw.orstudio.clevermap;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.*;
import static tw.orstudio.clevermap.RouteMatcher.*;

/** Explicit adapters for reviewed official schemas; never geocodes or invents interval endpoints. */
public final class EnforcementData {
    public record Source(String key, int dataset, String city, String encoding, String description,
                         String host, int minimum) {}
    public static final List<Source> SOURCES = List.of(
        new Source("npa", 7320, "", "UTF-8", "測速執法設置點", "opdadm.moi.gov.tw", 100),
        new Source("taipei-tech", 135957, "臺北市", "Big5", "臺北市智慧管理科技執法設備資料表", "data.taipei", 1),
        new Source("taoyuan-tech", 178168, "桃園市", "Big5", "桃園市科技執法設備設置地點.*", "opendata.tycg.gov.tw", 1),
        new Source("taichung-tech", 170673, "臺中市", "UTF-8", "科技執法取締地點.*", "newdatacenter.taichung.gov.tw", 1),
        new Source("taichung-section", 172725, "臺中市", "UTF-8", "區間平均速率執法.*", "newdatacenter.taichung.gov.tw", 1),
        new Source("ntpc-section", 126156, "新北市", "UTF-8", "區間平均速率執法設備設置地點", "data.ntpc.gov.tw", 1),
        new Source("keelung-tech", 178159, "基隆市", "Big5", "基隆市科技執法取締地點", "www.klg.gov.tw", 1),
        new Source("keelung-section", 178159, "基隆市", "Big5", "基隆市科技執法取締地點\\(區間平均速率執法\\)", "www.klg.gov.tw", 1),
        new Source("hsinchu-section", 172950, "新竹縣", "Big5", "新竹縣政府警察局區間測速", "ws.hsinchu.gov.tw", 1),
        new Source("nantou-section", 171261, "南投縣", "UTF-8", "南投縣政府警察局固定式區間平均速率執法設備設置地點.*", "data.nantou.gov.tw", 1),
        new Source("penghu-tech", 172940, "澎湖縣", "UTF-8", ".*", "opendata.penghu.gov.tw", 1),
        new Source("pingtung-tech", 159972, "屏東縣", "UTF-8", "屏東縣政府警察局科技執法點位", "www-ws.pthg.gov.tw", 1),
        new Source("kaohsiung-tech", 176561, "高雄市", "UTF-8", ".*", "data.kcg.gov.tw", 1),
        new Source("kaohsiung-pedestrian", 176555, "高雄市", "UTF-8", ".*", "data.kcg.gov.tw", 1),
        new Source("kaohsiung-parking", 176553, "高雄市", "UTF-8", ".*", "data.kcg.gov.tw", 1),
        new Source("kaohsiung-vehicle", 176551, "高雄市", "UTF-8", ".*", "data.kcg.gov.tw", 1),
        new Source("kaohsiung-section", 176559, "高雄市", "UTF-8", ".*", "data.kcg.gov.tw", 1)
    );
    public static Source source(String key) { return SOURCES.stream().filter(s -> s.key.equals(key)).findFirst().orElseThrow(); }
    public record Distribution(String description, String format, String url) {}
    public static String distribution(List<Distribution> items, Source source) throws IOException {
        String selected = null;
        long best = Long.MIN_VALUE;
        for (Distribution item : items) {
            String description = item.description.strip();
            if (!item.format.strip().equalsIgnoreCase("CSV") || !description.matches(source.description)) continue;
            long rank = 0;
            java.util.regex.Matcher numbers = java.util.regex.Pattern.compile("[0-9]+").matcher(description);
            while (numbers.find()) rank = rank * 1000 + Long.parseLong(numbers.group());
            if (description.contains("下半年")) rank = rank * 2 + 1;
            else if (description.contains("上半年")) rank *= 2;
            if (rank > best) { best = rank; selected = item.url; }
            else if (rank == best && !item.url.equals(selected)) throw new IOException("Ambiguous official source");
        }
        if (selected == null) throw new IOException("Official CSV unavailable");
        return selected;
    }
    public static List<Camera> select(List<Camera> cameras, boolean speed, boolean tech, boolean section) {
        return cameras.stream().filter(c -> switch (c.kind()) { case SPEED -> speed; case TECHNOLOGY -> tech; case SECTION -> section; }).collect(java.util.stream.Collectors.toList());
    }
    public static List<Hit> match(List<Point> route, List<Camera> cameras, double tolerance, boolean filterDirection) {
        return match(new RouteMatcher.Index(route), cameras, tolerance, filterDirection, () -> false);
    }
    public static List<Hit> match(RouteMatcher.Index route, List<Camera> cameras, double tolerance,
                                  boolean filterDirection, java.util.function.BooleanSupplier cancelled) {
        return match(route,cameras,tolerance,filterDirection,cancelled,null);
    }
    public static List<Hit> match(RouteMatcher.Index route,List<Camera> cameras,double tolerance,boolean filterDirection,
                                 java.util.function.BooleanSupplier cancelled,java.util.function.Consumer<RouteMatcher.DirectionEvent> observer) {
        List<Hit> hits = route.match(cameras, tolerance, filterDirection, cancelled,observer);
        if (!filterDirection) return hits;
        Map<String, List<Hit>> pairs = new HashMap<>();
        for (Hit hit : hits) if (hit.camera().position() == Position.START || hit.camera().position() == Position.END)
            pairs.computeIfAbsent(pairId(hit.camera()), k -> new ArrayList<>()).add(hit);
        return hits.stream().filter(hit -> {
            Camera camera = hit.camera();
            if (camera.position() != Position.START && camera.position() != Position.END) return true;
            List<Hit> related = pairs.get(pairId(camera));
            boolean hasOther = related.stream().anyMatch(other -> other.camera().position() != camera.position());
            // If both endpoints occur on the route, require the official start→end order for this pass.
            // An orphan is still an official point, not evidence of traversing the entire section.
            return !hasOther || related.stream().anyMatch(other -> other.camera().position() != camera.position()
                    && (camera.position() == Position.START ? other.fromStartMeters() > hit.fromStartMeters() + 10
                    : other.fromStartMeters() < hit.fromStartMeters() - 10));
        }).collect(java.util.stream.Collectors.toList());
    }
    static String pairId(Camera camera) {
        if(camera.source().startsWith("aegis:"))return camera.id().endsWith("-end")?camera.id().substring(0,camera.id().length()-4):camera.id();
        int split=camera.id().lastIndexOf(':');return split<0?camera.id():camera.id().substring(0,split);
    }

    public static List<Camera> parse(Source source, byte[] raw) throws IOException {
        if (source.key.equals("npa")) return CameraData.csv(raw);
        if (raw.length > CameraData.MAX_BYTES) throw new IOException("Oversized source");
        String text = Charset.forName(source.encoding).newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
        // Reviewed 2026-11-08 official download ends with an unterminated final record (79).
        // Quarantine that record only for this exact immutable payload; unknown truncation is rejected.
        if (source.key.equals("taichung-tech") && CameraData.hash(raw).equals("f0c22ce132a93336967de2ff80d28bed30ebc947d342439dd43a17e08177a4e8"))
            text = text.substring(0, text.lastIndexOf('\n', text.stripTrailing().length() - 1) + 1);
        List<List<String>> rows = CameraData.parseCsv(text.replace("\ufeff", ""));
        if (rows.size() < 2) throw new IOException("Empty source");
        // KCG exports sometimes wrap the actual header as the first data row.
        int header = source.key.startsWith("kaohsiung") && rows.get(0).stream().anyMatch(s -> s.startsWith("Column")) ? 1 : 0;
        List<String> names = rows.get(header).stream().map(EnforcementData::clean).collect(java.util.stream.Collectors.toList());
        List<Camera> result = new ArrayList<>();
        for (List<String> values : rows.subList(header + 1, rows.size())) {
            if (values.stream().allMatch(String::isBlank)) continue;
            if (source.key.startsWith("kaohsiung") && values.subList(1, values.size()).stream().allMatch(String::isBlank)) continue;
            if (values.size() != names.size()) throw new IOException("Incomplete enforcement row");
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < names.size(); i++) row.put(names.get(i), clean(values.get(i)));
            try {
                if (source.key.equals("ntpc-section")) { ntpc(row, source, result); continue; }
                String address = required(row, "設置地點（路口或路段）", "設置地點(路口或路段)", "設置地點_路口或路段", "設置地點_範圍", "設置地點", "設置位置", "Address", "地點");
                String type = value(row, "科技執法種類");
                boolean section = source.key.endsWith("section") || type.contains("區間");
                // The dedicated interval source supplies reviewed coordinates, without duplicate records from the general table.
                if (source.key.equals("taichung-tech") && section) continue;
                String lat = value(row, "座標緯度", "座標緯(N)度", "座標緯N度", "緯度", "Latitude");
                String lon = value(row, "座標經度", "座標經(E)度", "座標經E度", "經度", "Longitude");
                if (source.key.equals("kaohsiung-section") && header == 1) {
                    // Reviewed latest export: penultimate field is latitude, final field longitude; header is merged "座標".
                    lat = values.get(values.size() - 2); lon = values.get(values.size() - 1);
                }
                if (source.key.equals("taichung-tech")) {
                    // Dataset 170673 currently labels latitude as 經度 and longitude as 緯度.
                    if (number(lat) > 100 && number(lon) < 30) { String swap = lat; lat = lon; lon = swap; }
                }
                Point point = CameraData.point(lat, lon);
                String direction = value(row, "拍攝方向", "測照行向", "direct");
                if (direction.isEmpty() && section) direction = address;
                String speed = value(row, "速限", "速限（km∕hr）", "limit");
                String items = value(row, "取締項目", "取締項目(以\"、\"分隔)");
                String length = value(row, "偵側長度", "偵測長度（公尺）");
                String detail = join(type, items, speed.isBlank() ? "" : "速限：" + speed,
                        length.isBlank() ? "" : "公告長度：" + length, value(row, "備註", "備考"));
                // Complex or vehicle-specific limits remain verbatim, never reduced to a misleading single number.
                int limit = simpleLimit(speed);
                String fullAddress = address.startsWith(source.city) ? address : source.city + address;
                String id = identity(source.key, point, fullAddress, direction, detail);
                result.add(new Camera(id, point, fullAddress, direction, limit, section ? Kind.SECTION : Kind.TECHNOLOGY,
                        section ? Position.REFERENCE : Position.POINT, detail, Integer.toString(source.dataset)));
            } catch (IllegalArgumentException error) { throw new IOException("Invalid enforcement row", error); }
        }
        // Exact duplicates collapse; distinct violation descriptions remain available.
        return checked(result, source.minimum);
    }

    private static void ntpc(Map<String, String> row, Source source, List<Camera> result) throws IOException {
        String[] slat = required(row, "start latitude").split("\\s+"), slon = required(row, "start longitude").split("\\s+");
        String[] elat = required(row, "end latitude").split("\\s+"), elon = required(row, "end longitude").split("\\s+");
        if (slat.length != slon.length || slat.length != elat.length || slat.length != elon.length)
            throw new IOException("Unpaired interval endpoints");
        String address = source.city + required(row, "location");
        String description = join(required(row, "item"), "速限：" + required(row, "limit"), "公告長度：" + required(row, "length"));
        for (int i = 0; i < slat.length; i++) {
            Point start = CameraData.point(slat[i], slon[i]), end = CameraData.point(elat[i], elon[i]);
            if (RouteMatcher.distance(start, end) < 10) throw new IOException("Collapsed interval endpoints");
            String pair = identity(source.key, start, address, end.toString(), description);
            // Endpoint order is official. A chord is not the enforcement geometry and is never drawn or used as a corridor.
            result.add(new Camera(pair + ":start", start, address, required(row, "direct"), simpleLimit(required(row, "limit")), Kind.SECTION, Position.START, description, "126156"));
            result.add(new Camera(pair + ":end", end, address, required(row, "direct"), simpleLimit(required(row, "limit")), Kind.SECTION, Position.END, description, "126156"));
        }
    }

    static List<Camera> checked(List<Camera> cameras, int minimum) throws IOException {
        LinkedHashMap<String, Camera> unique = new LinkedHashMap<>();
        for (Camera camera : cameras) unique.putIfAbsent(camera.id(), camera);
        if (unique.size() < minimum) throw new IOException("Incomplete enforcement source");
        return List.copyOf(unique.values());
    }
    static int simpleLimit(String raw) throws IOException {
        String speed = raw.strip().replaceAll("(?:公里|km/h|km/hr)$", "").strip();
        if (!speed.matches("[0-9]{1,3}")) return 0;
        int value = Integer.parseInt(speed);
        if (value > 130) throw new IOException("Invalid speed limit");
        return value;
    }
    private static double number(String value) { return Double.parseDouble(value); }
    private static String identity(String key, Point point, String address, String direction, String details) {
        return key + ":" + CameraData.hash((point + "\t" + address + "\t" + direction + "\t" + details).getBytes(java.nio.charset.StandardCharsets.UTF_8)).substring(0, 20);
    }
    private static String value(Map<String, String> row, String... names) {
        for (String name : names) if (row.containsKey(name)) return row.get(name);
        return "";
    }
    private static String required(Map<String, String> row, String... names) throws IOException {
        String value = value(row, names);
        if (value.isBlank()) throw new IOException("Required enforcement field missing");
        return value;
    }
    private static String clean(String value) { return value.strip().replaceAll("\\s+", " "); }
    private static String join(String... values) { return String.join(" · ", Arrays.stream(values).filter(v -> !v.isBlank()).collect(java.util.stream.Collectors.toList())); }
}
