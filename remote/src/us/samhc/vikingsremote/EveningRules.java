package us.samhc.vikingsremote;

/** Small, independently testable policy for bounded timer/volume changes. */
public final class EveningRules {
    private EveningRules(){}
    public static long deadline(long now,int minutes){
        if(minutes==0)return 0;
        if(minutes!=1&&minutes!=15&&minutes!=30&&minutes!=60&&minutes!=90)throw new IllegalArgumentException("Choose 15, 30, 60 or 90 minutes");
        return Math.addExact(now,minutes*60000L);
    }
    public static long afterBoot(long deadline,long now){return deadline>now&&deadline-now<=90*60000L?deadline:0;}
    public static int quietVolume(int current,int maximum){return Math.min(Math.max(0,current),Math.max(1,Math.round(maximum*.12f)));}
}
