package us.samhc.vikingsremote;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class PhotoTest {
    static void require(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static void save(File f,String value)throws IOException{Files.write(f.toPath(),bytes(value));}
    static String text(File f)throws IOException{return new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);}
    static class Crash extends Error {}
    static void transaction()throws Exception{
        Path root=Files.createTempDirectory("raven-background-test");File home=root.resolve("home").toFile(),own=root.resolve("own").toFile(),internal=root.resolve("private").toFile();home.mkdirs();own.mkdirs();internal.mkdirs();
        File conf=new File(home,"home.conf"),photo=new File(home,"wallpaper.jpg"),movie=new File(home,"background.mp4");
        String original="# custom settings\naccent=white\nbackground=video\nrotate=off\napps.order=one,two\nname.one=Name=kept\n";save(conf,original);save(movie,"original video");
        BackgroundStore store=new BackgroundStore(home,own,internal);store.photo(bytes("first photo"));require(store.mode().equals("photo"),"photo mode committed");require(text(photo).equals("first photo"),"launcher photo committed");require(text(conf).contains("apps.order=one,two")&&text(conf).contains("name.one=Name=kept"),"unrelated launcher choices preserved");require(text(conf).contains("background=image"),"photo selects image mode");long firstTime=photo.lastModified();String revision=store.revision();
        store.photo(bytes("next photo!"));require(photo.lastModified()>firstTime,"replacement invalidates launcher image cache");require(!store.revision().equals(revision),"replacement revision changes");String beforeConf=text(conf),beforePhoto=text(photo),beforeRevision=store.revision();
        final int[] moves={0};BackgroundStore failing=new BackgroundStore(home,own,internal,(a,b)->{if(++moves[0]==5)throw new IOException("injected write failure");if(!a.renameTo(b))throw new IOException();});
        try{failing.photo(bytes("failed update"));throw new AssertionError("expected failure");}catch(IOException expected){}
        require(text(conf).equals(beforeConf)&&text(photo).equals(beforePhoto)&&store.revision().equals(beforeRevision),"partial commit rolls back config photo and marker");
        moves[0]=0;BackgroundStore crashing=new BackgroundStore(home,own,internal,(a,b)->{if(++moves[0]==5)throw new Crash();if(!a.renameTo(b))throw new IOException();});
        try{crashing.photo(bytes("interrupted update"));}catch(Crash expected){}
        BackgroundStore recovered=new BackgroundStore(home,own,internal);require(text(conf).equals(beforeConf)&&text(photo).equals(beforePhoto)&&recovered.revision().equals(beforeRevision),"restart recovers interrupted transaction");
        recovered.motion();require(recovered.mode().equals("motion")&&text(conf).contains("background=video"),"motion restored");require(text(movie).equals("original video"),"motion video never modified");
        try(java.util.stream.Stream<Path> walk=Files.walk(root)){walk.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException e){throw new RuntimeException(e);}});}
    }
    static void naturalTimestamp()throws Exception{
        Path path=Files.createTempFile("raven-no-utime", ".jpg");
        File stage=new File(path.toString()){@Override public boolean setLastModified(long time){throw new AssertionError("Timestamp permission must not be required");}};
        long previous=stage.lastModified();BackgroundStore.writeChanged(stage,bytes("first image"),previous);
        require(stage.lastModified()!=previous&&text(stage).equals("first image"),"cache invalidation uses natural write timestamps");
        long future=System.currentTimeMillis()+86400000L;
        BackgroundStore.writeChanged(stage,bytes("replacement image"),future);
        require(stage.lastModified()<future&&text(stage).equals("replacement image"),"future clock stamp does not force future file metadata");
        Files.delete(path);
    }
    public static void main(String[] args)throws Exception{
        require(PhotoRules.dimensions(3840,2160)&&PhotoRules.dimensions(160,90),"bounded valid dimensions");
        for(int[] size:new int[][]{{0,0},{3841,2160},{3840,2161},{100,100},{Integer.MAX_VALUE,Integer.MAX_VALUE},{3840,100}})require(!PhotoRules.dimensions(size[0],size[1]),"invalid image dimensions rejected");
        require(!PhotoRules.jpeg(new byte[]{1,2,3,4}),"non JPEG rejected");require(!PhotoRules.jpeg(new byte[]{(byte)255,(byte)216,0,0}),"truncated JPEG rejected");
        naturalTimestamp();transaction();System.out.println("Photo policies: bounds, fixed destinations, atomic rollback/recovery, replacement cache invalidation and motion preservation passed");
    }
}
