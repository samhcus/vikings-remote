package us.samhc.vikingsremote;

import android.content.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import org.json.*;

/** Device-owned evening controls. No arbitrary intents, URL fetching or file access. */
public final class TVFeatures implements LocalServer.Gateway {
    private final Context context;
    private final FireTV tv;
    private final AudioManager audio;
    private final SharedPreferences prefs;
    private final PhotoBackgrounds backgrounds;
    private final AppCatalog apps;
    private final KodiTV kodi;
    private final BroadcastReceiver volumeListener=new BroadcastReceiver(){public void onReceive(Context c,Intent i){enforceQuiet();}};
    TVFeatures(Context context,FireTV tv){
        this.context=context.getApplicationContext();this.tv=tv;audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);prefs=context.getSharedPreferences("evening",Context.MODE_PRIVATE);backgrounds=new PhotoBackgrounds(context);apps=new AppCatalog(context);kodi=new KodiTV(context);
        this.context.registerReceiver(volumeListener,new IntentFilter("android.media.VOLUME_CHANGED_ACTION"));enforceQuiet();SleepTimer.restore(context);
    }
    public void close(){try{context.unregisterReceiver(volumeListener);}catch(IllegalArgumentException ignored){}}
    public boolean reachable(){
        // A responding TV is reachable for wake even while its native API sleeps.
        // Do not poke the native remote socket during standby status polling.
        return !((PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive()||tv.reachable();
    }
    public boolean paired(){return tv.paired();}
    public void startPairing()throws Exception{tv.startPairing();}
    public boolean verifyPin(String body)throws Exception{return tv.verifyPin(body);}
    private int maximum(){return Math.max(1,audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));}
    private int percent(int value){return Math.round(value*100f/maximum());}
    private void setVolume(int value){
        boolean muted=audio.isStreamMute(AudioManager.STREAM_MUSIC);audio.setStreamVolume(AudioManager.STREAM_MUSIC,Math.max(0,Math.min(maximum(),value)),0);
        if(muted&&!audio.isStreamMute(AudioManager.STREAM_MUSIC))audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_MUTE,0);
    }
    private void enforceQuiet(){if(prefs.getBoolean("night",false)){int current=audio.getStreamVolume(AudioManager.STREAM_MUSIC);int capped=EveningRules.quietVolume(current,maximum());if(capped<current)setVolume(capped);}}
    private boolean smartTube(){return context.getPackageManager().getLeanbackLaunchIntentForPackage("app.smarttube.fdroid")!=null;}
    public String features(){
        try{
            boolean night=prefs.getBoolean("night",false);
            return new JSONObject().put("ambientSupported",true).put("night",night).put("nightRestoreVolume",night?percent(prefs.getInt("night_before",0)):JSONObject.NULL)
                .put("volume",percent(audio.getStreamVolume(AudioManager.STREAM_MUSIC))).put("muted",audio.isStreamMute(AudioManager.STREAM_MUSIC))
                .put("sleepAt",SleepTimer.deadline(context)).put("serverNow",System.currentTimeMillis()).put("ambient",AmbientActivity.active)
                .put("channels",kodi.available()).put("background",backgrounds.features()).put("apps",true).put("power",true).put("youtube",smartTube()).put("awake",((PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive()).toString();
        }catch(JSONException e){return "{}";}
    }
    public void preparePhoto()throws Exception{backgrounds.requireReady();}
    public String photo(byte[] bytes)throws Exception{backgrounds.set(bytes);return new JSONObject().put("ok",true).put("features",new JSONObject(features())).toString();}
    public String control(String route,String body)throws Exception{
        if(route.equals("/api/now-playing"))return new JSONObject().put("nowPlaying",kodi.nowPlaying()).toString();
        if(route.equals("/api/channels"))return kodi.channels().toString();
        if(route.equals("/api/channel")){
            JSONObject input;try{input=new JSONObject(body);}catch(JSONException e){throw new LocalServer.Problem(400,"Choose a channel.");}
            return kodi.tune(input).toString();
        }
        if(route.equals("/api/apps")||route.equals("/api/apps/action")){
            JSONObject input;try{input=new JSONObject(body);}catch(JSONException error){throw new LocalServer.Problem(400,"Invalid command");}
            if(route.equals("/api/apps/action"))apps.action(input.optString("id",""),input.optString("action",""));
            return new JSONObject().put("ok",true).put("apps",apps.list()).put("features",new JSONObject(features())).toString();
        }
        if(route.equals("/api/power")){
            JSONObject input;try{input=new JSONObject(body);}catch(JSONException error){throw new LocalServer.Problem(400,"Invalid command");}
            if(!input.has("awake")||!(input.get("awake") instanceof Boolean))throw new LocalServer.Problem(400,"Choose wake or sleep.");
            boolean awake=input.getBoolean("awake");PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
            if(awake!=power.isInteractive()){
                if(awake)WakeActivity.wake(context);else tv.control("/api/key","{\"key\":\"sleep\"}");
                for(int i=0;i<(awake?100:40)&&awake!=power.isInteractive();i++)Thread.sleep(50);
                if(awake!=power.isInteractive())throw new LocalServer.Problem(409,awake?"Use the physical remote to wake this TV.":"The TV has not entered standby. Try again.");
            }
            return new JSONObject().put("ok",true).put("features",new JSONObject(features())).toString();
        }
        if(route.equals("/api/background/motion")){
            try{new JSONObject(body);}catch(JSONException e){throw new LocalServer.Problem(400,"Invalid command");}
            backgrounds.motion();return new JSONObject().put("ok",true).put("features",new JSONObject(features())).toString();
        }
        if(route.equals("/api/app")){
            JSONObject shortcut;try{shortcut=new JSONObject(body);}catch(JSONException e){throw new LocalServer.Problem(400,"Invalid command");}
            if(shortcut.optString("app","").equals("library")){
                context.startActivity(new Intent(context,LibraryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return new JSONObject().put("ok",true).put("features",new JSONObject(features())).toString();
            }
        }
        if(!route.equals("/api/ambient")&&!route.equals("/api/night")&&!route.equals("/api/timer")&&!route.equals("/api/youtube")&&!route.equals("/api/youtube/search")&&!route.equals("/api/wake"))return tv.control(route,body);
        JSONObject input;try{input=new JSONObject(body);}catch(JSONException e){throw new LocalServer.Problem(400,"Invalid command");}
        if(route.equals("/api/night")){
            if(!input.has("enabled")||!(input.get("enabled") instanceof Boolean))throw new LocalServer.Problem(400,"Choose quiet mode on or off");
            boolean enabled=input.getBoolean("enabled"),was=prefs.getBoolean("night",false);
            if(enabled){if(!was)prefs.edit().putInt("night_before",audio.getStreamVolume(AudioManager.STREAM_MUSIC)).putBoolean("night",true).commit();enforceQuiet();}
            else if(was){int before=prefs.getInt("night_before",audio.getStreamVolume(AudioManager.STREAM_MUSIC));prefs.edit().putBoolean("night",false).remove("night_before").commit();setVolume(before);}
        }else if(route.equals("/api/timer")){
            Object minutes=input.opt("minutes");if(!(minutes instanceof Integer))throw new LocalServer.Problem(400,"Choose a sleep duration");
            try{SleepTimer.set(context,(Integer)minutes);}catch(IllegalArgumentException e){throw new LocalServer.Problem(400,e.getMessage());}catch(IllegalStateException e){throw new LocalServer.Problem(409,e.getMessage());}
        }else if(route.equals("/api/ambient")){
            if(!input.has("enabled")||!(input.get("enabled") instanceof Boolean))throw new LocalServer.Problem(400,"Choose ambience on or off");
            if(input.getBoolean("enabled")){
                tv.control("/api/media","{\"action\":\"pause\"}");
                context.startActivity(new Intent(context,AmbientActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("motion",input.optBoolean("motion",true)));
                // Return state only after the main-thread activity transition has a chance to occur.
                for(int i=0;i<20&&!AmbientActivity.active;i++)Thread.sleep(50);
            }else{AmbientActivity.closeToHome(context);for(int i=0;i<20&&AmbientActivity.active;i++)Thread.sleep(50);}
        }else if(route.equals("/api/youtube/search")){
            if(!smartTube())throw new LocalServer.Problem(409,"SmartTube is not installed on this TV.");
            if(!(input.opt("query") instanceof String))throw new LocalServer.Problem(400,"Enter a YouTube search.");
            String link;try{link=VideoLinks.youtubeSearch((String)input.get("query"));}catch(IllegalArgumentException e){throw new LocalServer.Problem(400,e.getMessage());}
            Intent search=new Intent(Intent.ACTION_VIEW,Uri.parse(link)).setPackage("app.smarttube.fdroid").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{context.startActivity(search);}catch(ActivityNotFoundException|SecurityException e){throw new LocalServer.Problem(409,"This SmartTube build cannot open searches.");}
        }else if(route.equals("/api/youtube")){
            if(!smartTube())throw new LocalServer.Problem(409,"SmartTube is not installed on this TV");
            String link;try{link=VideoLinks.youtube(input.optString("url",""));}catch(IllegalArgumentException e){throw new LocalServer.Problem(400,e.getMessage());}
            Intent video=new Intent(Intent.ACTION_VIEW,Uri.parse(link)).setPackage("app.smarttube.fdroid").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try{context.startActivity(video);}catch(ActivityNotFoundException e){throw new LocalServer.Problem(409,"This SmartTube build cannot open video links");}
        }else if(route.equals("/api/wake")){
            if(!((PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive()){
                WakeActivity.wake(context);
                for(int i=0;i<100&&!((PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive();i++)Thread.sleep(50);
                if(!((PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive())throw new LocalServer.Problem(409,"Use the physical remote to wake this TV");
            }
        }
        return new JSONObject().put("ok",true).put("features",new JSONObject(features())).toString();
    }
}
