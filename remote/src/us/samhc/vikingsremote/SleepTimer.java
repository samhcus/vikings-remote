package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.os.*;

public final class SleepTimer {
    private static final Object LOCK=new Object();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("evening",Context.MODE_PRIVATE);}
    public static long deadline(Context c){return prefs(c).getLong("sleep_at",0);}
    private static PendingIntent intent(Context c){return PendingIntent.getBroadcast(c,1701,new Intent(c,SleepReceiver.class).setAction("us.samhc.vikingsremote.SLEEP_DUE"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    public static void set(Context c,int minutes){synchronized(LOCK){
        long at=EveningRules.deadline(System.currentTimeMillis(),minutes);
        AlarmManager alarms=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);alarms.cancel(intent(c));
        prefs(c).edit().putLong("sleep_at",at).remove("sleep_result").commit();
        if(at>0)alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent(c));
    }}
    public static void restore(Context c){synchronized(LOCK){
        long old=deadline(c),at=EveningRules.afterBoot(old,System.currentTimeMillis());
        if(at!=old)prefs(c).edit().putLong("sleep_at",0).commit();
        if(at>0)((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,intent(c));
    }}
    public static boolean takeDue(Context c){synchronized(LOCK){
        long at=deadline(c);if(at==0||at>System.currentTimeMillis()+1000)return false;
        prefs(c).edit().putLong("sleep_at",0).putString("sleep_result","running").commit();return true;
    }}
    static void result(Context c,boolean ok){prefs(c).edit().putString("sleep_result",ok?"slept":"failed").commit();}
}
