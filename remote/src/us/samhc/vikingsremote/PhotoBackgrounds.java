package us.samhc.vikingsremote;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import java.io.*;
import org.json.*;

/** One selected photo, in fixed local files. No gallery, original metadata, URLs or arbitrary paths. */
final class PhotoBackgrounds {
    private final Context context;
    private final File home,own;
    private BackgroundStore store;
    PhotoBackgrounds(Context context){
        this.context=context.getApplicationContext();
        home=new File(Environment.getExternalStorageDirectory(),"Android/data/tv.dumbtv.home/files");own=context.getExternalFilesDir(null);
        ensureStore();
    }
    private void ensureStore(){if(store==null&&own!=null&&permission()&&supported())try{store=new BackgroundStore(home,own,context.getFilesDir());}catch(IOException ignored){}}
    private boolean supported(){return Build.VERSION.SDK_INT<=28&&own!=null&&context.getPackageManager().getLeanbackLaunchIntentForPackage("tv.dumbtv.home")!=null;}
    private boolean permission(){return context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
    private String reason(){
        if(!supported())return "unsupported";if(!permission())return "permission";ensureStore();
        if(store==null||!new File(home,"home.conf").isFile())return "launcher";
        File[] pool=new File(home,"wallpapers").listFiles(f->f.isFile()&&f.getName().toLowerCase(java.util.Locale.US).matches(".*\\.(jpe?g|png|webp)$"));
        if(pool!=null&&pool.length>0)return "collection";return "";
    }
    boolean motionAvailable(){return own!=null&&new File(own,"background.mp4").isFile()&&new File(home,"background.mp4").isFile();}
    JSONObject features()throws JSONException{
        String why=reason();return new JSONObject().put("supported",supported()).put("canChange",why.isEmpty()).put("mode",store==null?(selectedPhoto(context)!=null?"photo":"motion"):store.mode()).put("revision",store==null?"":store.revision()).put("motionAvailable",motionAvailable()).put("reason",why);
    }
    void requireReady()throws LocalServer.Problem{
        String why=reason();
        if(!why.isEmpty())throw new LocalServer.Problem(409,why.equals("permission")?"On TV, open Apps → Remote settings → Allow photo backgrounds.":why.equals("collection")?"Choose a single wallpaper in the TV launcher before changing it here.":"Photo backgrounds are unavailable on this TV launcher.");
    }
    String set(byte[] input)throws Exception{
        requireReady();if(!PhotoRules.jpeg(input))throw new LocalServer.Problem(400,"Choose a valid JPEG photo.");
        BitmapFactory.Options size=new BitmapFactory.Options();size.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(input,0,input.length,size);
        if(!"image/jpeg".equals(size.outMimeType)||!PhotoRules.dimensions(size.outWidth,size.outHeight))throw new LocalServer.Problem(413,"Use a 16:9 photo up to 3840 × 2160.");
        Bitmap image=null;
        try{
            image=BitmapFactory.decodeByteArray(input,0,input.length);
            if(image==null)throw new LocalServer.Problem(400,"This photo could not be opened.");
            ByteArrayOutputStream out=new ByteArrayOutputStream();if(!image.compress(Bitmap.CompressFormat.JPEG,95,out)||out.size()>PhotoRules.MAX_BYTES)throw new LocalServer.Problem(413,"Choose a smaller photo.");
            // Decode + reencode drops EXIF/GPS and any trailing or embedded original metadata.
            store.photo(out.toByteArray());
        }catch(OutOfMemoryError error){throw new LocalServer.Problem(413,"Choose a smaller photo for this TV.");}
        catch(IOException error){android.util.Log.w("RavenBackground","Photo storage failed",error);throw new LocalServer.Problem(507,"The TV could not save this background. Check its storage.");}
        finally{if(image!=null)image.recycle();}
        refresh();return store.revision();
    }
    void motion()throws Exception{
        requireReady();if(!motionAvailable())throw new LocalServer.Problem(409,"The motion background is unavailable on this TV.");
        try{store.motion();}catch(IOException e){android.util.Log.w("RavenBackground","Motion storage failed",e);throw new LocalServer.Problem(507,"The TV could not restore its background. Check its storage.");}refresh();
    }
    private void refresh(){
        if(!((PowerManager)context.getSystemService(Context.POWER_SERVICE)).isInteractive())return;
        try{context.startActivity(new Intent(context,BackgroundRefreshActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION));}catch(RuntimeException ignored){/* next Home resume reads the committed files */}
    }
    static File selectedPhoto(Context context){
        File dir=context.getExternalFilesDir(null);if(dir==null)return null;
        File marker=new File(dir,"background.selection"),photo=new File(dir,"user-background.jpg");
        if(new File(context.getFilesDir(),"background.pending").exists())return null;
        try{return marker.isFile()&&photo.isFile()&&new String(BackgroundStore.read(marker,128),java.nio.charset.StandardCharsets.US_ASCII).startsWith("photo:")?photo:null;}catch(IOException e){return null;}
    }
}
