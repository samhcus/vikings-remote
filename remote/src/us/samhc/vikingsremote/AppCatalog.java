package us.samhc.vikingsremote;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import java.util.*;
import org.json.*;

/** Installed, launchable user apps only. Caller data never becomes an intent or URI. */
final class AppCatalog {
    private final Context context;
    private static final int MAX_APPS=64;
    private static final Map<String,String> NAMES=new HashMap<>();
    static {NAMES.put("app.smarttube.fdroid","YouTube");NAMES.put("io.github.jqssun.airplay","AirPlay");NAMES.put("com.ionitech.airscreen","Windows Cast");NAMES.put("app.flicky","App Store");}
    AppCatalog(Context context){this.context=context.getApplicationContext();}
    private static String label(String value){return value.replaceAll("[\\p{Cntrl}]","").trim();}
    private Map<String,String> entries(){
        PackageManager pm=context.getPackageManager();Map<String,String> found=new TreeMap<>();
        for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
            for(ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0)){
                if(info.activityInfo==null||info.activityInfo.applicationInfo==null)continue;
                String pkg=info.activityInfo.packageName;
                if(pkg==null||pkg.length()>200||!pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")||pkg.equals(context.getPackageName())||pkg.equals("tv.dumbtv.home"))continue;
                if((info.activityInfo.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)continue;
                String name=NAMES.containsKey(pkg)?NAMES.get(pkg):label(String.valueOf(info.loadLabel(pm)));
                if(name.isEmpty())name=pkg;if(name.length()>80)name=name.substring(0,80);found.put(pkg,name);
            }
        }
        List<String> keys=new ArrayList<>(found.keySet());Collections.sort(keys,(a,b)->{int order=found.get(a).compareToIgnoreCase(found.get(b));return order==0?a.compareTo(b):order;});
        Map<String,String> result=new LinkedHashMap<>();for(String pkg:keys){if(result.size()>=MAX_APPS)break;result.put(pkg,found.get(pkg));}return result;
    }
    JSONArray list()throws JSONException{JSONArray out=new JSONArray();for(Map.Entry<String,String> app:entries().entrySet())out.put(new JSONObject().put("id",app.getKey()).put("name",app.getValue()));return out;}
    void action(String id,String action)throws LocalServer.Problem{
        if(!entries().containsKey(id))throw new LocalServer.Problem(404,"This app is no longer available. Refresh Apps.");
        Intent intent;
        if(action.equals("open")){
            intent=context.getPackageManager().getLeanbackLaunchIntentForPackage(id);if(intent==null)intent=context.getPackageManager().getLaunchIntentForPackage(id);
            if(intent==null)throw new LocalServer.Problem(409,"This app cannot be opened.");
        }else if(action.equals("details"))intent=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",id,null));
        else if(action.equals("uninstall"))intent=new Intent(Intent.ACTION_DELETE,Uri.fromParts("package",id,null));
        else throw new LocalServer.Problem(400,"Choose an app action.");
        try{context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(ActivityNotFoundException|SecurityException error){throw new LocalServer.Problem(409,"Use the TV's Apps screen to manage this app.");}
    }
}
