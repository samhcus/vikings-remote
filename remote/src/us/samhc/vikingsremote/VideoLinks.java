package us.samhc.vikingsremote;
import java.net.*;
import java.util.*;

/** Parse a video identifier; never fetch or forward a supplied URL. */
public final class VideoLinks {
    private VideoLinks(){}
    public static String youtubeSearch(String input){
        if(input==null||input.length()>500)throw new IllegalArgumentException("Enter a YouTube search (1–500 characters).");
        for(int i=0;i<input.length();i++)if(Character.isISOControl(input.charAt(i)))throw new IllegalArgumentException("Enter a single-line YouTube search.");
        String query=input.trim();if(query.isEmpty())throw new IllegalArgumentException("Enter a YouTube search.");
        try{return "https://www.youtube.com/results?search_query="+URLEncoder.encode(query,"UTF-8").replace("+","%20");}
        catch(java.io.UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
    }
    public static String youtube(String input){
        try{
            if(input==null||input.length()>2048)throw new IllegalArgumentException();
            URI uri=new URI(input.trim());String host=uri.getHost();
            if(host==null||uri.getUserInfo()!=null||!Arrays.asList("https","http").contains(uri.getScheme())||(uri.getPort()!=-1&&uri.getPort()!=443))throw new IllegalArgumentException();
            host=host.toLowerCase(Locale.US);String path=uri.getPath(),id=null;
            if(host.equals("youtu.be")){if(path!=null&&path.matches("/[A-Za-z0-9_-]{11}"))id=path.substring(1);}
            else if(Arrays.asList("youtube.com","www.youtube.com","m.youtube.com","music.youtube.com").contains(host)){
                if("/watch".equals(path)&&uri.getRawQuery()!=null){for(String pair:uri.getRawQuery().split("&")){String[] parts=pair.split("=",2);if(parts.length==2&&parts[0].equals("v")){if(id!=null)throw new IllegalArgumentException();id=URLDecoder.decode(parts[1],"UTF-8");}}}
                else if(path!=null&&path.matches("/(shorts|live|embed)/[A-Za-z0-9_-]{11}"))id=path.substring(path.lastIndexOf('/')+1);
            }
            if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))throw new IllegalArgumentException();
            return "https://www.youtube.com/watch?v="+id;
        }catch(Exception e){throw new IllegalArgumentException("Paste a YouTube video or youtu.be link");}
    }
}
