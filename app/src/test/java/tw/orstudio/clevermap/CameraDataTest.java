package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class CameraDataTest {
    private static final String HEADER = "CityName,RegionName,Address,Longitude,Latitude,direct,limit\r\n";
    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static String row(String address) { return "臺南市,北區," + address + ",120.2,23.0,南往北,60\r\n"; }

    @Test public void parsesBomQuotedCommasEscapedQuotesAndNewlines() throws Exception {
        var cameras = CameraData.csv(bytes("\ufeff" + HEADER + row("\"道路,第\"\"一\"\"段\n路口\"")));
        assertEquals(1, cameras.size());
        assertEquals("臺南市北區道路,第\"一\"段 路口", cameras.get(0).address());
        assertEquals(60, cameras.get(0).limit());
    }
    @Test public void removesDescriptionAndExactDuplicates() throws Exception {
        var result = CameraData.csv(bytes(HEADER + "縣市,區域,地址,經度,緯度,方向,速限\r\n" + row("道路") + row("道路")));
        assertEquals(1, result.size());
    }
    @Test public void identifiersStableAcrossCsvRowOrdering() throws Exception {
        var first = CameraData.csv(bytes(HEADER + row("道路一") + row("道路二")));
        var next = CameraData.csv(bytes(HEADER + row("道路二") + row("道路一")));
        assertEquals(first.get(0).id(), next.get(1).id());
    }
    @Test(expected = IOException.class) public void rejectsHtmlInsteadOfCsv() throws Exception {
        CameraData.csv(bytes("<html>Maintenance</html>"));
    }
    @Test(expected = IOException.class) public void rejectsTruncatedQuotedRecord() throws Exception {
        CameraData.csv(bytes(HEADER + row("\"unfinished")));
    }
    @Test(expected = IOException.class) public void rejectsInvalidRecordRatherThanSilentlyDroppingIt() throws Exception {
        CameraData.csv(bytes(HEADER + row("valid") + "bad,row\r\n"));
    }
    @Test(expected = IOException.class) public void rejectsNonFiniteCoordinates() throws Exception {
        CameraData.csv(bytes(HEADER + row("道路").replace("23.0", "NaN")));
    }
    @Test(expected = IOException.class) public void rejectsCoordinatesOutsideTaiwan() throws Exception {
        CameraData.csv(bytes(HEADER + row("道路").replace("120.2", "100.0")));
    }
    @Test(expected = IOException.class) public void rejectsInvalidUtf8() throws Exception {
        CameraData.csv(new byte[]{(byte) 0xc3, 0x28});
    }
    @Test public void cacheRoundTripPreservesAllPublicFields() throws Exception {
        var data = new CameraData.Dataset(1234, "source-hash", "https://data.gov.tw/dataset/7320", "2026-11-08",
                CameraData.csv(bytes(HEADER + row("道路"))));
        assertEquals(data, CameraData.decodeCache(CameraData.encode(data)));
    }
    @Test(expected = IOException.class) public void cacheCorruptionDoesNotProducePartialDataset() throws Exception {
        var data = new CameraData.Dataset(1234, "source-hash", "https://data.gov.tw/dataset/7320", "date",
                CameraData.csv(bytes(HEADER + row("道路"))));
        byte[] cache = CameraData.encode(data);
        cache[cache.length - 4] ^= 1;
        CameraData.decodeCache(cache);
    }
    @Test public void shippedSnapshotCanBeLoadedAndCached() throws Exception {
        var cameras = CameraData.tsv(Files.readAllBytes(Path.of("src/main/assets/cameras.tsv")));
        assertEquals(1893, cameras.size());
        var data = new CameraData.Dataset(0, "bundle", "https://data.gov.tw/dataset/7320", "2026-11-08", cameras);
        assertEquals(data, CameraData.decodeCache(CameraData.encode(data)));
    }
}
