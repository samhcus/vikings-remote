package us.samhc.vikingsremote;

/** Upload bounds shared by the HTTP gate and image decoder. */
public final class PhotoRules {
    public static final int MAX_BYTES=6*1024*1024;
    public static boolean dimensions(int width,int height){return width>=160&&height>=90&&width<=3840&&height<=2160&&(long)width*height<=8294400L&&(long)width*9==(long)height*16;}
    public static boolean jpeg(byte[] data){return data!=null&&data.length>=4&&data.length<=MAX_BYTES&&(data[0]&255)==255&&(data[1]&255)==216&&(data[data.length-2]&255)==255&&(data[data.length-1]&255)==217;}
    private PhotoRules(){}
}
