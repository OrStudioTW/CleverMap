package tw.orstudio.clevermap;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.Test;
import static org.junit.Assert.*;

public class CodeDigestTest {
    @Test public void bufferedStreamMatchesIndependentShaAcrossBoundaries()throws Exception {
        CodeDigest digest=new CodeDigest();MessageDigest expected=MessageDigest.getInstance("SHA-256");
        for(int i=0;i<700;i++) {
            int opcode=i%0x301;
            digest.opcode(opcode);expected.update((opcode+"\0").getBytes(StandardCharsets.UTF_8));
            String token=i%7==0?"測速\u0000📷".repeat(900):"token-"+i;
            if(i%2==0)digest.token(token);else digest.token(token.getBytes(StandardCharsets.UTF_8));
            expected.update(token.getBytes(StandardCharsets.UTF_8));expected.update((byte)0);
        }
        assertEquals(HexFormat.of().formatHex(expected.digest()),digest.finish());
    }
    @Test public void reusedDigestDoesNotCarryPreviousMethodBytes()throws Exception {
        CodeDigest digest=new CodeDigest();digest.token("first method");digest.finish();
        digest.token("next method");
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest("next method\0".getBytes(StandardCharsets.UTF_8))),digest.finish());
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest()),digest.finish());
    }
}
