package us.samhc.vikingsremote;

import android.content.*;
import java.io.*;
import org.json.*;

/** Read guide metadata and tune validated PVR channel IDs. Never accepts stream URLs. */
final class KodiTV {
    private final Context context;
    KodiTV(Context context){this.context=context.getApplicationContext();}
    boolean available(){return context.getPackageManager().getLaunchIntentForPackage("org.xbmc.kodi")!=null;}
    private Object rpc(String method,JSONObject params)throws Exception{
        String request=new JSONObject().put("jsonrpc","2.0").put("id",42).put("method",method).put("params",params).toString();
        String response=KodiWire.request(request,value->{try{return new JSONObject(value).optInt("id",-1)==42;}catch(JSONException e){return false;}});
        JSONObject out=new JSONObject(response);
        if(out.has("error"))throw new IOException("Kodi rejected request");
        return out.get("result");
    }
    private JSONArray channelRows()throws Exception{
        JSONObject result=(JSONObject)rpc("PVR.GetChannels",new JSONObject().put("channelgroupid","alltv").put("properties",new JSONArray().put("channel").put("broadcastnow").put("broadcastnext")).put("limits",new JSONObject().put("start",0).put("end",64)));
        return result.getJSONArray("channels");
    }
    private static String clean(String value,int max){String text=value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").trim();return text.length()>max?text.substring(0,max):text;}
    private static String date(String value){return value.matches("\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d")?value.replace(' ','T')+"Z":"";}
    private static JSONObject programme(JSONObject source)throws JSONException{
        if(source==null)return new JSONObject();
        return new JSONObject().put("title",clean(source.optString("title",""),300)).put("plot",clean(source.optString("plot",""),3000)).put("start",date(source.optString("starttime",""))).put("end",date(source.optString("endtime","")));
    }
    private void launch()throws LocalServer.Problem{
        Intent intent=context.getPackageManager().getLeanbackLaunchIntentForPackage("org.xbmc.kodi");
        if(intent==null)intent=context.getPackageManager().getLaunchIntentForPackage("org.xbmc.kodi");
        if(intent==null)throw new LocalServer.Problem(409,"Install Kodi to use live channels.");
        try{context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(RuntimeException e){throw new LocalServer.Problem(503,"Open Kodi on the TV, then try again.");}
    }
    JSONObject channels()throws Exception{
        JSONArray rows=null;
        try{rows=channelRows();}catch(Exception ignored){}
        if(rows==null||rows.length()==0){
            launch();
            long until=System.nanoTime()+8000000000L;
            for(int i=0;i<8&&System.nanoTime()<until;i++){
                Thread.sleep(750);
                try{rows=channelRows();if(rows.length()>0)break;}catch(Exception ignored){}
            }
        }
        if(rows==null||rows.length()==0)throw new LocalServer.Problem(503,"Kodi's guide is still starting. Try again shortly.");
        JSONArray channels=new JSONArray();
        for(int i=0;i<Math.min(64,rows.length());i++){
            JSONObject row=rows.getJSONObject(i);int id=row.optInt("channelid",-1);if(id<0)continue;
            channels.put(new JSONObject().put("id",id).put("name",clean(row.optString("channel",row.optString("label","Channel")),100)).put("now",programme(row.optJSONObject("broadcastnow"))).put("next",programme(row.optJSONObject("broadcastnext"))));
        }
        return new JSONObject().put("channels",channels).put("nowPlaying",nowPlaying());
    }
    Object nowPlaying(){
        try{
            JSONArray players=(JSONArray)rpc("Player.GetActivePlayers",new JSONObject());
            for(int i=0;i<players.length();i++){
                JSONObject player=players.getJSONObject(i);if(!player.optString("type").equals("video"))continue;
                int id=player.getInt("playerid");
                JSONObject item=((JSONObject)rpc("Player.GetItem",new JSONObject().put("playerid",id).put("properties",new JSONArray().put("title").put("plot").put("channel").put("starttime").put("endtime")))).getJSONObject("item");
                JSONObject props=(JSONObject)rpc("Player.GetProperties",new JSONObject().put("playerid",id).put("properties",new JSONArray().put("speed")));
                boolean channel=item.optString("type").equals("channel");
                JSONObject out=programme(item);
                if(out.optString("title").isEmpty())out.put("title",clean(item.optString("label",""),300));
                return out.put("channelId",channel?item.optInt("id",-1):JSONObject.NULL).put("channelName",channel?clean(item.optString("channel",item.optString("label","Live TV")),100):"Kodi").put("playing",props.optDouble("speed",0)>0);
            }
        }catch(Exception ignored){}
        return JSONObject.NULL;
    }
    JSONObject tune(JSONObject input)throws Exception{
        Object value=input.opt("id");
        if(!(value instanceof Integer)&&!(value instanceof Long))throw new LocalServer.Problem(400,"Choose a channel.");
        long selected=((Number)value).longValue();if(selected<0||selected>Integer.MAX_VALUE)throw new LocalServer.Problem(400,"Choose a channel.");
        JSONArray rows;
        try{rows=channelRows();}catch(Exception e){throw new LocalServer.Problem(503,"Open Channels again to connect to Kodi.");}
        boolean found=false;for(int i=0;i<Math.min(64,rows.length());i++)if(rows.getJSONObject(i).optInt("channelid",-1)==selected)found=true;
        if(!found)throw new LocalServer.Problem(404,"This channel is no longer in the guide. Refresh Channels.");
        launch();
        try{rpc("Player.Open",new JSONObject().put("item",new JSONObject().put("channelid",selected)));}
        catch(Exception e){throw new LocalServer.Problem(503,"Kodi could not open this channel. Try another channel.");}
        return new JSONObject().put("ok",true).put("nowPlaying",nowPlaying());
    }
}
