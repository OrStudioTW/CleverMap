package tw.orstudio.clevermap;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Explicit internal-endpoint prototype. No Android/account/location identifiers. */
final class AegisClient {
    static final String URL="http://www.ainvest.com.tw/OutpackWeb/GetRenewPCams2.php";
    // Public APK certificate-derived protocol value, not a user credential.
    private static final String KEY="fc4a58ab2e582cbd";
    static String body(int cursor,String client,String timestamp) {
        Map<String,String> values=new LinkedHashMap<>();values.put("uv",Integer.toString(cursor));values.put("pf","1");values.put("id",client);
        values.put("tm",timestamp);values.put("kv","1");values.put("vf",md5(KEY+client+timestamp+cursor));
        return values.entrySet().stream().map(e->escape(e.getKey())+"="+escape(e.getValue())).collect(java.util.stream.Collectors.joining("&"));
    }
    private static String escape(String text){try{return URLEncoder.encode(text,"UTF-8");}catch(UnsupportedEncodingException e){throw new AssertionError(e);}}
    private static String md5(String text) {
        try{byte[] bytes=MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static String decode(String response)throws IOException {
        String text=response.strip();if(text.startsWith("\ufeff"))text=text.substring(1);
        if(text.startsWith("{")||text.startsWith("["))return text;
        if(text.length()<17)throw new IOException("Incomplete provider response");
        try {
            Cipher cipher=Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(KEY.getBytes(StandardCharsets.UTF_8),"AES"),new IvParameterSpec(text.substring(0,16).getBytes(StandardCharsets.UTF_8)));
            return new String(cipher.doFinal(Base64.getMimeDecoder().decode(text.substring(16))),StandardCharsets.UTF_8);
        }catch(GeneralSecurityException|IllegalArgumentException error){throw new IOException("Provider response decoding failed",error);}
    }
    static AegisData.State update(AegisData.State state,String client)throws IOException {
        var format=new SimpleDateFormat("yyyy/MM/dd HH:mm:ss",Locale.ROOT);format.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        byte[] request=body(state.cursor(),client,format.format(new Date())).getBytes(StandardCharsets.UTF_8);
        byte[] response=AegisTransport.post(request);
        return AegisData.apply(state,AegisData.json(decode(new String(response,StandardCharsets.UTF_8))),System.currentTimeMillis());
    }
}
