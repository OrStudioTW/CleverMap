package tw.orstudio.clevermap;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class AegisTransportTest {
    private byte[] exchange(String response,boolean fragmented)throws Exception {
        return exchange(response,fragmented,false);
    }
    private byte[] exchange(String response,boolean fragmented,boolean stall)throws Exception {
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())) {
            ExecutorService executor=Executors.newSingleThreadExecutor();
            Future<?> peer=executor.submit(()->{
                try(Socket socket=server.accept()) {
                    socket.setSoTimeout(3000);
                    BufferedReader reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.US_ASCII));
                    assertEquals("POST /OutpackWeb/GetRenewPCams2.php HTTP/1.1",reader.readLine());
                    int length=0;String line;boolean host=false;
                    while(!(line=reader.readLine()).isEmpty()) {
                        if(line.startsWith("Content-Length: "))length=Integer.parseInt(line.substring(16));
                        if(line.equals("Host: www.ainvest.com.tw"))host=true;
                    }
                    assertTrue(host);assertEquals(3,length);for(int i=0;i<length;i++)assertTrue(reader.read()>=0);
                    byte[] bytes=response.getBytes(StandardCharsets.US_ASCII);
                    if(fragmented){for(byte b:bytes){socket.getOutputStream().write(b);socket.getOutputStream().flush();Thread.sleep(1);}}
                    else socket.getOutputStream().write(bytes);
                    if(stall){socket.setSoTimeout(25000);try{assertEquals(-1,socket.getInputStream().read());}catch(SocketException disconnected){/* Windows reset is also a disconnect. */}return;}
                    try{socket.shutdownOutput();}catch(SocketException disconnected){/* Framed client may already have closed. */}
                    try{assertEquals("Transport must disconnect",-1,socket.getInputStream().read());}
                    catch(SocketException disconnected){/* Windows can report reset on close after framed body. */}
                }catch(Exception e){throw new RuntimeException(e);}
            });
            try {
                Socket client;
                try{client=new Socket(InetAddress.getLoopbackAddress(),server.getLocalPort());}
                catch(IOException setup){throw new IllegalStateException("Loopback setup failed",setup);}
                try{return AegisTransport.exchange(client,"x=y".getBytes(StandardCharsets.US_ASCII));}
                finally{assertTrue(client.isClosed());peer.get(5,TimeUnit.SECONDS);}
            }finally{executor.shutdownNow();}
        }
    }
    private void rejects(String response)throws Exception {
        try{byte[] result=exchange(response,false);fail("Accepted invalid response: "+response.substring(0,Math.min(response.length(),100))+" bytes="+result.length);}catch(IOException expected){}
    }
    @Test public void fragmentedLengthResponse()throws Exception {
        assertArrayEquals("hello".getBytes(StandardCharsets.US_ASCII),exchange("HTTP/1.1 200 OK\r\nContent-Length: 5\r\n\r\nhello",true));
    }
    @Test public void fragmentedChunksAndTrailers()throws Exception {
        assertEquals("hello",new String(exchange("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2;foo=bar\r\nhe\r\n3\r\nllo\r\n0\r\nX-Check: yes\r\n\r\n",true),StandardCharsets.US_ASCII));
    }
    @Test public void connectionDelimitedResponse()throws Exception {
        assertEquals("hello",new String(exchange("HTTP/1.0 200 OK\r\n\r\nhello",false),StandardCharsets.US_ASCII));
    }
    @Test public void truncationFails()throws Exception {
        rejects("HTTP/1.1 200 OK\r\nContent-Length: 6\r\n\r\nhello");
        rejects("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n6\r\nhello");
        rejects("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nhello\r\n");
        rejects("HTTP/1.1 200 OK\r\nContent-Length:");
    }
    @Test public void oversizeFails()throws Exception {
        rejects("HTTP/1.1 200 OK\r\nContent-Length: 8388609\r\n\r\n");
        rejects("HTTP/1.1 200 OK\r\nX-Large: "+"a".repeat(8200)+"\r\n\r\n");
    }
    // Also feed exact wire bytes: managed loopback networking can normalize HTTP chunk frames.
    private byte[] raw(String response)throws Exception {
        Socket socket=new Socket(){
            public InputStream getInputStream(){return new ByteArrayInputStream(response.getBytes(StandardCharsets.US_ASCII));}
            public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
            public void setSoTimeout(int timeout){}
        };
        try{return AegisTransport.exchange(socket,new byte[0]);}finally{assertTrue(socket.isClosed());}
    }
    @Test public void exactChunkFramesAreBoundedAndValidated()throws Exception {
        assertEquals("hello",new String(raw("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nhe\r\n3\r\nllo\r\n0\r\n\r\n"),StandardCharsets.US_ASCII));
        for(String wire:new String[]{"800001\r\n", "6\r\nhello", "1\r\naX\r\n0\r\n\r\n", "0\r\nContent-Length: 5\r\n\r\n", "Z\r\n"}) {
            try{raw("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n"+wire);fail(wire);}catch(IOException expected){}
        }
    }
    @Test public void aggregateAndConnectionDelimitedOversizeFails()throws Exception {
        String big="a".repeat(AegisData.MAX);
        for(String response:new String[]{"HTTP/1.0 200 OK\r\n\r\n"+big+"b",
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n800000\r\n"+big+"\r\n1\r\nb\r\n0\r\n\r\n"}) {
            try{raw(response);fail("Accepted oversized body");}catch(IOException expected){}
        }
    }
    @Test public void stalledResponseTimesOutAndDisconnects()throws Exception {
        long start=System.nanoTime();
        try{exchange("HTTP/1.1 200 OK\r\nContent-Length: 1\r\n\r\n",false,true);fail("Stalled response accepted");}
        catch(SocketTimeoutException expected){assertTrue(System.nanoTime()-start<24000000000L);}
    }
    @Test public void statusesAndRedirectsFail()throws Exception {
        for(int code:new int[]{100,204,301,302,404,500})rejects("HTTP/1.1 "+code+" Other\r\nLocation: http://elsewhere/\r\nContent-Length: 0\r\n\r\n");
    }
    @Test public void ambiguousAndMalformedFramingFails()throws Exception {
        for(String h:new String[]{"Content-Length: 1\r\nContent-Length: 1", "Content-Length: -1", "Content-Length: 1,1", "Transfer-Encoding: gzip", "Transfer-Encoding: chunked\r\nContent-Length: 1", "Content-Encoding: gzip", " Bad: folded"})
            rejects("HTTP/1.1 200 OK\r\n"+h+"\r\n\r\n");
        rejects("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nZ\r\n");
        rejects("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n1\r\naX\r\n0\r\n\r\n");
    }
}
