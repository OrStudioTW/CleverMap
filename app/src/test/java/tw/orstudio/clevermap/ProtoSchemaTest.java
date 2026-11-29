package tw.orstudio.clevermap;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ProtoSchemaTest {
    private static String info(int... values){StringBuilder b=new StringBuilder();for(int v:values){while(v>=0xd800){b.append((char)(0xe000|(v&8191)));v>>>=13;}b.append((char)v);}return b.toString();}
    @Test public void namesOrderAndPresenceAreReadFromWireMetadata() {
        var fields=ProtoSchema.decode(info(1,2,0,1,1,11,2,0,0,0,1,0x1009,0,11,0x1004,10),new Object[]{"bits","content","renamedPriority"});
        assertEquals("hasbits:0",fields.get("bits").identity());assertEquals("wire:11:4",fields.get("renamedPriority").identity());assertEquals(10,fields.get("renamedPriority").presence());
    }
    @Test public void oneofAndClosedEnumMetadataDoNotShiftFollowingFields() {
        var fields=ProtoSchema.decode(info(1,3,1,1,1,9,3,0,0,0,1,60,0,2,0x180c,0,9,0x1004,3),new Object[]{"value","case","bits",Object.class,"enumField",new Object(),"priority"});
        assertEquals("wire:9:4",fields.get("priority").identity());assertEquals(3,fields.get("priority").presence());
    }
    @Test public void emptyMessageNeedsNoFieldMetadata(){assertTrue(ProtoSchema.decode(info(0,0),new Object[]{}).isEmpty());}
    @Test(expected=IllegalArgumentException.class)public void trailingObjectIsRejected(){ProtoSchema.decode(info(1,1,0,0,1,1,1,0,0,0,1,4),new Object[]{"a","unexpected"});}
    @Test public void largeFieldNumberUsesUtf16Varints(){assertEquals("wire:100000:4",ProtoSchema.decode(info(0,1,0,0,100000,100000,1,0,0,0,100000,4),new Object[]{"field"}).get("field").identity());}
}
