package tw.orstudio.clevermap;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Module-owned HTTP for this single legacy provider; never changes host network policy. */
final class AegisTransport {
    private static final String HOST="www.ainvest.com.tw";
    private static final String PATH="/OutpackWeb/GetRenewPCams2.php";
    static byte[] post(byte[] request)throws IOException {
        try(Socket socket=new Socket()) {
            socket.connect(new InetSocketAddress(HOST,80),15000);
            return exchange(socket,request);
        }
    }
    // Connected-socket seam for loopback tests. No configurable production endpoint.
    static byte[] exchange(Socket socket,byte[] request)throws IOException {
        try(Socket owned=socket) {
            if(request.length>4096)throw new IOException("Oversized provider request");
            String headers="POST "+PATH+" HTTP/1.1\r\nHost: "+HOST+"\r\n"
                    +"Content-Type: application/x-www-form-urlencoded; charset=UTF-8\r\n"
                    +"User-Agent: CleverMap/0.7.5-prototype\r\nAccept-Encoding: identity\r\n"
                    +"Connection: close\r\nContent-Length: "+request.length+"\r\n\r\n";
            OutputStream out=owned.getOutputStream();out.write(headers.getBytes(StandardCharsets.US_ASCII));out.write(request);out.flush();
            return new Response(owned).read();
        }
    }
    private static final class Response {
        final Socket socket;
        final InputStream in;
        final long deadline=System.nanoTime()+20000000000L;
        int metadata=65536;
        Response(Socket socket)throws IOException {this.socket=socket;in=new BufferedInputStream(socket.getInputStream());}
        void timeout()throws IOException {
            long remaining=deadline-System.nanoTime();
            if(remaining<=0)throw new SocketTimeoutException("Provider response deadline");
            socket.setSoTimeout((int)Math.max(1,remaining/1000000));
        }
        int next()throws IOException {timeout();return in.read();}
        String line()throws IOException {
            StringBuilder text=new StringBuilder();
            while(true) {
                if(--metadata<0||text.length()>8192)throw new IOException("Oversized provider headers/framing");
                int b=next();if(b<0)throw new EOFException("Truncated provider headers/framing");
                if(b=='\r') {if(--metadata<0||next()!='\n')throw new IOException("Invalid provider line ending");return text.toString();}
                if(b<32||b>126)throw new IOException("Invalid provider header character");text.append((char)b);
            }
        }
        Map<String,String> headers()throws IOException {
            Map<String,String> values=new HashMap<>();
            for(int i=0;i<=100;i++) {
                String line=line();if(line.isEmpty())return values;
                int colon=line.indexOf(':');
                if(i==100||colon<=0||!line.substring(0,colon).matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+"))throw new IOException("Invalid provider headers");
                String key=line.substring(0,colon).toLowerCase(Locale.ROOT),value=line.substring(colon+1).trim();
                if(values.put(key,value)!=null)throw new IOException("Duplicate provider header");
            }
            throw new IOException("Too many provider headers");
        }
        int size(String text,int radix)throws IOException {
            if(!text.matches(radix==16?"[0-9a-fA-F]{1,8}":"[0-9]{1,10}"))throw new IOException("Invalid provider body length");
            try {long size=Long.parseLong(text,radix);if(size>AegisData.MAX)throw new IOException("Oversized provider response");return (int)size;}
            catch(NumberFormatException e){throw new IOException("Invalid provider body length",e);}
        }
        void copy(ByteArrayOutputStream body,int count)throws IOException {
            if(count>AegisData.MAX-body.size())throw new IOException("Oversized provider response");
            byte[] buffer=new byte[8192];
            while(count>0){timeout();int n=in.read(buffer,0,Math.min(count,buffer.length));if(n<0)throw new EOFException("Truncated provider body");body.write(buffer,0,n);count-=n;}
        }
        byte[] read()throws IOException {
            String status=line();
            if(!status.matches("HTTP/1\\.[01] 200(?: .*)?"))throw new IOException("Provider HTTP update failed");
            Map<String,String> h=headers();
            if(h.containsKey("content-encoding")&&!h.get("content-encoding").equalsIgnoreCase("identity"))throw new IOException("Unsupported provider encoding");
            String transfer=h.get("transfer-encoding"),length=h.get("content-length");
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            if(transfer!=null) {
                if(length!=null||!transfer.equalsIgnoreCase("chunked"))throw new IOException("Ambiguous provider framing");
                while(true) {
                    String chunk=line();int semi=chunk.indexOf(';');int count=size(semi<0?chunk:chunk.substring(0,semi),16);
                    if(count==0) {
                        Map<String,String> trailers=headers();
                        if(trailers.containsKey("content-length")||trailers.containsKey("transfer-encoding"))throw new IOException("Invalid provider trailers");
                        break;
                    }
                    copy(body,count);if(!line().isEmpty())throw new IOException("Invalid provider chunk ending");
                }
            } else if(length!=null)copy(body,size(length,10));
            else {
                byte[] buffer=new byte[8192];int n;
                while(true){timeout();n=in.read(buffer);if(n<0)break;if(n>AegisData.MAX-body.size())throw new IOException("Oversized provider response");body.write(buffer,0,n);}
            }
            return body.toByteArray();
        }
    }
}
