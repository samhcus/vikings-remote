package us.samhc.vikingsremote;

/** Contract/risk checks: hostile links, no raised quiet volume and stale alarms. */
public final class EveningTest {
    private static void require(boolean value,String name){if(!value)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception{
        TimerGuard guard=new TimerGuard();long stale=guard.current();
        java.util.concurrent.CountDownLatch paused=new java.util.concurrent.CountDownLatch(1),resume=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger sleeps=new java.util.concurrent.atomic.AtomicInteger();
        Thread callback=new Thread(()->{paused.countDown();try{resume.await();if(guard.begin(stale)){sleeps.incrementAndGet();guard.finish(stale);}}catch(InterruptedException e){throw new AssertionError(e);}});
        callback.start();paused.await();guard.change();resume.countDown();callback.join(2000);require(!callback.isAlive()&&sleeps.get()==0,"canceled or replaced callback cannot sleep TV after pause");
        long current=guard.current();require(guard.begin(current),"current timer dispatches");
        try{guard.change();throw new AssertionError("cancellation reported during irreversible dispatch");}catch(IllegalStateException expected){}
        guard.finish(current);guard.change();require(!guard.begin(current),"finished old generation stays invalid after replacement");
        long now=1700000000000L;
        require(EveningRules.deadline(now,0)==0,"cancel has no deadline");
        require(EveningRules.deadline(now,30)==now+1800000L,"timer uses absolute TV deadline");
        require(EveningRules.afterBoot(now-1,now)==0,"expired timer does not sleep TV on next boot");
        require(EveningRules.afterBoot(now+600000,now)==now+600000,"future timer survives restart");
        for(int invalid:new int[]{-1,2,120,Integer.MAX_VALUE}){try{EveningRules.deadline(now,invalid);throw new AssertionError("unbounded timer accepted");}catch(IllegalArgumentException expected){}}
        require(EveningRules.quietVolume(0,100)==0,"quiet mode does not raise silence");
        require(EveningRules.quietVolume(5,100)==5,"quiet mode does not raise already low volume");
        require(EveningRules.quietVolume(67,100)==12,"loud volume capped");
        require(EveningRules.quietVolume(10,15)==2,"cap respects a different hardware scale");
        String id="aqz-KE-bpKQ",canonical="https://www.youtube.com/watch?v="+id;
        for(String url:new String[]{canonical,"https://youtu.be/"+id+"?t=30","https://m.youtube.com/shorts/"+id,"https://www.youtube.com/live/"+id})require(VideoLinks.youtube(url).equals(canonical),"recognized video route");
        for(String url:new String[]{"http://127.0.0.1/","https://169.254.169.254/latest/meta-data/","javascript:alert(1)","intent://youtube.com/watch?v="+id,"https://youtube.com.attacker.invalid/watch?v="+id,"https://attacker@youtube.com/watch?v="+id,"https://youtube.com:8765/watch?v="+id,"https://youtube.com/watch?v="+id+"&v="+id,"https://youtube.com/watch?v=bad","https://youtube.com/watch?v="+id+"\r\nX-Test: yes"}){
            try{VideoLinks.youtube(url);throw new AssertionError("unsafe or ambiguous link accepted");}catch(IllegalArgumentException expected){}
        }
        String query="music & cats / 日本語 #?=+";
        String search=VideoLinks.youtubeSearch(query);java.net.URI searchUri=new java.net.URI(search);
        require(searchUri.getScheme().equals("https")&&searchUri.getHost().equals("www.youtube.com")&&searchUri.getPath().equals("/results")&&searchUri.getFragment()==null,"search destination is fixed");
        require(!searchUri.getRawQuery().substring("search_query=".length()).contains("&"),"query cannot add another parameter");
        require(java.net.URLDecoder.decode(searchUri.getRawQuery().substring("search_query=".length()),"UTF-8").equals(query),"search preserves encoded query including Unicode");
        require(VideoLinks.youtubeSearch("  NASA  ").endsWith("=NASA"),"search trims surrounding whitespace");
        for(String bad:new String[]{null,"","   ","line\nline","bad\rvalue","nul\u0000value",new String(new char[501]).replace('\0','x')}){
            try{VideoLinks.youtubeSearch(bad);throw new AssertionError("invalid search accepted");}catch(IllegalArgumentException expected){}
        }
        System.out.println("Evening policies: bounded persisted timers, quiet-volume safety and canonical YouTube allowlist passed");
    }
}
