package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.os.*;

public final class SleepTimer {
    private static final Object LOCK=new Object();
    private static final TimerGuard GUARD=new TimerGuard();
    public interface Action {void run()throws Exception;}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("evening",Context.MODE_PRIVATE);}
    public static long deadline(Context c){return prefs(c).getLong("sleep_at",0);}
    private static PendingIntent intent(Context c){return PendingIntent.getBroadcast(c,1701,new Intent(c,SleepReceiver.class).setAction("us.samhc.vikingsremote.SLEEP_DUE"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    public static void set(Context c,int minutes){synchronized(LOCK){
        long at=EveningRules.deadline(System.currentTimeMillis(),minutes);GUARD.change();
        AlarmManager alarms=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);alarms.cancel(intent(c));
        prefs(c).edit().putLong("sleep_at",at).remove("sleep_result").commit();
        if(at>0)alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent(c));
    }}
    public static void restore(Context c){synchronized(LOCK){
        long old=deadline(c),at=EveningRules.afterBoot(old,System.currentTimeMillis());
        if(at!=old)prefs(c).edit().putLong("sleep_at",0).commit();
        if(at>0)((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent(c));
    }}
    public static long takeDue(Context c){synchronized(LOCK){
        long at=deadline(c);if(at==0||at>System.currentTimeMillis()+1000)return -1;
        prefs(c).edit().putLong("sleep_at",0).putString("sleep_result","running").commit();return GUARD.current();
    }}
    static boolean active(long token){return GUARD.active(token);}
    static void dispatch(Context c,long token,Action action)throws Exception{
        synchronized(LOCK){if(!GUARD.begin(token))return;}
        boolean ok=false;
        try{action.run();ok=true;}finally{synchronized(LOCK){if(GUARD.active(token))prefs(c).edit().putString("sleep_result",ok?"slept":"failed").commit();GUARD.finish(token);}}
    }
}
