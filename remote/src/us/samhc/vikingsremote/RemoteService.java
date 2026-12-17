package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;

public final class RemoteService extends Service {
    private volatile LocalServer server;
    private volatile TVFeatures evening;
    static TVFeatures evening(){RemoteService service=instance;return service==null?null:service.evening;}
    private volatile boolean destroyed=false;
    private static volatile RemoteService instance;
    static void forgetPhones(){RemoteService service=instance;if(service!=null&&service.server!=null)service.server.forgetAll(()->service.getSharedPreferences("fire_tv",MODE_PRIVATE).edit().clear().commit());}
    static volatile String state="Starting…";
    @Override public void onCreate(){
        super.onCreate();instance=this;
        if(Build.VERSION.SDK_INT>=26)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(new NotificationChannel("remote","Vikings Remote",NotificationManager.IMPORTANCE_LOW));
        Notification.Builder notice=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"remote"):new Notification.Builder(this);
        notice.setContentTitle("Vikings Remote").setContentText("Phone remote available on your home network").setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true);
        startForeground(1,notice.build());
        new Thread(()->{
            try{
                final SharedPreferences prefs=getSharedPreferences("browser_sessions",MODE_PRIVATE);
                Sessions sessions=new Sessions(new Sessions.Store(){
                    public Map<String,Long> load(){Map<String,Long> out=new HashMap<>();for(Map.Entry<String,?> e:prefs.getAll().entrySet())if(e.getValue() instanceof Long)out.put(e.getKey(),(Long)e.getValue());return out;}
                    public void save(Map<String,Long> entries){SharedPreferences.Editor edit=prefs.edit().clear();for(Map.Entry<String,Long> e:entries.entrySet())edit.putLong(e.getKey(),e.getValue());edit.commit();}
                });
                Map<String,byte[]> assets=new HashMap<>();
                for(String file:new String[]{"index.html","style.css","app.js","icon.svg","apple-touch-icon.png","app.webmanifest"}){
                    try(InputStream in=getAssets().open(file)){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);assets.put(file.equals("index.html")?"/":"/"+file,out.toByteArray());}
                }
                synchronized(this){if(destroyed)return;evening=new TVFeatures(this,new FireTV(getSharedPreferences("fire_tv",MODE_PRIVATE),getPackageManager().getLeanbackLaunchIntentForPackage("tv.dumbtv.home")!=null));server=new LocalServer(8765,evening,sessions,assets);}
                state="Ready on your home network";server.run();
            }catch(Exception e){state="Remote stopped. Reopen this app to try again.";stopSelf();}
        },"vikings-remote").start();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
    @Override public synchronized void onDestroy(){destroyed=true;if(instance==this)instance=null;try{if(server!=null)server.close();}catch(IOException ignored){}if(evening!=null)evening.close();state="Remote stopped";super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
    static void start(Context context){Intent i=new Intent(context,RemoteService.class);if(Build.VERSION.SDK_INT>=26)context.startForegroundService(i);else context.startService(i);}
}
