package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import static tw.orstudio.clevermap.RouteMatcher.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class EnforcementDataTest {
    private static final Path SNAPSHOT = Path.of("../data/enforcement/2026-11-08");
    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static List<Camera> data(String key, String file) throws Exception {
        return EnforcementData.parse(EnforcementData.source(key), Files.readAllBytes(SNAPSHOT.resolve(file)));
    }
    @Test public void everyShippedAdapterMatchesItsExactOfficialSnapshotAndCache() throws Exception {
        long tech = 0, section = 0;
        for (String line : Files.readAllLines(SNAPSHOT.resolve("selected.tsv"))) {
            String[] f = line.split("\t");
            List<Camera> parsed = data(f[0], f[1]);
            var cached = CameraData.decodeCache(Files.readAllBytes(Path.of("src/main/assets/enforcement/" + f[0] + ".bin")));
            assertEquals(f[0], parsed, cached.cameras());
            assertEquals(f[2], cached.sourceUrl());
            assertEquals(CameraData.hash(Files.readAllBytes(SNAPSHOT.resolve(f[1]))), cached.sourceHash());
            assertTrue(parsed.stream().allMatch(c -> !c.source().isBlank()));
            tech += parsed.stream().filter(c -> c.kind() == Kind.TECHNOLOGY).count();
            section += parsed.stream().filter(c -> c.kind() == Kind.SECTION).count();
        }
        assertEquals(540, tech); assertEquals(68, section);
    }
    @Test public void independentSwitchesControlEveryTypeIncludingMixedSource() throws Exception {
        var all = new ArrayList<>(data("taipei-tech", "135957-0.csv"));
        all.add(new Camera("speed", new Point(25,121), "speed", "", 50));
        for (int bits = 0; bits < 8; bits++) {
            boolean speed = (bits & 1) != 0, tech = (bits & 2) != 0, section = (bits & 4) != 0;
            var selected = EnforcementData.select(all, speed, tech, section);
            assertEquals(speed ? 1 : 0, selected.stream().filter(c -> c.kind() == Kind.SPEED).count());
            assertEquals(tech ? 93 : 0, selected.stream().filter(c -> c.kind() == Kind.TECHNOLOGY).count());
            assertEquals(section ? 2 : 0, selected.stream().filter(c -> c.kind() == Kind.SECTION).count());
        }
    }
    @Test public void realBig5PreservesViolationDescriptionsAndComplexSpeedLimits() throws Exception {
        var camera = data("keelung-section", "178159-1.csv").get(1);
        assertEquals(Kind.SECTION, camera.kind());
        assertEquals(Position.REFERENCE, camera.position());
        assertEquals(0, camera.limit());
        assertTrue(camera.description().contains("20噸以上大貨車"));
        assertTrue(camera.description().contains("50(其他車種)"));
    }
    @Test public void singleOfficialCoordinateNeverBecomesInventedEndpoints() throws Exception {
        var cameras = data("taichung-section", "172725-0.csv");
        assertEquals(3, cameras.size());
        assertTrue(cameras.stream().allMatch(c -> c.position() == Position.REFERENCE));
        assertEquals(new Point(24.202772,120.568183), cameras.get(0).point());
    }
    @Test public void taichungReviewedReversedColumnNamesAndTruncatedRecordAreHandledExplicitly() throws Exception {
        var cameras = data("taichung-tech", "170673-0.csv");
        assertEquals(75, cameras.size());
        assertEquals(new Point(24.111647,120.616023), cameras.get(0).point());
        assertFalse(cameras.stream().anyMatch(c -> c.address().contains("實踐橋")));
    }
    @Test(expected = IOException.class) public void unknownTruncatedSourceCannotSilentlyReplaceCache() throws Exception {
        byte[] raw = Files.readAllBytes(SNAPSHOT.resolve("170673-0.csv"));
        raw[100] ^= 1;
        EnforcementData.parse(EnforcementData.source("taichung-tech"),raw);
    }
    @Test public void ntpcMultipleEndpointPairsPreserveOfficialOrderWithoutDrawingChords() throws Exception {
        var cameras = data("ntpc-section", "126156-0.csv");
        assertEquals(50, cameras.size());
        assertEquals(Position.START,cameras.get(0).position());
        assertEquals(new Point(24.9569297,121.6236371),cameras.get(0).point());
        assertEquals(Position.END,cameras.get(1).position());
        assertEquals(new Point(24.9531792,121.5981891),cameras.get(1).point());
        assertTrue(cameras.get(0).description().contains("3946.7公尺"));
    }
    @Test(expected = IOException.class) public void mismatchedEndpointArraysAreRejected() throws Exception {
        String raw = new String(Files.readAllBytes(SNAPSHOT.resolve("126156-0.csv")), StandardCharsets.UTF_8);
        raw = raw.replace("24.9569297 24.953133", "24.9569297");
        EnforcementData.parse(EnforcementData.source("ntpc-section"), bytes(raw));
    }
    @Test public void intervalOrderFiltersReversePassButDoesNotInventFullCoverageForOrphans() {
        var start = new Camera("pair:start",new Point(23,120),"road","雙向",60,Kind.SECTION,Position.START,"official","126156");
        var end = new Camera("pair:end",new Point(23.01,120),"road","雙向",60,Kind.SECTION,Position.END,"official","126156");
        var cameras = List.of(start,end);
        assertEquals(2,EnforcementData.match(List.of(new Point(22.999,120),new Point(23.011,120)),cameras,30,true).size());
        assertTrue(EnforcementData.match(List.of(new Point(23.011,120),new Point(22.999,120)),cameras,30,true).isEmpty());
        assertEquals(1,EnforcementData.match(List.of(new Point(23.005,120),new Point(23.011,120)),cameras,30,true).size());
    }
    @Test public void latestKaohsiungWrappedHeaderAndBlankTrailerDoNotLoseRealLocations() throws Exception {
        assertEquals(31,data("kaohsiung-pedestrian","176555-3.csv").size());
        var section = data("kaohsiung-section","176559-1.csv");
        assertEquals(6,section.size());
        assertEquals(new Point(22.669723,120.343016),section.get(0).point());
    }
    @Test public void legacyV1CacheMigratesAsSpeedOnly() throws Exception {
        byte[] payload=bytes("legacy\t23.0\t120.0\t臺南市\t道路\t雙向\t60\n");
        var buffer=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(buffer)) {
            out.writeInt(0x434d4431);out.writeLong(123);out.writeUTF("original");out.writeUTF("https://data.gov.tw/dataset/7320");
            out.writeUTF("date");out.writeUTF(CameraData.hash(payload));out.writeInt(payload.length);out.write(payload);
        }
        var data=CameraData.decodeCache(buffer.toByteArray());
        assertEquals(Kind.SPEED,data.cameras().get(0).kind());
        assertEquals(data,CameraData.decodeCache(CameraData.encode(data)));
    }
    @Test(expected = IOException.class) public void changedSchemaCannotYieldEmptySuccessfulUpdate() throws Exception {
        EnforcementData.parse(EnforcementData.source("taipei-tech"),bytes("changed,header\n1,2\n"));
    }
    @Test public void npaMetadataDescriptionAllowsOfficialTrailingWhitespace() throws Exception {
        assertEquals("npa.csv",EnforcementData.distribution(List.of(
                new EnforcementData.Distribution("測速執法設置點 ","CSV ","npa.csv")),EnforcementData.source("npa")));
    }
    @Test public void selectsLatestOfficialAnnouncementInsteadOfResourceArrayOrder() throws Exception {
        var source=EnforcementData.source("kaohsiung-vehicle");
        assertEquals("fourth.csv",EnforcementData.distribution(List.of(
            new EnforcementData.Distribution("高雄市115年車種第3次公告","CSV","third.csv"),
            new EnforcementData.Distribution("高雄市115年車種第4次公告","CSV","fourth.csv"),
            new EnforcementData.Distribution("高雄市115年車種第1次公告","CSV","first.csv")),source));
    }
    @Test public void selectsNewestYearAndHalfYearWithoutCombiningHistoricalSnapshots() throws Exception {
        String prefix="南投縣政府警察局固定式區間平均速率執法設備設置地點";
        assertEquals("115.csv",EnforcementData.distribution(List.of(
            new EnforcementData.Distribution(prefix+"(114年下半年)","CSV","114.csv"),
            new EnforcementData.Distribution(prefix+"(115年上半年)","CSV","115.csv")),EnforcementData.source("nantou-section")));
    }
    @Test(expected = IOException.class) public void ambiguousSameAnnouncementCannotSilentlySelectAResource() throws Exception {
        EnforcementData.distribution(List.of(new EnforcementData.Distribution("測速執法設置點","CSV","a.csv"),
            new EnforcementData.Distribution("測速執法設置點 ","CSV","b.csv")),EnforcementData.source("npa"));
    }
    @Test public void npaExplicitTextClassificationAppliesToBundleCsvAndPreviouslyMisclassifiedV2Cache() throws Exception {
        var bundled=CameraData.tsv(Files.readAllBytes(Path.of("src/main/assets/cameras.tsv")));
        assertEquals(1811,bundled.stream().filter(c -> c.kind()==Kind.SPEED).count());
        assertEquals(30,bundled.stream().filter(c -> c.kind()==Kind.TECHNOLOGY).count());
        assertEquals(52,bundled.stream().filter(c -> c.kind()==Kind.SECTION).count());
        var section=bundled.stream().filter(c -> c.kind()==Kind.SECTION).findFirst().orElseThrow();
        assertEquals(Position.REFERENCE,section.position());
        assertFalse(EnforcementData.select(bundled,true,true,false).stream().anyMatch(c -> c.direction().contains("區間測速")));
        var old=new Camera(section.id(),section.point(),section.address(),section.direction(),section.limit());
        var migrated=CameraData.decodeCache(CameraData.encode(new CameraData.Dataset(123,"old","source","date",List.of(old))));
        assertEquals(Kind.SECTION,migrated.cameras().get(0).kind());
        String csv="CityName,RegionName,Address,Longitude,Latitude,direct,limit\n臺南市,龍崎區,市道182線,120.4,22.9,雙向(區間測速),50\n";
        assertEquals(Kind.SECTION,CameraData.csv(bytes(csv)).get(0).kind());
    }
}
