package us.samhc.vikingsremote;
import java.io.*;

public final class KodiWireTest {
    static void require(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    static void rejected(String text)throws Exception{
        try{KodiWire.frame(new StringReader(text));throw new AssertionError("malformed frame accepted");}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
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
