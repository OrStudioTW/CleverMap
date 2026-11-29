package tw.orstudio.clevermap;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.zip.ZipFile;

/** Independently committed primary/audit sources. Route, location and account data never enter requests. */
final class CameraRepository {
    private final Settings settings;
    private final ModuleEntry module;
    private final File files;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> new Thread(r, "CleverMap data"));
    private final ExecutorService primaryWorker = Executors.newSingleThreadExecutor(r -> new Thread(r, "CleverMap provider"));
    private volatile Map<String, CameraData.Dataset> datasets = Map.of();
    private volatile List<RouteMatcher.Camera> cameras = List.of();
    private volatile AegisData.State aegis;
    private volatile List<RouteMatcher.Camera> aegisCameras=List.of();
    private volatile List<IntervalData.Zone> intervals=List.of();
    private RoadAreas.Graph roadGraph=RoadAreas.Graph.EMPTY;
    private volatile RoadHeightModel roadHeight=RoadHeightModel.EMPTY;
    private volatile RoadAreas.Catalog roadAreas=RoadAreas.Catalog.EMPTY;
    private volatile VehicleProfiles.Catalog vehicleProfiles=VehicleProfiles.Catalog.EMPTY;
    private volatile AegisAudit.Result audit=new AegisAudit.Result(0,0);
    private volatile boolean aegisFailed;
    private volatile Set<String> failed = Set.of();
    private volatile boolean updating, primaryUpdating, loaded;
    private volatile Runnable listener = () -> {};
    private long lastAutomatic = -60000;

    CameraRepository(Context context, Settings settings, ModuleEntry module) {
        this.settings = settings; this.module = module; files = context.getFilesDir();
        worker.execute(this::load);
    }
    void setListener(Runnable listener) { this.listener = listener; }
    List<RouteMatcher.Camera> cameras() { return settings.aegisPrimary()&&!aegisCameras.isEmpty()?aegisCameras:cameras; }
    List<IntervalData.Zone> intervals(){return settings.aegisPrimary()?intervals:List.of();}
    RoadAreas.Catalog roadAreas(List<RouteMatcher.Camera> data){RoadAreas.Catalog value=roadAreas;return value.owner==data?value:RoadAreas.Catalog.EMPTY;}
    VehicleProfiles.Catalog vehicleProfiles(){return vehicleProfiles;}
    RoadHeightModel roadHeight(){return roadHeight;}
    AegisData.Entry heightCameraSource(RouteMatcher.Hit hit) {
        var state=aegis;
        if(state==null||hit==null||!hit.camera().id().startsWith("aegis-"))return null;
        return state.rows().get(hit.camera().id().substring("aegis-".length()));
    }
    boolean ready() { return loaded && !cameras().isEmpty(); }
    String diagnostic(DebugFeature feature){return feature==DebugFeature.AEGIS
            ?"aegis loaded="+loaded+" enabled="+settings.aegisPrimary()+" updating="+primaryUpdating+" failed="+aegisFailed+" cursor="+(aegis==null?-1:aegis.cursor())+" mapped="+aegisCameras.size()
            :"official loaded="+loaded+" updating="+updating+" sources="+datasets.size()+" failed="+failed.size()+" cameras="+cameras.size();}
    private AtomicFile cache(EnforcementData.Source source) {
        return new AtomicFile(new File(files, source.key().equals("npa") ? "clevermap-public-cameras-v1.bin"
                : "clevermap-enforcement-" + source.key() + "-v2.bin"));
    }

    synchronized void onMapsOpened() {
        long now = SystemClock.elapsedRealtime();
        if (settings.autoUpdate() && now - lastAutomatic >= 60000) { lastAutomatic = now; beginUpdate(false); }
    }
    synchronized void update() {beginUpdate(true);}
    private synchronized void beginUpdate(boolean manual) {
        module.debug(DebugFeature.OFFICIAL_DATA,()->"update requested manual="+manual+" alreadyUpdating="+updating);
        if (updating) { if(manual)requestPrimary(true); return; }
        updating = true; changed(); worker.execute(() -> download(manual));
    }
    private synchronized boolean requestPrimary(boolean manual) {
        module.debug(DebugFeature.AEGIS,()->"request manual="+manual+" loaded="+loaded+" updating="+primaryUpdating+" selected="+settings.aegisPrimary());
        if(!loaded || primaryUpdating || !settings.aegisPrimary() || aegis==null || !primaryWindow(manual?60000:3600000))return false;
        primaryUpdating=true;changed();
        primaryWorker.execute(()->{
            try{updatePrimary(manual);}
            finally{try{refreshAudit();}finally{primaryUpdating=false;changed();}}
        });
        return true;
    }
    private void load() {
        Map<String, CameraData.Dataset> values = new LinkedHashMap<>();
        Set<String> missing = new LinkedHashSet<>();
        try (ZipFile apk = new ZipFile(module.getModuleApplicationInfo().sourceDir)) {
            for (EnforcementData.Source source : EnforcementData.SOURCES) {
                CameraData.Dataset value = null;
                try (InputStream in = apk.getInputStream(apk.getEntry(source.key().equals("npa")
                        ? "assets/cameras.tsv" : "assets/enforcement/" + source.key() + ".bin"))) {
                    byte[] raw = CameraData.readBounded(in);
                    value = source.key().equals("npa") ? new CameraData.Dataset(0, "bundled-2026-11-08",
                            "https://data.gov.tw/dataset/7320", "2026-11-08", CameraData.tsv(raw)) : CameraData.decodeCache(raw);
                } catch (Exception error) { module.report(DebugFeature.OFFICIAL_DATA,"Bundled public enforcement data unavailable", error); }
                try (InputStream in = cache(source).openRead()) { value = CameraData.decodeCache(CameraData.readBounded(in)); }
                catch (FileNotFoundException ignored) { /* Bundled snapshot on first use. */ }
                catch (Exception error) { module.report(DebugFeature.OFFICIAL_DATA,"Public enforcement cache invalid; using bundled source", error); }
                if (value != null) values.put(source.key(), value); else missing.add(source.key());
                final CameraData.Dataset loadedSource=value;
                module.debug(DebugFeature.OFFICIAL_DATA,()->"loaded source="+source.key()+" rows="+(loadedSource==null?0:loadedSource.cameras().size()));
            }
            try(InputStream in=apk.getInputStream(apk.getEntry("assets/road-context-roads.bin"))) {
                roadGraph=RoadAreas.graph(in);
            }catch(Exception error){module.report(DebugFeature.ROAD_AREAS,"Optional road context data unavailable; candidates retained",error);}
            try(InputStream in=apk.getInputStream(apk.getEntry("assets/road-height-model.dat"))) {
                roadHeight=RoadHeightModel.read(in);
            }catch(Exception error){module.report(DebugFeature.LOCATION,"Optional height geometry unavailable; reminders retained",error);}
            try(InputStream in=apk.getInputStream(apk.getEntry("assets/aegis-catalog.bin"))) {
                AegisData.State state=AegisData.decode(AegisData.bounded(in));
                try(InputStream cached=aegisCache().openRead()) {
                    AegisData.State stored=AegisData.decode(AegisData.bounded(cached));
                    if(stored.base()==state.base() && stored.cursor()>=state.cursor())state=stored;
                }catch(FileNotFoundException ignored) { /* Use the packaged provider snapshot. */ }
                catch(IOException error){module.report(DebugFeature.AEGIS,"Provider cache invalid; retained bundled snapshot",error);}
                aegis=state;publishPrimary(state);
            }catch(Exception error){aegisFailed=true;module.report(DebugFeature.AEGIS,"Provider snapshot unavailable; retained official data",error);}
        } catch (Exception error) { module.report(DebugFeature.OFFICIAL_DATA,"Public enforcement assets unavailable", error); }
        publish(values);refreshAudit();failed = Set.copyOf(missing); loaded = true; changed();
    }
    private void publish(Map<String, CameraData.Dataset> values) {
        datasets = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        cameras = values.values().stream().flatMap(d -> d.cameras().stream()).collect(java.util.stream.Collectors.toList());
    }
    private AtomicFile aegisCache(){return new AtomicFile(new File(files,"clevermap-aegis-v1.bin"));}
    private void publishPrimary(AegisData.State state) {
        List<RouteMatcher.Camera> next=AegisData.cameras(state,true);
        RoadAreas.Catalog areas=RoadAreas.read(state,roadGraph,next);
        VehicleProfiles.Catalog profiles=VehicleProfiles.read(state,next);
        // The catalog is bound to this exact immutable camera list. Mixed publications return UNKNOWN.
        roadAreas=areas;vehicleProfiles=profiles;aegisCameras=next;intervals=IntervalData.read(state);
    }
    private boolean primaryWindow(long interval) {
        long last=settings.values.getLong("aegis_attempted_at",0),now=System.currentTimeMillis();
        return last>now||now-last>=interval;
    }
    private boolean updatePrimary(boolean manual) {
        if(!settings.aegisPrimary()||aegis==null||!primaryWindow(manual?60000:3600000))return false;
        // Persist before connecting so restarts/failures cannot create a request loop.
        settings.values.edit().putLong("aegis_attempted_at",System.currentTimeMillis()).apply();
        try {
            String client=settings.values.getString("aegis_prototype_client","");
            if(client.isEmpty()){client=UUID.randomUUID().toString().replace("-","").substring(0,16);settings.values.edit().putString("aegis_prototype_client",client).apply();}
            AegisData.State next=AegisClient.update(aegis,client);byte[] encoded=AegisData.encode(next);
            AegisData.State checked=AegisData.decode(encoded);AtomicFile file=aegisCache();FileOutputStream stream=null;
            try{stream=file.startWrite();stream.write(encoded);file.finishWrite(stream);}catch(IOException error){file.failWrite(stream);throw error;}
            boolean changed=aegis==null || aegis.base()!=checked.base() || aegis.cursor()!=checked.cursor();
            aegis=checked;if(changed)publishPrimary(checked);aegisFailed=false;
            module.debug(DebugFeature.AEGIS,()->"catalog checked cursor="+checked.cursor()+" mapped="+aegisCameras.size()+" changed="+changed);
        }catch(Exception error){aegisFailed=true;module.report(DebugFeature.AEGIS,"Provider update failed; retained last valid catalog",error);}
        return true;
    }
    private synchronized void refreshAudit(){audit=AegisAudit.inspect(aegisCameras,cameras);}
    private void download(boolean manual) {
        boolean primaryAttempted=requestPrimary(manual);
        Map<String, CameraData.Dataset> next = new LinkedHashMap<>(datasets);
        Set<String> errors = new LinkedHashSet<>();
        Map<Integer, JSONObject> metadata = new HashMap<>();
        for (EnforcementData.Source source : EnforcementData.SOURCES) {
            try {
                JSONObject result = metadata.get(source.dataset());
                if (result == null) {
                    JSONObject document = new JSONObject(new String(fetch(new URL("https://data.gov.tw/api/v2/rest/dataset/" + source.dataset()), "data.gov.tw"), StandardCharsets.UTF_8));
                    result = document.getJSONObject("result");
                    if (!document.getBoolean("success") || result.getInt("datasetId") != source.dataset()) throw new IOException("Unexpected dataset");
                    metadata.put(source.dataset(), result);
                }
                URL url = new URL(distribution(result.getJSONArray("distribution"), source));
                byte[] raw = fetch(url, source.host());
                List<RouteMatcher.Camera> records = EnforcementData.parse(source, raw);
                CameraData.Dataset old = next.get(source.key());
                if (records.size() < source.minimum() || (old != null && records.size() < old.cameras().size() / 2))
                    throw new IOException("Suspiciously incomplete enforcement source");
                CameraData.Dataset value = new CameraData.Dataset(System.currentTimeMillis(), CameraData.hash(raw), url.toString(), result.optString("modifiedDate"), records);
                byte[] encoded = CameraData.encode(value);
                if (!CameraData.decodeCache(encoded).cameras().equals(records)) throw new IOException("Source cache mismatch");
                AtomicFile destination = cache(source);
                FileOutputStream stream = null;
                try { stream = destination.startWrite(); stream.write(encoded); destination.finishWrite(stream); }
                catch (Exception error) { destination.failWrite(stream); throw error; }
                next.put(source.key(), value);
                module.debug(DebugFeature.OFFICIAL_DATA,()->"updated source="+source.key()+" bytes="+raw.length+" rows="+records.size()+" cached=true");
            } catch (Exception error) { errors.add(source.key()); module.report(DebugFeature.OFFICIAL_DATA,"Official enforcement source update failed; retained previous source", error); }
        }
        publish(next);refreshAudit();
        String fingerprint=CameraData.hash((datasets.entrySet().stream().map(e->e.getKey()+":"+e.getValue().sourceHash())
                .sorted().collect(java.util.stream.Collectors.joining("\n"))+"/"+(aegis==null?-1:aegis.cursor())).getBytes(StandardCharsets.UTF_8));
        if(settings.aegisPrimary() && AegisAudit.mayRefresh(audit.missing()>0,primaryAttempted,primaryWindow(60000),
                fingerprint,settings.values.getString("aegis_gap_attempt",""))) {
            if(requestPrimary(true))settings.values.edit().putString("aegis_gap_attempt",fingerprint).apply();
        }
        failed = Set.copyOf(errors); updating = false; changed();
    }
    static String distribution(JSONArray items, EnforcementData.Source source) throws Exception {
        List<EnforcementData.Distribution> values = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            values.add(new EnforcementData.Distribution(item.optString("resourceDescription"),
                    item.optString("resourceFormat"), item.getString("resourceDownloadUrl")));
        }
        return EnforcementData.distribution(values, source);
    }
    private static byte[] fetch(URL url, String expectedHost) throws IOException {
        if (!url.getProtocol().equals("https") || url.getUserInfo() != null || url.getPort() != -1 || !url.getHost().equals(expectedHost))
            throw new IOException("Unexpected public data origin");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false); connection.setConnectTimeout(15000); connection.setReadTimeout(20000);
        connection.setUseCaches(false); connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; CleverMap/0.3 public enforcement updater)");
        connection.setRequestProperty("Cookie", "");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Public source HTTP failure");
            if (connection.getContentLengthLong() > CameraData.MAX_BYTES) throw new IOException("Oversized data");
            try (InputStream stream = connection.getInputStream()) { return CameraData.readBounded(stream); }
        } finally { connection.disconnect(); }
    }
    record StatusRow(String key,String group,String title,String summary) {}
    List<StatusRow> statusRows() {
        List<StatusRow> rows=new ArrayList<>();
        String overview=settings.text(R.string.data_source);
        status(rows,"active",overview,R.string.source_active,settings.text(settings.aegisPrimary()&&!aegisCameras.isEmpty()?R.string.aegis_active:R.string.official_active));
        List<RouteMatcher.Camera> value = settings.selected(cameras());
        long speed = value.stream().filter(c -> c.kind() == RouteMatcher.Kind.SPEED).count();
        long tech = value.stream().filter(c -> c.kind() == RouteMatcher.Kind.TECHNOLOGY).count();
        long section = value.stream().filter(c -> c.kind() == RouteMatcher.Kind.SECTION).count();
        status(rows,"speed",overview,R.string.setting_speed,settings.text(R.string.source_records,speed));
        status(rows,"technology",overview,R.string.setting_technology,settings.text(R.string.source_records,tech));
        status(rows,"section",overview,R.string.setting_section,settings.text(R.string.source_records,section));
        status(rows,"loaded",overview,R.string.source_loaded,settings.text(R.string.source_loaded_count,datasets.size(),EnforcementData.SOURCES.size()));
        status(rows,"official",overview,R.string.source_official_status,settings.text(!loaded?R.string.data_loading:updating?R.string.update_running:failed.isEmpty()?R.string.source_ready:R.string.source_retained));
        String provider=settings.text(R.string.aegis_source);
        AegisData.State primary=aegis;
        status(rows,"aegis.status",provider,R.string.update_status,settings.text(primaryUpdating?R.string.aegis_updating:aegisFailed?R.string.aegis_failed:primary==null?R.string.data_loading:R.string.source_ready));
        status(rows,"aegis.version",provider,R.string.source_version,primary==null?settings.text(R.string.limit_unknown):Integer.toString(primary.cursor()));
        status(rows,"aegis.count",provider,R.string.source_mapped,settings.text(R.string.source_records,aegisCameras.size()));
        status(rows,"aegis.checked",provider,R.string.source_checked,primary==null?settings.text(R.string.limit_unknown):checkedTime(primary.checkedAt()));
        status(rows,"audit.missing",provider,R.string.source_audit_missing,settings.text(R.string.source_audit_count,audit.missing()));
        status(rows,"audit.conflicts",provider,R.string.source_audit_conflicts,settings.text(R.string.source_audit_count,audit.limitConflicts()));
        for (EnforcementData.Source source : EnforcementData.SOURCES) {
            CameraData.Dataset data = datasets.get(source.key());
            int kind=source.key().equals("npa")?R.string.setting_speed:source.key().endsWith("section")?R.string.setting_section:switch(source.key()) {
                case "kaohsiung-pedestrian"->R.string.source_pedestrian;
                case "kaohsiung-parking"->R.string.source_parking;
                case "kaohsiung-vehicle"->R.string.source_vehicle;
                default->R.string.setting_technology;
            };
            String group=(source.city().isEmpty()?settings.text(R.string.source_npa):source.city())+" · "+settings.text(kind);
            status(rows,source.key()+".status",group,R.string.update_status,settings.text(!loaded?R.string.data_loading:failed.contains(source.key())?(data==null?R.string.source_missing:R.string.source_retained):updating?R.string.update_running:data==null?R.string.source_missing:R.string.source_ready));
            status(rows,source.key()+".count",group,R.string.source_count,data==null?settings.text(R.string.limit_unknown):settings.text(R.string.source_records,data.cameras().size()));
            status(rows,source.key()+".checked",group,R.string.source_checked,data==null?settings.text(R.string.limit_unknown):checkedTime(data.checkedAt()));
            status(rows,source.key()+".modified",group,R.string.source_modified,data==null||data.modified().isBlank()?settings.text(R.string.limit_unknown):data.modified());
            status(rows,source.key()+".origin",group,R.string.point_source,"data.gov.tw/"+source.dataset());
        }
        return rows;
    }
    private String checkedTime(long millis) {
        return millis==0?settings.text(R.string.source_bundled):DateFormat.getDateTimeInstance().format(new Date(millis));
    }
    private void status(List<StatusRow> rows,String key,String group,int title,String summary) {
        rows.add(new StatusRow(key,group,settings.text(title),summary));
    }
    private void changed() { main.post(() -> listener.run()); }
}
