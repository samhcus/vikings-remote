package us.samhc.vikingsremote;
import java.io.*;

public final class KodiWireTest {
    static void require(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    static void rejected(String text)throws Exception{
        try{KodiWire.frame(new StringReader(text));throw new AssertionError("malformed frame accepted");}
        catch(IOException expected){}
    }
    static void trickledReply()throws Exception{
        java.net.ServerSocket server=new java.net.ServerSocket(19091,1,java.net.InetAddress.getByName("127.0.0.1"));
        java.util.concurrent.atomic.AtomicReference<java.net.Socket> accepted=new java.util.concurrent.atomic.AtomicReference<>();
        Thread peer=new Thread(()->{
            try(java.net.Socket socket=server.accept()){
                accepted.set(socket);new BufferedReader(new InputStreamReader(socket.getInputStream())).readLine();
                byte[] message=("{\"id\":42,\"result\":\""+new String(new char[100]).replace('\0','x')+"\"}").getBytes("UTF-8");
                for(byte b:message){socket.getOutputStream().write(b);socket.getOutputStream().flush();Thread.sleep(70);}
            }catch(Exception expected){}
        });peer.setDaemon(true);peer.start();long start=System.nanoTime();
        try{KodiWire.request("{}",value->true);throw new AssertionError("trickling reply outlasted deadline");}
        catch(java.net.SocketTimeoutException expected){require((System.nanoTime()-start)<4500000000L,"total request deadline enforced");}
        finally{server.close();if(accepted.get()!=null)accepted.get().close();peer.interrupt();peer.join(1000);}
    }
    public static void main(String[] args)throws Exception{
        trickledReply();
        String first="{\"method\":\"OnChange\",\"params\":{\"label\":\"a } [ \\\" 日本語\"}}";
        String second="{\"id\":42,\"result\":[{\"channel\":\"Cartoon Network\"}]}";
        Reader stream=new StringReader(" \n"+first+"\r\n"+second);
        require(KodiWire.frame(stream).equals(first),"escaped strings and Unicode preserved");
        require(KodiWire.frame(stream).equals(second),"concatenated notification and response framed separately");
        rejected("{\"id\":42");rejected("not JSON");
        try{KodiWire.frame(new StringReader("{}"),System.nanoTime()-1);throw new AssertionError("expired deadline accepted");}
        catch(java.net.SocketTimeoutException expected){}
        StringBuilder large=new StringBuilder();for(int i=0;i<KodiWire.MAX_CHARS;i++)large.append(' ');
        rejected(large.toString()+"{}");
        large.setLength(0);large.append("{\"label\":\"");for(int i=0;i<KodiWire.MAX_CHARS;i++)large.append('x');
        rejected(large.toString());
        System.out.println("Kodi wire: concatenated frames, escapes, Unicode, truncation and response bounds passed");
    }
}
