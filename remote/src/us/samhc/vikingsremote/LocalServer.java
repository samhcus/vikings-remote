package us.samhc.vikingsremote;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Bounded, same-origin LAN HTTP server. No shell, proxy URLs or arbitrary file routes. */
public final class LocalServer implements Closeable {
    public interface Gateway {
        boolean reachable();
        boolean paired();
        void startPairing() throws Exception;
        boolean verifyPin(String body) throws Exception;
        String control(String route,String body) throws Exception;
        default String features(){return "{}";}
        default void preparePhoto()throws Exception{throw new Problem(404,"Photo backgrounds are unavailable");}
        default String photo(byte[] bytes)throws Exception{throw new Problem(404,"Photo backgrounds are unavailable");}
    }
    public static final class Problem extends Exception {
        public final int status; public Problem(int status,String message){super(message);this.status=status;}
    }
    private final Gateway tv;
    private final Sessions sessions;
    private final Map<String,byte[]> assets;
    private final ServerSocket server;
    private volatile boolean running=true;
    private volatile long generation=0;
    private final Object access=new Object();
    private final Semaphore photoSlot=new Semaphore(1);
    private final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor pool=new ThreadPoolExecutor(2,4,30,TimeUnit.SECONDS,new ArrayBlockingQueue<Runnable>(8));
    private long window=0;private int attempts=0;
    public LocalServer(int port,Gateway tv,Sessions sessions,Map<String,byte[]> assets) throws IOException {
        this.tv=tv;this.sessions=sessions;this.assets=assets;server=new ServerSocket();
        server.setReuseAddress(true);server.bind(new InetSocketAddress("0.0.0.0",port),8);
    }
    public int port(){return server.getLocalPort();}
    public void forgetAll(Runnable resetNative){synchronized(access){generation++;sessions.clear();resetNative.run();}}
    public void run(){
        while(running){try {final Socket s=server.accept();s.setSoTimeout(5000);sockets.add(s);final long acceptedGeneration=generation;
            try{pool.execute(()->handle(s,acceptedGeneration));}catch(RejectedExecutionException e){sockets.remove(s);s.close();}
        }catch(IOException e){if(!running)return;throw new UncheckedIOException(e);}}
    }
    private synchronized void pairingLimit() throws Problem {
        long now=System.currentTimeMillis();if(now-window>300000){window=now;attempts=0;}
        if(++attempts>10)throw new Problem(429,"Too many pairing attempts. Wait five minutes.");
    }
    private static String line(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();int c;
        while((c=in.read())!=-1){if(c=='\n')break;if(out.size()>=max)throw new IOException("Header too long");out.write(c);}
        if(c==-1 && out.size()==0)throw new EOFException();
        return new String(out.toByteArray(),StandardCharsets.US_ASCII).replaceAll("\\r$","");
    }
    private static String cookie(String value){
        if(value!=null)for(String pair:value.split(";")){String p=pair.trim();if(p.startsWith("vr_session="))return p.substring(11);}return null;
    }
    private void handle(Socket socket,long acceptedGeneration){
        Socket s=socket;boolean photoAcquired=false;
        try{
            InetAddress peer=s.getInetAddress();if(!peer.isSiteLocalAddress()&&!peer.isLoopbackAddress()){respond(s,403,"application/json","{\"error\":\"Home network only\"}",null);return;}
            InputStream in=s.getInputStream();String[] first=line(in,1024).split(" ");
            if(first.length!=3||!first[2].equals("HTTP/1.1"))throw new Problem(400,"Invalid request");
            Map<String,String> headers=new HashMap<>();int length=0;
            while(true){String h=line(in,2048);length+=h.length();if(length>8192)throw new Problem(431,"Headers too large");if(h.isEmpty())break;
                int colon=h.indexOf(':');if(colon<1)throw new Problem(400,"Invalid header");String k=h.substring(0,colon).toLowerCase(Locale.US);
                if(headers.put(k,h.substring(colon+1).trim())!=null)throw new Problem(400,"Duplicate header");}
            String host=headers.get("host");String expected=s.getLocalAddress().getHostAddress()+":"+port();
            if(!expected.equals(host))throw new Problem(403,"Open the address shown on your TV");
            if(headers.containsKey("transfer-encoding"))throw new Problem(400,"Unsupported request framing");
            String assetPath=first[1].split("\\?",2)[0];
            if(first[0].equals("GET")&&assets.containsKey(assetPath)){
                byte[] data=assets.get(assetPath);String type=assetPath.endsWith(".css")?"text/css":assetPath.endsWith(".js")?"text/javascript":assetPath.endsWith(".svg")?"image/svg+xml":assetPath.endsWith(".png")?"image/png":assetPath.endsWith(".webmanifest")?"application/manifest+json":"text/html";
                respond(s,200,type,data,null);return;
            }
            if(!first[0].equals("POST")||!first[1].startsWith("/api/"))throw new Problem(404,"Not found");
            if(!("http://"+host).equals(headers.get("origin")))throw new Problem(403,"Use this remote directly");
            boolean photo=first[1].equals("/api/background/photo");
            String contentType=headers.getOrDefault("content-type","").split(";")[0].trim();
            if(!contentType.equals(photo?"image/jpeg":"application/json"))throw new Problem(415,photo?"JPEG required":"JSON required");
            int n;try{n=Integer.parseInt(headers.getOrDefault("content-length","-1"));}catch(NumberFormatException e){throw new Problem(400,"Invalid length");}
            if(n<0||n>(photo?PhotoRules.MAX_BYTES:4096))throw new Problem(413,"Request too large");
            if(photo){
                // Authorize before allocating or waiting for a photo body. Recheck after it arrives.
                synchronized(access){authorizePhoto(acceptedGeneration,headers);if(!photoSlot.tryAcquire())throw new Problem(409,"A background upload is already in progress");photoAcquired=true;tv.preparePhoto();}
            }
            byte[] bytes=new byte[n];int pos=0;long deadline=System.nanoTime()+20000000000L;
            while(pos<n){
                if(photo){long remaining=deadline-System.nanoTime();if(remaining<=0)throw new Problem(408,"Photo upload timed out");s.setSoTimeout((int)Math.min(5000,Math.max(1,remaining/1000000)));}
                int count;try{count=in.read(bytes,pos,n-pos);}catch(SocketTimeoutException e){if(photo)throw new Problem(408,"Photo upload timed out");throw e;}if(count<0)throw new IOException("Truncated body");pos+=count;
            }
            if(photo){synchronized(access){authorizePhoto(acceptedGeneration,headers);respond(s,200,"application/json",tv.photo(bytes),null);}return;}
            String body=new String(bytes,StandardCharsets.UTF_8);String route=first[1];
            synchronized(access){
            if(!running||acceptedGeneration!=generation)throw new Problem(401,"Pairing was reset. Reload the remote.");String token=cookie(headers.get("cookie"));boolean valid=sessions.valid(token);
            if(route.equals("/api/status")){respond(s,200,"application/json","{\"paired\":"+(valid&&tv.paired())+",\"reachable\":"+tv.reachable()+(valid&&tv.paired()?",\"features\":"+tv.features():"")+"}",null);return;}
            if(route.equals("/api/pair/start")){pairingLimit();tv.startPairing();respond(s,200,"application/json","{\"ok\":true}",null);return;}
            if(route.equals("/api/pair/verify")){
                pairingLimit();if(!tv.verifyPin(body))throw new Problem(400,"That code was not accepted. Show a new code and try again.");
                String key=sessions.issue();respond(s,200,"application/json","{\"ok\":true}","vr_session="+key+"; Path=/; HttpOnly; SameSite=Strict; Max-Age=2592000");return;}
            if(!valid)throw new Problem(401,"Pair this phone with your TV first");
            if(route.equals("/api/forget")){sessions.forget(token);respond(s,200,"application/json","{\"ok\":true}","vr_session=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0");return;}
            if(!tv.paired())throw new Problem(401,"Pair this phone with your TV again");
            if(!Arrays.asList("/api/key","/api/media","/api/app","/api/text","/api/ambient","/api/night","/api/timer","/api/youtube","/api/youtube/search","/api/wake","/api/background/motion","/api/apps","/api/apps/action","/api/power","/api/channels","/api/channel","/api/now-playing").contains(route))throw new Problem(404,"Not found");
            respond(s,200,"application/json",tv.control(route,body),null);
            }
        }catch(Exception e){try{if(!socket.isClosed())respond(socket,e instanceof Problem?((Problem)e).status:503,"application/json","{\"error\":\""+safe(e instanceof Problem?e.getMessage():"TV is not reachable. Turn it on and try again.")+"\"}",null);}catch(Exception ignored){}}finally{if(photoAcquired)photoSlot.release();sockets.remove(socket);try{socket.close();}catch(Exception ignored){}}
    }
    private void authorizePhoto(long acceptedGeneration,Map<String,String> headers)throws Problem{
        if(!running||acceptedGeneration!=generation)throw new Problem(401,"Pairing was reset. Reload the remote.");
        if(!sessions.valid(cookie(headers.get("cookie")))||!tv.paired())throw new Problem(401,"Pair this phone with your TV first");
    }
    private static String safe(String s){return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n"," ").replace("\r"," ");}
    private static void respond(Socket s,int status,String type,String text,String cookie)throws IOException{respond(s,status,type,text.getBytes(StandardCharsets.UTF_8),cookie);}
    private static void respond(Socket s,int status,String type,byte[] bytes,String cookie)throws IOException{
        String h="HTTP/1.1 "+status+" Response\r\nContent-Type: "+type+"; charset=utf-8\r\nContent-Length: "+bytes.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: same-origin\r\nContent-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' blob:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'\r\n";
        if(status==429)h+="Retry-After: 300\r\n";if(cookie!=null)h+="Set-Cookie: "+cookie+"\r\n";
        OutputStream out=s.getOutputStream();out.write((h+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(bytes);out.flush();
    }
    public void close()throws IOException{running=false;generation++;server.close();for(Socket socket:sockets){try{socket.close();}catch(IOException ignored){}}sockets.clear();pool.shutdownNow();}
}
