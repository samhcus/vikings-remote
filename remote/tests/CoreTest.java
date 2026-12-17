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
        public String features(){return "{\"ambientSupported\":true,\"volume\":23}";}
        public void startPairing(){}
        public boolean verifyPin(String body){paired=body.equals("{\"pin\":\"1234\"}");return paired;}
        public String control(String route,String body)throws Exception {if(body.contains("unknown"))throw new LocalServer.Problem(400,"Unknown button");presses++;return "{\"ok\":true}";}
    }
    static void require(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static String request(int port,String host,String origin,String route,String body,String cookie)throws Exception{
        try(Socket s=new Socket("127.0.0.1",port)){s.setSoTimeout(5000);String req="POST "+route+" HTTP/1.1\r\nHost: "+host+"\r\nContent-Type: application/json\r\nContent-Length: "+body.getBytes(StandardCharsets.UTF_8).length+"\r\n"+(origin==null?"":"Origin: "+origin+"\r\n")+(cookie==null?"":"Cookie: "+cookie+"\r\n")+"\r\n"+body;s.getOutputStream().write(req.getBytes(StandardCharsets.UTF_8));ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[1024];int n;while((n=s.getInputStream().read(buf))!=-1)b.write(buf,0,n);return b.toString("UTF-8");}
    }
    static String get(int port,String host,String target)throws Exception{
        try(Socket socket=new Socket("127.0.0.1",port)){
            socket.setSoTimeout(5000);socket.getOutputStream().write(("GET "+target+" HTTP/1.1\r\nHost: "+host+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            ByteArrayOutputStream response=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int n;while((n=socket.getInputStream().read(buffer))!=-1)response.write(buffer,0,n);return response.toString("UTF-8");
        }
    }
    static Socket heldRequest(int port,String host,String route,String body,String cookie)throws Exception{
        Socket socket=new Socket("127.0.0.1",port);socket.setSoTimeout(5000);
        String header="POST "+route+" HTTP/1.1\r\nHost: "+host+"\r\nOrigin: http://"+host+"\r\nContent-Type: application/json\r\nContent-Length: "+body.getBytes(StandardCharsets.UTF_8).length+"\r\n"+(cookie==null?"":"Cookie: "+cookie+"\r\n")+"\r\n";
        socket.getOutputStream().write(header.getBytes(StandardCharsets.UTF_8));
        socket.getOutputStream().flush();
        // A later complete request proves the accept loop captured this socket's
        // generation. Its body remains withheld until after reset/close.
        require(request(port,host,"http://"+host,"/api/status","{}",null).startsWith("HTTP/1.1 200"),"held socket accepted before barrier");
        return socket;
    }
    static String completeHeld(Socket socket,String body)throws Exception{
        socket.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));socket.getOutputStream().flush();
        return new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8)).readLine();
    }
    static void resetAndCloseRegression()throws Exception{
        Store store=new Store();Sessions sessions=new Sessions(store);TV tv=new TV();tv.paired=true;
        String oldToken=sessions.issue(),host;
        LocalServer server=new LocalServer(0,tv,sessions,new HashMap<String,byte[]>());
        Thread thread=new Thread(()->server.run());thread.start();
        try{
            int port=server.port();host="127.0.0.1:"+port;
            try(Socket held=heldRequest(port,host,"/api/key","{}","vr_session="+oldToken)){
                server.forgetAll(()->tv.paired=false);
                require(!sessions.valid(oldToken)&&!new Sessions(store).valid(oldToken),"reset revokes live and persisted sessions");
                require(request(port,host,"http://"+host,"/api/pair/verify","{\"pin\":\"1234\"}",null).startsWith("HTTP/1.1 200"),"fresh pairing works after reset");
                require("HTTP/1.1 401 Response".equals(completeHeld(held,"{}")),"held old control denied after reset and fresh pairing");
                require(tv.presses==0,"revoked request never reaches TV");
            }
            String pin="{\"pin\":\"1234\"}";
            try(Socket held=heldRequest(port,host,"/api/pair/verify",pin,null)){
                server.forgetAll(()->tv.paired=false);
                require("HTTP/1.1 401 Response".equals(completeHeld(held,pin)),"pre-reset PIN verification cannot issue a post-reset session");
                require(store.data.isEmpty()&&!tv.paired,"stale pairing does not restore native or browser credentials");
            }
            try(Socket held=heldRequest(port,host,"/api/status","{}",null)){
                server.close();
                try{require(held.getInputStream().read()==-1,"close terminates accepted body reader");}
                catch(SocketException expected){/* A reset is also a closed connection. */}
            }
        }finally{server.close();thread.join(2000);require(!thread.isAlive(),"server accept thread terminates");}
    }
    public static void main(String[] args)throws Exception{
        resetAndCloseRegression();
        Store store=new Store();Sessions sessions=new Sessions(store);String session=sessions.issue();require(sessions.valid(session),"issued key valid");require(!store.data.containsKey(session),"only hashes saved");require(new Sessions(store).valid(session),"restart preserves pairing");sessions.forget(session);require(!sessions.valid(session),"revocation");
        TV tv=new TV();Map<String,byte[]> assets=new HashMap<>();assets.put("/","remote".getBytes(StandardCharsets.UTF_8));assets.put("/style.css","body{}".getBytes(StandardCharsets.UTF_8));LocalServer server=new LocalServer(0,tv,sessions,assets);Thread thread=new Thread(()->server.run());thread.start();
        try{
            int port=server.port();String host="127.0.0.1:"+port,origin="http://"+host;
            require(get(port,host,"/?v=clean2").startsWith("HTTP/1.1 200"),"versioned home path serves current page");
            String css=get(port,host,"/style.css?v=clean2");require(css.startsWith("HTTP/1.1 200")&&css.contains("Content-Type: text/css")&&css.contains("Cache-Control: no-store"),"versioned assets preserve MIME and no-store");
            require(get(port,"attacker.invalid","/style.css?v=clean2").startsWith("HTTP/1.1 403"),"versioned assets retain Host guard");
            require(get(port,host,"/api/key?v=clean2").startsWith("HTTP/1.1 404"),"query normalization never opens API GET");
            require(request(port,host,origin,"/api/key","{}",null).startsWith("HTTP/1.1 401"),"anonymous controls denied");
            for(String feature:new String[]{"ambient","night","timer","youtube","wake"})require(request(port,host,origin,"/api/"+feature,"{}",null).startsWith("HTTP/1.1 401"),"anonymous evening action denied");
            require(!request(port,host,origin,"/api/status","{}",null).contains("ambientSupported"),"evening metadata requires pairing");
            require(request(port,host,"http://attacker.invalid","/api/pair/start","{}",null).startsWith("HTTP/1.1 403"),"cross-site pairing denied");
            require(request(port,"attacker.invalid",origin,"/api/status","{}",null).startsWith("HTTP/1.1 403"),"DNS rebinding denied");
            require(request(port,host,null,"/api/status","{}",null).startsWith("HTTP/1.1 403"),"missing Origin denied");
            require(request(port,host,origin,"/api/pair/verify","{\"pin\":\"9999\"}",null).startsWith("HTTP/1.1 400"),"wrong PIN denied");
            String pair=request(port,host,origin,"/api/pair/verify","{\"pin\":\"1234\"}",null);require(pair.startsWith("HTTP/1.1 200"),"correct PIN accepted");
            String cookie=null;for(String line:pair.split("\r\n"))if(line.startsWith("Set-Cookie: ")){require(line.contains("HttpOnly")&&line.contains("SameSite=Strict"),"cookie flags");cookie=line.substring(12).split(";")[0];}
            require(cookie!=null,"browser cookie issued");
            require(request(port,host,origin,"/api/status","{}",cookie).contains("ambientSupported"),"paired status includes device features");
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
