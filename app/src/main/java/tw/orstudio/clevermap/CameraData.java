package tw.orstudio.clevermap;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Public camera data only. A malformed replacement never becomes the active dataset. */
public final class CameraData {
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    public record Dataset(long checkedAt, String sourceHash, String sourceUrl, String modified,
                          List<RouteMatcher.Camera> cameras) {}
    private static final String[] COLUMNS = {"CityName", "RegionName", "Address", "Longitude", "Latitude", "direct", "limit"};

    public static List<RouteMatcher.Camera> csv(byte[] raw) throws IOException {
        String text = decode(raw);
        List<List<String>> rows = parseCsv(text.startsWith("\ufeff") ? text.substring(1) : text);
        if (rows.isEmpty()) throw new IOException("Empty CSV");
        Map<String, Integer> headers = new HashMap<>();
        for (int i = 0; i < rows.get(0).size(); i++) headers.put(rows.get(0).get(i).strip(), i);
        for (String column : COLUMNS) if (!headers.containsKey(column)) throw new IOException("Missing CSV column");
        Map<String, RouteMatcher.Camera> cameras = new LinkedHashMap<>();
        for (List<String> row : rows.subList(1, rows.size())) {
            if (row.size() == 1 && row.get(0).isBlank()) continue;
            if (row.size() != rows.get(0).size()) throw new IOException("Incomplete CSV record");
            String lat = row.get(headers.get("Latitude")), lon = row.get(headers.get("Longitude"));
            if (lat.equals("緯度") && lon.equals("經度")) continue;
            try {
                RouteMatcher.Point point = point(lat, lon);
                String city = clean(row.get(headers.get("CityName")));
                String region = clean(row.get(headers.get("RegionName")));
                String address = clean(row.get(headers.get("Address")));
                if (address.startsWith(city)) address = address.substring(city.length());
                if (!region.isEmpty() && !address.startsWith(region)) address = region + address;
                if (city.isEmpty() || address.isEmpty()) throw new IOException("Missing address");
                String direction = clean(row.get(headers.get("direct")));
                String speed = row.get(headers.get("limit")).strip();
                int limit = speed.matches("[0-9]+") ? Integer.parseInt(speed) : 0;
                if (limit < 0 || limit > 130) throw new IOException("Invalid speed limit");
                String signature = point.latitude() + "\t" + point.longitude() + "\t" + city + address + "\t" + direction + "\t" + limit;
                String id = hash(signature.getBytes(StandardCharsets.UTF_8)).substring(0, 20);
                cameras.putIfAbsent(id, npaCamera(id, point, city + address, direction, limit));
            } catch (IllegalArgumentException error) { throw new IOException("Invalid CSV record", error); }
        }
        if (cameras.isEmpty()) throw new IOException("No camera records");
        return List.copyOf(cameras.values());
    }

    public static List<RouteMatcher.Camera> tsv(byte[] raw) throws IOException {
        List<RouteMatcher.Camera> cameras = new ArrayList<>();
        for (String line : decode(raw).split("\n")) {
            if (line.isBlank()) continue;
            String[] f = line.stripTrailing().split("\t", -1);
            if (f.length != 7 && f.length != 11) throw new IOException("Invalid TSV record");
            try {
                int limit = Integer.parseInt(f[6]);
                if (f[0].isBlank() || (f[3] + f[4]).isBlank() || limit < 0 || limit > 130) throw new IOException("Invalid TSV value");
                cameras.add(f.length == 7 || f[10].equals("7320") ? npaCamera(f[0], point(f[1], f[2]), f[3] + f[4], f[5], limit)
                        : new RouteMatcher.Camera(f[0], point(f[1], f[2]), f[3] + f[4], f[5], limit,
                            RouteMatcher.Kind.valueOf(f[7]), RouteMatcher.Position.valueOf(f[8]), f[9], f[10]));
            } catch (IllegalArgumentException error) { throw new IOException("Invalid TSV value", error); }
        }
        if (cameras.isEmpty()) throw new IOException("Empty TSV");
        return List.copyOf(cameras);
    }

    private static RouteMatcher.Camera npaCamera(String id, RouteMatcher.Point point, String address, String direction, int limit) {
        String explicit = address + " " + direction;
        RouteMatcher.Kind kind = explicit.contains("區間測速") || explicit.contains("區間平均速率") ? RouteMatcher.Kind.SECTION
                : explicit.contains("科技執法") || explicit.contains("路口多功能") || explicit.contains("闖紅燈")
                ? RouteMatcher.Kind.TECHNOLOGY : RouteMatcher.Kind.SPEED;
        return new RouteMatcher.Camera(id, point, address, direction, limit, kind,
                kind == RouteMatcher.Kind.SECTION ? RouteMatcher.Position.REFERENCE : RouteMatcher.Position.POINT,
                kind == RouteMatcher.Kind.SPEED || limit == 0 ? "" : "公告速限：" + limit, "7320");
    }

    public static byte[] encode(Dataset dataset) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeInt(0x434d4432);
            out.writeLong(dataset.checkedAt);
            out.writeUTF(dataset.sourceHash);
            out.writeUTF(dataset.sourceUrl);
            out.writeUTF(dataset.modified);
            StringBuilder text = new StringBuilder();
            for (RouteMatcher.Camera camera : dataset.cameras) text.append(camera.id()).append('\t')
                    .append(camera.point().latitude()).append('\t').append(camera.point().longitude()).append('\t')
                    .append("").append('\t').append(clean(camera.address())).append('\t')
                    .append(clean(camera.direction())).append('\t').append(camera.limit()).append('\t')
                    .append(camera.kind()).append('\t').append(camera.position()).append('\t')
                    .append(clean(camera.description())).append('\t').append(clean(camera.source())).append('\n');
            byte[] payload = text.toString().getBytes(StandardCharsets.UTF_8);
            out.writeUTF(hash(payload));
            out.writeInt(payload.length);
            out.write(payload);
        }
        return buffer.toByteArray();
    }

    public static Dataset decodeCache(byte[] raw) throws IOException {
        if (raw.length > MAX_BYTES) throw new IOException("Oversized cache");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
            int magic = in.readInt();
            if (magic != 0x434d4431 && magic != 0x434d4432) throw new IOException("Unsupported cache");
            long time = in.readLong();
            String sourceHash = in.readUTF(), url = in.readUTF(), modified = in.readUTF(), hash = in.readUTF();
            int length = in.readInt();
            if (length <= 0 || length > MAX_BYTES) throw new IOException("Invalid cache length");
            byte[] payload = new byte[length];
            in.readFully(payload);
            if (in.read() != -1 || !hash(payload).equals(hash)) throw new IOException("Damaged cache");
            return new Dataset(time, sourceHash, url, modified, tsv(payload));
        }
    }

    public static byte[] readBounded(InputStream stream) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int count;
        while ((count = stream.read(chunk)) != -1) {
            if (buffer.size() + count > MAX_BYTES) throw new IOException("Oversized response");
            buffer.write(chunk, 0, count);
        }
        return buffer.toByteArray();
    }

    public static String hash(byte[] raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw);
            StringBuilder result = new StringBuilder();
            for (byte value : digest) result.append(String.format(Locale.ROOT, "%02x", value & 255));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException error) { throw new AssertionError(error); }
    }

    private static String decode(byte[] raw) throws IOException {
        if (raw.length > MAX_BYTES) throw new IOException("Oversized data");
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
    }

    static RouteMatcher.Point point(String lat, String lon) throws IOException {
        RouteMatcher.Point point = new RouteMatcher.Point(Double.parseDouble(lat), Double.parseDouble(lon));
        if (point.latitude() < 20 || point.latitude() > 27 || point.longitude() < 117 || point.longitude() > 123)
            throw new IOException("Coordinate outside Taiwan bounds");
        return point;
    }

    private static String clean(String text) { return text.strip().replaceAll("\\s+", " "); }

    static List<List<String>> parseCsv(String text) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { field.append('"'); i++; }
                    else { quoted = false; closed = true; }
                } else field.append(c);
            } else if (c == ',' || c == '\n' || c == '\r') {
                row.add(field.toString()); field.setLength(0); closed = false;
                if (row.size() > 32) throw new IOException("Too many CSV fields");
                if (c != ',') {
                    rows.add(row); row = new ArrayList<>();
                    if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                }
            } else if (c == '"' && field.length() == 0 && !closed) quoted = true;
            else {
                if (closed || c == '"') throw new IOException("Malformed CSV quoting");
                field.append(c);
            }
        }
        if (quoted) throw new IOException("Truncated quoted CSV field");
        if (field.length() > 0 || !row.isEmpty() || closed) { row.add(field.toString()); rows.add(row); }
        return rows;
    }
}
