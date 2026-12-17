package us.samhc.vikingsremote;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.MediaPlayer;
import android.os.*;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.FrameLayout;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Local silent artwork video behind a clock. No network or WebView. */
public final class AmbientActivity extends Activity {
    static volatile boolean active=false;
    private static volatile AmbientActivity current;
    private ArtClockView scene;
    private ArtworkVideo video;
    private boolean resumed=false,motion=true;
    private int position=0;
    private final Handler main=new Handler(Looper.getMainLooper());

    static void closeToHome(Context context){new Handler(Looper.getMainLooper()).post(()->{
        AmbientActivity activity=current;if(activity!=null)activity.finish();
        Intent home=context.getPackageManager().getLeanbackLaunchIntentForPackage("tv.dumbtv.home");
        if(home==null)home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);context.startActivity(home);
    });}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);current=this;
        motion=getIntent().getBooleanExtra("motion",true);
        if(saved!=null)position=saved.getInt("art_position",0);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        FrameLayout layers=new FrameLayout(this);layers.setBackgroundColor(Color.BLACK);
        video=new ArtworkVideo(this);video.setFocusable(false);video.setFocusableInTouchMode(false);
        layers.addView(video,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT,Gravity.CENTER));
        scene=new ArtClockView(this);layers.addView(scene,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(layers);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);motion=intent.getBooleanExtra("motion",true);
        if(resumed)startMedia();
    }
    @Override public void onResume(){super.onResume();current=this;active=true;resumed=true;scene.start();startMedia();scene.requestFocus();}
    @Override public void onPause(){active=false;resumed=false;if(scene!=null)scene.stop();stopMedia();super.onPause();}
    @Override public void onSaveInstanceState(Bundle out){rememberPosition();out.putInt("art_position",position);super.onSaveInstanceState(out);}
    @Override public void onDestroy(){stopMedia();if(current==this){current=null;active=false;}if(scene!=null)scene.release();super.onDestroy();}
    @Override public void onBackPressed(){closeToHome(this);}
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){closeToHome(this);return true;}
        return super.onKeyDown(key,event);
    }
    private File artworkFile(String name){File directory=getExternalFilesDir(null);return directory==null?null:new File(directory,name);}
    private static boolean usable(File file){return file!=null&&file.isFile()&&file.length()>0;}
    private void rememberPosition(){if(video!=null)video.rememberPosition();}
    private void stopMedia(){if(video!=null)video.pauseVideo();}
    private void startMedia(){
        stopMedia();File selected=PhotoBackgrounds.selectedPhoto(this);File movie=selected==null?artworkFile("background.mp4"):null,poster=selected==null?artworkFile("background.jpg"):selected;
        boolean local=usable(movie)||usable(poster);scene.useLocalArtwork(local);
        // RGB565 and sampled to at most the UI's 1080p surface; no decoder for a still frame.
        scene.loadPoster(poster);
        if(!local){scene.loadFallback();return;}
        if(motion&&usable(movie))video.playVideo(movie);
    }
    /** Texture compositing is supported by this Fire TV; SurfaceView was black under the clock. */
    final class ArtworkVideo extends TextureView implements TextureView.SurfaceTextureListener {
        private MediaPlayer decoder;
        private Surface output;
        private File file;
        private boolean wanted=false,ready=false;
        private int generation=0,videoWidth=0,videoHeight=0;
        ArtworkVideo(Context context){super(context);setOpaque(false);setAlpha(0f);setVisibility(View.GONE);setSurfaceTextureListener(this);}
        void playVideo(File next){
            if(file!=null&&!file.equals(next))position=0;
            file=next;wanted=true;setVisibility(View.VISIBLE);openDecoder();
        }
        void pauseVideo(){wanted=false;releaseDecoder();releaseOutput();setVisibility(View.GONE);}
        void rememberPosition(){
            MediaPlayer owned=decoder;
            if(owned!=null&&ready)try{position=Math.max(0,owned.getCurrentPosition());}catch(IllegalStateException ignored){}
        }
        private boolean owns(MediaPlayer candidate,int token){return decoder==candidate&&generation==token&&wanted&&resumed&&motion;}
        private void openDecoder(){
            if(!wanted||!resumed||!motion||decoder!=null||file==null||!isAvailable())return;
            if(output==null)output=new Surface(getSurfaceTexture());
            final MediaPlayer owned=new MediaPlayer();decoder=owned;final int token=++generation;
            try{
                owned.setDataSource(file.getAbsolutePath());owned.setSurface(output);
                owned.setLooping(true);owned.setVolume(0f,0f);
                owned.setOnPreparedListener(player->{
                    // Stale callbacks never release a player: releaseDecoder owns that exactly once.
                    if(!owns(player,token))return;
                    ready=true;int duration=player.getDuration();
                    if(position>0)player.seekTo(duration>0?position%duration:position);
                    player.start();
                });
                owned.setOnVideoSizeChangedListener((player,width,height)->{
                    if(!owns(player,token))return;videoWidth=width;videoHeight=height;cropVideo();
                });
                owned.setOnInfoListener((player,what,extra)->{
                    if(owns(player,token)&&what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START){
                        setAlpha(1f);scene.clearPoster();
                    }
                    return false;
                });
                owned.setOnErrorListener((player,what,extra)->{
                    if(decoder==player&&generation==token){
                        releaseDecoder();releaseOutput();scene.loadPoster(artworkFile("background.jpg"));
                        android.util.Log.w("VikingsRemote","Artwork video unavailable: "+what+"/"+extra);
                    }
                    return true;
                });
                owned.prepareAsync();
            }catch(Exception error){
                if(decoder==owned){releaseDecoder();releaseOutput();scene.loadPoster(artworkFile("background.jpg"));}
                android.util.Log.w("VikingsRemote","Artwork video unavailable: "+error.getClass().getSimpleName());
            }
        }
        private void releaseDecoder(){
            setAlpha(0f);generation++;MediaPlayer owned=decoder;
            if(owned==null)return;
            rememberPosition();decoder=null;ready=false;
            owned.setOnPreparedListener(null);owned.setOnVideoSizeChangedListener(null);owned.setOnInfoListener(null);owned.setOnErrorListener(null);
            owned.release();
        }
        private void releaseOutput(){if(output!=null){output.release();output=null;}}
        private void cropVideo(){
            int width=getWidth(),height=getHeight();if(width<=0||height<=0||videoWidth<=0||videoHeight<=0)return;
            float cover=Math.max(width/(float)videoWidth,height/(float)videoHeight);
            Matrix matrix=new Matrix();matrix.postScale(videoWidth*cover/width,videoHeight*cover/height,width/2f,height/2f);setTransform(matrix);
        }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);cropVideo();}
        @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){openDecoder();}
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int w,int h){cropVideo();}
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){releaseDecoder();releaseOutput();return true;}
        @Override public void onSurfaceTextureUpdated(SurfaceTexture texture){}
    }
    final class ArtClockView extends View {
        private Bitmap image;
        private boolean localArtwork=false,drawing=false;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF crop=new RectF();
        private final long began=SystemClock.uptimeMillis();
        private long lastSecond=-1;
        private String clock="",date="",timer="";
        private final Runnable frame=new Runnable(){public void run(){if(drawing){invalidate();main.postDelayed(this,1000);}}};
        ArtClockView(Context context){super(context);setBackgroundColor(Color.TRANSPARENT);setContentDescription("Screensaver and clock. Press Back or OK to return home.");setFocusable(true);}
        void useLocalArtwork(boolean local){localArtwork=local;clearImage();invalidate();}
        void clearPoster(){clearImage();invalidate();}
        void loadPoster(File poster){
            if(!usable(poster))return;
            try{
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(poster.getAbsolutePath(),bounds);
                int targetWidth=Math.max(1,Math.min(1920,getResources().getDisplayMetrics().widthPixels));
                int targetHeight=Math.max(1,Math.min(1080,getResources().getDisplayMetrics().heightPixels));
                BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;options.inSampleSize=1;
                while(bounds.outWidth/options.inSampleSize>targetWidth||bounds.outHeight/options.inSampleSize>targetHeight)options.inSampleSize*=2;
                Bitmap next=BitmapFactory.decodeFile(poster.getAbsolutePath(),options);if(next!=null){clearImage();image=next;invalidate();}
            }catch(RuntimeException|OutOfMemoryError ignored){}
        }
        void loadFallback(){
            if(image!=null)return;
            try(InputStream in=getAssets().open("fjord.png")){BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;image=BitmapFactory.decodeStream(in,null,options);}catch(IOException ignored){}
            invalidate();
        }
        private void clearImage(){if(image!=null){image.recycle();image=null;}}
        void start(){if(drawing)return;drawing=true;main.post(frame);}
        void stop(){drawing=false;main.removeCallbacks(frame);}
        void release(){stop();clearImage();}
        @Override public boolean onTouchEvent(MotionEvent event){if(event.getAction()==MotionEvent.ACTION_UP)closeToHome(AmbientActivity.this);return true;}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            paint.reset();paint.setAntiAlias(true);paint.setFilterBitmap(true);
            // Transparent over a valid video; static fallback is only for other installs.
            if(!localArtwork)canvas.drawColor(Color.rgb(8,20,29));
            if(image!=null){float scale=Math.max(w/image.getWidth(),h/image.getHeight());float iw=image.getWidth()*scale,ih=image.getHeight()*scale;crop.set((w-iw)/2,(h-ih)/2,(w+iw)/2,(h+ih)/2);canvas.drawBitmap(image,null,crop,paint);}
            paint.setShader(new LinearGradient(0,h*.44f,0,h,Color.TRANSPARENT,Color.argb(190,4,8,12),Shader.TileMode.CLAMP));canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
            long now=System.currentTimeMillis(),second=now/1000;
            if(second!=lastSecond){lastSecond=second;Date currentDate=new Date(now);clock=DateFormat.getTimeFormat(AmbientActivity.this).format(currentDate);date=new SimpleDateFormat("EEEE, MMMM d",Locale.getDefault()).format(currentDate);long deadline=SleepTimer.deadline(AmbientActivity.this);long left=Math.max(0,(deadline-now+999)/1000);timer=deadline>now?String.format(Locale.US,"Sleep in %d:%02d",left/60,left%60):"";}
            float drift=motion?(float)Math.sin(now/600000.0)*h*.007f:0,x=w*.075f,y=h*.76f+drift;
            paint.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));paint.setTextSize(h*.145f);paint.setColor(Color.rgb(245,241,226));canvas.drawText(clock,x,y,paint);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(h*.029f);paint.setColor(Color.rgb(210,217,211));canvas.drawText(date,x,y+h*.063f,paint);
            if(!timer.isEmpty()){paint.setTextAlign(Paint.Align.RIGHT);paint.setTextSize(h*.021f);paint.setColor(Color.rgb(219,199,148));canvas.drawText(timer,w*.925f,h*.86f,paint);paint.setTextAlign(Paint.Align.LEFT);}
            long elapsed=SystemClock.uptimeMillis()-began;
            if(elapsed<14000){float fade=motion?Math.min(1,(14000-elapsed)/3000f):1;paint.setTextSize(h*.018f);paint.setColor(Color.argb((int)(180*fade),226,230,225));canvas.drawText("Back or OK to exit",x,h*.925f,paint);}
        }
    }
}
