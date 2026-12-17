package us.samhc.vikingsremote;

import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;
import org.json.*;

/** Fixed loopback client for the native Fire TV PIN API; no ADB or input injection. */
public final class FireTV implements LocalServer.Gateway {
    private final SharedPreferences prefs;
    private final boolean themedHome;
    private final SSLSocketFactory tls;
    private volatile String observedCertificate="";
    private volatile String observedPublicKey="";
    private static final Set<String> KEYS=new HashSet<>(Arrays.asList("dpad_up","dpad_down","dpad_left","dpad_right","select","home","back","menu","sleep","power","volume_up","volume_down","mute","backspace"));
    private static final Set<String> APPS=new HashSet<>(Arrays.asList("com.stremio.one","app.smarttube.fdroid","io.github.jqssun.airplay","com.ionitech.airscreen","tv.dumbtv.home"));
    public FireTV(SharedPreferences prefs,boolean themedHome)throws Exception{
        this.prefs=prefs;this.themedHome=themedHome;SSLContext context=SSLContext.getInstance("TLS");
        context.init(null,new TrustManager[]{new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] chain,String type)throws CertificateException{throw new CertificateException("Not a server");}
            public void checkServerTrusted(X509Certificate[] chain,String type)throws CertificateException{
                try{if(chain.length==0)throw new CertificateException("Missing TV certificate");
                    String fingerprint=hex(MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded()));
                    String publicKey=hex(MessageDigest.getInstance("SHA-256").digest(chain[0].getPublicKey().getEncoded()));
                    String pinned=prefs.getString("tv_public_key","");
                    if((pinned.isEmpty()&&!prefs.getString("tv_token","").isEmpty())||(!pinned.isEmpty()&&!pinned.equals(publicKey))){
                        android.util.Log.w("VikingsRemote","Native TLS identity mismatch");
                        throw new CertificateException("TV identity changed; reset pairing on TV");
                    }
                    observedCertificate=fingerprint;observedPublicKey=publicKey;
                }catch(GeneralSecurityException e){throw new CertificateException(e);}
            }
        }},new SecureRandom());tls=context.getSocketFactory();
    }
    private static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.US,"%02x",b&255));return s.toString();}
    private boolean listening(int port){return listening(port,700);}
    private boolean listening(int port,int timeout){try(Socket s=new Socket()){s.connect(new InetSocketAddress("127.0.0.1",port),timeout);return true;}catch(IOException e){return false;}}
    public boolean reachable(){return listening(8080)||listening(8009);}
    public boolean paired(){return !prefs.getString("tv_token","").isEmpty();}
    private synchronized String request(String method,String path,JSONObject body,boolean auth)throws Exception{
        HttpsURLConnection connection=(HttpsURLConnection)new URL("https://127.0.0.1:8080"+path).openConnection();
        connection.setSSLSocketFactory(tls);
        // The local TV's self-signed certificate has a TV name, not 127.0.0.1.
        // Its exact certificate is pinned after successful on-screen PIN verification.
        connection.setHostnameVerifier((host,session)->host.equals("127.0.0.1"));
        connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(1500);connection.setReadTimeout(3500);
        connection.setRequestMethod(method);connection.setRequestProperty("Connection","close");connection.setRequestProperty("X-Api-Key","0987654321");connection.setRequestProperty("User-Agent","okhttp/4.10.0");connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
        if(auth)connection.setRequestProperty("X-Client-Token",prefs.getString("tv_token",""));
        try{
            if(method.equals("POST")){connection.setDoOutput(true);byte[] bytes=(body==null?"":body.toString()).getBytes("UTF-8");connection.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=connection.getOutputStream()){out.write(bytes);}}
            int status=connection.getResponseCode();
            if(status==401||status==403){if(auth)prefs.edit().remove("tv_token").apply();throw new LocalServer.Problem(auth?401:400,auth?"Pair this phone with the TV again":"The TV did not accept that code");}
            if(status<200||status>=300)throw new LocalServer.Problem(502,"The TV rejected this command ("+status+")");
            try(InputStream in=connection.getInputStream()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[1024];int n;
                while((n=in.read(bytes))!=-1){if(out.size()+n>65536)throw new IOException("TV response too large");out.write(bytes,0,n);}return out.toString("UTF-8");
            }
        }catch(Exception e){android.util.Log.w("VikingsRemote","Native request failed: "+e.getClass().getSimpleName());for(Throwable c=e.getCause();c!=null;c=c.getCause())android.util.Log.w("VikingsRemote","Cause: "+c.getClass().getSimpleName());throw e;}finally{connection.disconnect();}
    }
    private void wakeService(){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL("http://127.0.0.1:8009/apps/FireTVRemote").openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(700);c.setReadTimeout(700);c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(0);c.getOutputStream().close();c.getResponseCode();c.disconnect();
        }catch(IOException ignored){}
    }
    private void ensureService()throws Exception{
        if(listening(8080))return;
        wakeService();
        long until=System.nanoTime()+2500000000L;
        while(System.nanoTime()<until){
            if(listening(8080,100)){Thread.sleep(100);return;}
            Thread.sleep(100);
        }
        throw new IOException("Native service did not start");
    }
    public void startPairing()throws Exception{
        ensureService();
        request("POST","/v1/FireTV/pin/display",new JSONObject().put("friendlyName","Raven Remote"),false);
    }
    public boolean verifyPin(String body)throws Exception{
        String pin=new JSONObject(body).optString("pin","");if(!pin.matches("[0-9]{4}"))throw new LocalServer.Problem(400,"Enter the four digits shown on your TV");
        String text=request("POST","/v1/FireTV/pin/verify",new JSONObject().put("pin",pin),false);
        String token=new JSONObject(text).optString("description","");
        if(token.isEmpty()||token.length()>4096||token.equalsIgnoreCase("ok")||token.equalsIgnoreCase("failed")||!token.matches("[!-~]+"))return false;
        if(observedCertificate.isEmpty())throw new IOException("No TV certificate");
        prefs.edit().putString("tv_token",token).putString("tv_certificate",observedCertificate).putString("tv_public_key",observedPublicKey).apply();return true;
    }
    public String control(String route,String body)throws Exception{
        JSONObject input;
        try{input=new JSONObject(body);}catch(JSONException e){throw new LocalServer.Problem(400,"Invalid command");}
        String path;JSONObject payload=null;
        if(route.equals("/api/key")){
            String key=input.optString("key","");if(!KEYS.contains(key))throw new LocalServer.Problem(400,"Unknown button");path=key.equals("home")&&themedHome?"/v1/FireTV/app/tv.dumbtv.home":"/v1/FireTV?action="+key;
        }else if(route.equals("/api/media")){
            String action=input.optString("action","");if(!Arrays.asList("play","pause","scan").contains(action))throw new LocalServer.Problem(400,"Unknown playback button");path="/v1/media?action="+action;
            if(action.equals("scan")){String direction=input.optString("direction","");if(!Arrays.asList("forward","back").contains(direction))throw new LocalServer.Problem(400,"Unknown direction");payload=new JSONObject().put("direction",direction).put("keyAction",new JSONObject().put("keyActionType","keyDownUp"));}
        }else if(route.equals("/api/app")){
            String app=input.optString("app","");if(!APPS.contains(app))throw new LocalServer.Problem(400,"Unknown app shortcut");path="/v1/FireTV/app/"+app;
        }else if(route.equals("/api/text")){
            String text=input.optString("text","");if(text.length()>500)throw new LocalServer.Problem(400,"Send up to 500 characters");path="/v1/FireTV/keyboard";payload=new JSONObject().put("text",text);
        }else throw new LocalServer.Problem(404,"Unknown action");
        ensureService();
        request("POST",path,payload,true);return "{\"ok\":true}";
    }
}
