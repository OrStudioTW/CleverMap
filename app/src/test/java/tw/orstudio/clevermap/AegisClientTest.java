package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.util.*;

public class AegisClientTest {
    @Test public void requestUsesAnExplicitPrototypeIdWithoutDeviceOrLocationFields()throws Exception {
        Map<String,String> fields=new HashMap<>();
        for(String pair:AegisClient.body(6654,"0123456789abcdef","2026/11/10 12:00:00").split("&")) {
            String[] values=pair.split("=",2);fields.put(values[0],URLDecoder.decode(values[1],"UTF-8"));
        }
        assertEquals(Set.of("uv","pf","id","tm","kv","vf"),fields.keySet());
        assertEquals("0123456789abcdef",fields.get("id"));assertEquals("6654",fields.get("uv"));assertEquals(32,fields.get("vf").length());
        assertTrue(AegisClient.URL.endsWith("/OutpackWeb/GetRenewPCams2.php"));
    }
    @Test public void plainNoUpdateEnvelopeIsPreserved()throws Exception {assertEquals("{\"ret\":\"empty\"}",AegisClient.decode(" {\"ret\":\"empty\"}\n"));}
    @Test public void invalidEncryptedResponseFailsInsteadOfErasingData()throws Exception {
        for(String text:List.of("<html>blocked</html>","0123456789abcdefnot-base64!","short")) {
            try{AegisClient.decode(text);fail(text);}catch(IOException expected){}
        }
    }
}
