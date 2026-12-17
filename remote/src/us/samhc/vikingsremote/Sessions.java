package us.samhc.vikingsremote;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;

/** Browser keys are opaque; only SHA-256 hashes and expiry times are persisted. */
public final class Sessions {
    public interface Store { Map<String,Long> load(); void save(Map<String,Long> values); }
    private final Store store;
    private final Map<String,Long> keys;
    private final SecureRandom random = new SecureRandom();
    private static final long TTL = 30L*24*60*60*1000;
    public Sessions(Store store) { this.store=store; this.keys=store.load(); }
    static String hash(String value) {
        try {
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8"));
            StringBuilder b=new StringBuilder(); for(byte x:bytes)b.append(String.format(Locale.US,"%02x",x&255));return b.toString();
        } catch(Exception e) { throw new IllegalStateException(e); }
    }
    public synchronized String issue() {
        long now=System.currentTimeMillis();keys.entrySet().removeIf(e->e.getValue()<now);
        if(keys.size()>=20)throw new IllegalStateException("Too many paired phones; reset pairing on the TV");
        byte[] bytes=new byte[32];random.nextBytes(bytes);StringBuilder token=new StringBuilder();
        for(byte x:bytes)token.append(String.format(Locale.US,"%02x",x&255));
        keys.put(hash(token.toString()),now+TTL);store.save(new HashMap<>(keys));return token.toString();
    }
    public synchronized boolean valid(String token) {
        if(token==null || !token.matches("[a-f0-9]{64}"))return false;
        Long expiry=keys.get(hash(token));return expiry!=null && expiry>System.currentTimeMillis();
    }
    public synchronized void forget(String token) {if(token!=null){keys.remove(hash(token));store.save(new HashMap<>(keys));}}
    public synchronized void clear(){keys.clear();store.save(new HashMap<>(keys));}
}
