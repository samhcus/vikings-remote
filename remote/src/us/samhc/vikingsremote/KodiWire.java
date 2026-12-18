package us.samhc.vikingsremote;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;

/** Fixed loopback transport. No caller-selected host, method or URL. */
final class KodiWire {
    static final int MAX_CHARS=1048576;
    static String frame(Reader reader)throws IOException{return frame(reader,System.nanoTime()+3000000000L);}
    static String frame(Reader reader,long deadline)throws IOException{
        StringBuilder out=new StringBuilder();boolean quoted=false,escaped=false;int depth=0;
        for(int consumed=0;consumed<MAX_CHARS;consumed++){
            if(System.nanoTime()>=deadline)throw new SocketTimeoutException();
            int next=reader.read();if(next<0)throw new EOFException("Incomplete Kodi reply");char c=(char)next;
            if(out.length()==0){if(Character.isWhitespace(c))continue;if(c!='{')throw new IOException("Invalid Kodi reply");}
            out.append(c);
            if(quoted){if(escaped)escaped=false;else if(c=='\\')escaped=true;else if(c=='"')quoted=false;}
            else if(c=='"')quoted=true;
            else if(c=='{'||c=='[')depth++;
            else if(c=='}'||c==']'){if(--depth==0)return out.toString();}
        }
        throw new IOException("Kodi reply too large");
    }
    static String request(String body,Predicate<String> reply)throws IOException{
        long deadline=System.nanoTime()+3000000000L;
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress("127.0.0.1",19091),250);
            socket.setSoTimeout(2500);
            socket.getOutputStream().write((body+"\n").getBytes(StandardCharsets.UTF_8));
            InputStream bounded=new FilterInputStream(socket.getInputStream()){
                private void budget()throws IOException{
                    long left=deadline-System.nanoTime();if(left<=0)throw new SocketTimeoutException();
                    socket.setSoTimeout((int)Math.max(1,left/1000000));
                }
                @Override public int read()throws IOException{budget();return in.read();}
                @Override public int read(byte[] b,int off,int len)throws IOException{budget();return in.read(b,off,len);}
            };
            Reader input=new BufferedReader(new InputStreamReader(bounded,StandardCharsets.UTF_8));
            for(int i=0;i<8;i++){
                long left=deadline-System.nanoTime();if(left<=0)throw new SocketTimeoutException();
                socket.setSoTimeout((int)Math.max(1,left/1000000));
                String value=frame(input,deadline);if(reply.test(value))return value;
            }
            throw new IOException("No matching Kodi reply");
        }
    }
}
