package us.samhc.vikingsremote;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Fixed background files only. Staging, rollback and crash recovery keep a failed write reversible. */
final class BackgroundStore {
    interface Mover {void move(File from,File to)throws IOException;}
    private final File home,own,journal,journalStage;
    private final File[] targets;
    private final Mover mover;
    BackgroundStore(File home,File own,File privateDir)throws IOException{this(home,own,privateDir,(a,b)->{if(!a.renameTo(b))throw new IOException("Background rename failed");});}
    BackgroundStore(File home,File own,File privateDir,Mover mover)throws IOException{
        this.home=home;this.own=own;this.mover=mover;
        if(!own.isDirectory()&&!own.mkdirs())throw new IOException("Background folder unavailable");
        if(!privateDir.isDirectory()&&!privateDir.mkdirs())throw new IOException("Private folder unavailable");
        journal=new File(privateDir,"background.pending");journalStage=new File(privateDir,"background.pending-stage");
        targets=new File[]{new File(own,"user-background.jpg"),new File(home,"wallpaper.jpg"),new File(home,"home.conf"),new File(own,"background.selection")};
        recover();
    }
    private File stage(int i){return new File(targets[i].getParentFile(),targets[i].getName()+".raven-stage");}
    private File backup(int i){return new File(targets[i].getParentFile(),targets[i].getName()+".raven-backup");}
    static byte[] read(File file,int max)throws IOException{
        if(file.length()>max)throw new IOException("Background file exceeds bounds");
        try(InputStream in=new FileInputStream(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Background file exceeds bounds");out.write(buf,0,n);}return out.toByteArray();
        }
    }
    private static void write(File file,byte[] bytes)throws IOException{try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);out.getFD().sync();}}
    // Fire OS's emulated storage allows writes but rejects setLastModified.
    // The launcher only needs a different cache key, not a timestamp in the future.
    static void writeChanged(File file,byte[] bytes,long previous)throws IOException{
        write(file,bytes);long started=System.nanoTime();
        while(file.lastModified()==previous){
            if(System.nanoTime()-started>=3500000000L)throw new IOException("Background timestamp did not advance");
            try{Thread.sleep(50);}catch(InterruptedException error){Thread.currentThread().interrupt();throw new IOException("Background save interrupted",error);}
            write(file,bytes);
        }
    }
    private static void remove(File file)throws IOException{if(file.exists()&&!file.delete())throw new IOException("Background cleanup failed");}
    synchronized void recover()throws IOException{
        if(journal.isFile()){
            String state=new String(read(journal,32),StandardCharsets.US_ASCII);int mask;
            try{mask=Integer.parseInt(state);}catch(NumberFormatException e){throw new IOException("Invalid background recovery state");}
            if(mask<0||mask>15)throw new IOException("Invalid background recovery state");
            for(int i=0;i<targets.length;i++){
                if((mask&(1<<i))==0)remove(targets[i]);
                else if(backup(i).isFile()){remove(targets[i]);if(!backup(i).renameTo(targets[i]))throw new IOException("Background recovery failed");}
                remove(stage(i));
            }
            remove(journal);
        }
        remove(journalStage);
        for(int i=0;i<targets.length;i++){remove(stage(i));remove(backup(i));}
    }
    synchronized String mode(){try{String s=selection();return s.startsWith("photo:")&&targets[0].isFile()?"photo":"motion";}catch(IOException e){return "motion";}}
    synchronized String revision(){try{String s=selection();int colon=s.indexOf(':');return colon<0?"":s.substring(colon+1);}catch(IOException e){return "";}}
    private String selection()throws IOException{return targets[3].isFile()?new String(read(targets[3],128),StandardCharsets.US_ASCII).trim():"";}
    File photo(){return targets[0];}
    static String sha(byte[] bytes){try{StringBuilder out=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))out.append(String.format(Locale.US,"%02x",b&255));return out.toString();}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
    static byte[] configuration(byte[] current,String mode)throws IOException{
        if(current.length>65536)throw new IOException("Launcher config too large");
        StringBuilder out=new StringBuilder();boolean background=false,rotate=false;
        for(String line:new String(current,StandardCharsets.UTF_8).split("\\r?\\n",-1)){
            String key=line.contains("=")?line.substring(0,line.indexOf('=')).trim():"";
            if(key.equals("background")){if(!background)out.append("background=").append(mode).append('\n');background=true;}
            else if(key.equals("rotate")){if(!rotate)out.append("rotate=off\n");rotate=true;}
            else out.append(line).append('\n');
        }
        if(!background)out.append("background=").append(mode).append('\n');if(!rotate)out.append("rotate=off\n");
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }
    synchronized void photo(byte[] jpeg)throws IOException{
        recover();byte[] conf=configuration(read(targets[2],65536),"image");
        commit(new byte[][]{jpeg,jpeg,conf,("photo:"+sha(jpeg)+"\n").getBytes(StandardCharsets.US_ASCII)});
    }
    synchronized void motion()throws IOException{
        recover();byte[] conf=configuration(read(targets[2],65536),"video");
        // Retain at most one private photo for replacement; no photo-read endpoint exists.
        commit(new byte[][]{targets[0].isFile()?read(targets[0],PhotoRules.MAX_BYTES):null,targets[1].isFile()?read(targets[1],PhotoRules.MAX_BYTES):null,conf,("motion:"+UUID.randomUUID()+"\n").getBytes(StandardCharsets.US_ASCII)});
    }
    private void commit(byte[][] values)throws IOException{
        int mask=0;
        try{
            for(int i=0;i<targets.length;i++){
                if(targets[i].exists()){if(!targets[i].isFile())throw new IOException("Unexpected background target");mask|=1<<i;}
                if(values[i]!=null){
                    if(i==1||i==2)writeChanged(stage(i),values[i],targets[i].lastModified());
                    else write(stage(i),values[i]);
                }
            }
            write(journalStage,Integer.toString(mask).getBytes(StandardCharsets.US_ASCII));
            if(!journalStage.renameTo(journal))throw new IOException("Background journal unavailable");
            for(int i=0;i<targets.length;i++){
                if(targets[i].exists())mover.move(targets[i],backup(i));
                if(values[i]!=null)mover.move(stage(i),targets[i]);
            }
            remove(journal); // Commit point. Orphan backups may now be cleaned without rollback.
        }catch(IOException|RuntimeException error){try{recover();}catch(IOException recovery){error.addSuppressed(recovery);}throw error;}
        for(int i=0;i<targets.length;i++){try{remove(stage(i));remove(backup(i));}catch(IOException ignored){/* next startup retries cleanup */}}
    }
}
