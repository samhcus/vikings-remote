package us.samhc.vikingsremote;
import java.net.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public final class CoreTest {
    static class Store implements Sessions.Store {Map<String,Long> data=new HashMap<>();public Map<String,Long> load(){return new HashMap<>(data);}public void save(Map<String,Long> values){data=new HashMap<>(values);}}
    static class TV implements LocalServer.Gateway {
        boolean paired;int presses;
        public boolean reachable(){return true;}public boolean paired(){return paired;}
        public void startPairing(){}
        public boolean verifyPin(String body){paired=body.equals("{\"pin\":\"1234\"}");return paired;}
        public String control(String route,String body)throws Exception {if(body.contains("unknown"))throw new LocalServer.Problem(400,"Unknown button");presses++;return "{\"ok\":true}";}
    }
    static void require(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static String request(int port,String host,String origin,String route,String body,String cookie)throws Exception{
        try(Socket s=new Socket("127.0.0.1",port)){s.setSoTimeout(5000);String req="POST "+route+" HTTP/1.1\r\nHost: "+host+"\r\nContent-Type: application/json\r\nContent-Length: "+body.getBytes(StandardCharsets.UTF_8).length+"\r\n"+(origin==null?"":"Origin: "+origin+"\r\n")+(cookie==null?"":"Cookie: "+cookie+"\r\n")+"\r\n"+body;s.getOutputStream().write(req.getBytes(StandardCharsets.UTF_8));ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[1024];int n;while((n=s.getInputStream().read(buf))!=-1)b.write(buf,0,n);return b.toString("UTF-8");}
    }
    public static void main(String[] args)throws Exception{
        Store store=new Store();Sessions sessions=new Sessions(store);String session=sessions.issue();require(sessions.valid(session),"issued key valid");require(!store.data.containsKey(session),"only hashes saved");require(new Sessions(store).valid(session),"restart preserves pairing");sessions.forget(session);require(!sessions.valid(session),"revocation");
        TV tv=new TV();Map<String,byte[]> assets=new HashMap<>();assets.put("/","remote".getBytes(StandardCharsets.UTF_8));LocalServer server=new LocalServer(0,tv,sessions,assets);Thread thread=new Thread(()->server.run());thread.start();
        try{
            int port=server.port();String host="127.0.0.1:"+port,origin="http://"+host;
            require(request(port,host,origin,"/api/key","{}",null).startsWith("HTTP/1.1 401"),"anonymous controls denied");
            require(request(port,host,"http://attacker.invalid","/api/pair/start","{}",null).startsWith("HTTP/1.1 403"),"cross-site pairing denied");
            require(request(port,"attacker.invalid",origin,"/api/status","{}",null).startsWith("HTTP/1.1 403"),"DNS rebinding denied");
            require(request(port,host,null,"/api/status","{}",null).startsWith("HTTP/1.1 403"),"missing Origin denied");
            require(request(port,host,origin,"/api/pair/verify","{\"pin\":\"9999\"}",null).startsWith("HTTP/1.1 400"),"wrong PIN denied");
            String pair=request(port,host,origin,"/api/pair/verify","{\"pin\":\"1234\"}",null);require(pair.startsWith("HTTP/1.1 200"),"correct PIN accepted");
            String cookie=null;for(String line:pair.split("\r\n"))if(line.startsWith("Set-Cookie: ")){require(line.contains("HttpOnly")&&line.contains("SameSite=Strict"),"cookie flags");cookie=line.substring(12).split(";")[0];}
            require(cookie!=null,"browser cookie issued");
            require(request(port,host,origin,"/api/key","{}",cookie).startsWith("HTTP/1.1 200")&&tv.presses==1,"paired controls accepted");
            require(request(port,host,origin,"/api/key","{\"key\":\"unknown\"}",cookie).startsWith("HTTP/1.1 400"),"gateway error remains a structured response");
            require(request(port,host,origin,"/api/key",String.join("",Collections.nCopies(4097,"x")),cookie).startsWith("HTTP/1.1 413"),"oversize body denied");
            require(request(port,host,origin,"/api/forget","{}",cookie).startsWith("HTTP/1.1 200"),"forget succeeds");
            require(request(port,host,origin,"/api/key","{}",cookie).startsWith("HTTP/1.1 401"),"forgotten phone denied");
            for(int i=0;i<9;i++)request(port,host,origin,"/api/pair/verify","{}",null);
            require(request(port,host,origin,"/api/pair/start","{}",null).startsWith("HTTP/1.1 429"),"pairing throttled");
            System.out.println("Remote core: session persistence/revocation, PIN, CSRF, rebinding, authorization, errors, limits passed");
        }finally{server.close();thread.join(2000);}
    }
}
