package com.xyu.music;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/** A bounded, session-token protected local receiver. Only runs while the activity is visible. */
public class UploadServer implements AutoCloseable {
    private final Context context; private final Runnable changed,edited; private final ServerSocket server;
    private final ExecutorService workers=Executors.newFixedThreadPool(2);
    private final Set<Socket> clients=ConcurrentHashMap.newKeySet();
    private final LocalUploadName localName;
    private final ReentrantReadWriteLock archiveLock=new ReentrantReadWriteLock();
    public final String token=Integer.toString(1000+new SecureRandom().nextInt(9000));
    public UploadServer(Context c,Runnable changed)throws IOException{this(c,changed,()->{});}
    public UploadServer(Context c,Runnable changed,Runnable addressChanged)throws IOException{this(c,changed,addressChanged,changed);}
    public UploadServer(Context c,Runnable changed,Runnable addressChanged,Runnable edited)throws IOException{
        this.edited=edited;context=c;this.changed=changed;server=new ServerSocket(8080);server.setSoTimeout(1000);
        Thread accept=new Thread(()->{while(!server.isClosed())try{Socket s=server.accept();s.setSoTimeout(30000);if(clients.size()>=16){s.close();continue;}clients.add(s);workers.execute(()->handle(s));}catch(IOException ignored){}},"music-upload");accept.setDaemon(true);accept.start();
        localName=new LocalUploadName(c,addressChanged);
    }
    public String url(){String host=localName.hostname();return host==null?ipUrl():"http://"+host+":8080/"+token;}
    public String ipUrl(){String ip=address();return ip==null?I18n.t("网络已断开"):"http://"+ip+":8080/"+token;}
    public String nameStatus(){return localName.status();}
    public static String address(){try{List<NetworkInterface> interfaces=Collections.list(NetworkInterface.getNetworkInterfaces());interfaces.sort(Comparator.comparingInt(n->n.getName().startsWith("wlan")||n.getName().startsWith("wifi")?0:1));for(NetworkInterface n:interfaces){if(!n.isUp()||n.isLoopback())continue;String name=n.getName();if(!(name.startsWith("wlan")||name.startsWith("wifi")||name.startsWith("eth")||name.startsWith("ap")))continue;for(InetAddress address:Collections.list(n.getInetAddresses()))if(address instanceof Inet4Address&&address.isSiteLocalAddress())return address.getHostAddress();}}catch(Exception ignored){}return null;}
    private static String line(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();int ch;while((ch=in.read())!=-1){if(ch=='\n')return b.toString("UTF-8").replace("\r","");if(b.size()>=8192)throw new IOException("Header too long");b.write(ch);}throw new EOFException();}
    private void handle(Socket s){File temp=null;Lock operationLock=null;boolean locked=false;try(Socket socket=s){InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=s.getOutputStream();String[] request=line(in).split(" ");if(request.length!=3)return;
        Map<String,String> headers=new HashMap<>();int headerBytes=0;for(String h;(h=line(in)).length()>0;){headerBytes+=h.length();if(headerBytes>16384)throw new IOException("Headers too long");int p=h.indexOf(':');if(p>0)headers.put(h.substring(0,p).toLowerCase(Locale.ROOT),h.substring(p+1).trim());}
        URI uri=URI.create(request[1]);String prefix="/"+token,rawPath=uri.getRawPath();boolean authorized=uri.getRawQuery()==null&&rawPath!=null&&(rawPath.equals(prefix)||rawPath.startsWith(prefix+"/"));
        if(!authorized){respond(out,403,"text/plain; charset=utf-8",I18n.t("连接已过期，请使用手机上显示的完整地址。").getBytes(StandardCharsets.UTF_8));return;}
        String path=rawPath.substring(prefix.length());if(path.isEmpty())path="/";
        if("GET".equals(request[0])&&"/".equals(path)){try(InputStream asset=context.getAssets().open(I18n.webAsset())){respond(out,200,"text/html; charset=utf-8",read(asset));}return;}
        String origin=headers.get("origin"),host=headers.get("host");if(origin!=null&&!origin.equals("http://"+host)){respond(out,403,"text/plain",new byte[0]);return;}
        boolean archive=path.equals("/backup")||path.equals("/restore");
        operationLock=archive?archiveLock.writeLock():archiveLock.readLock();locked=operationLock.tryLock();
        if(!locked){respond(out,409,"text/plain; charset=utf-8",I18n.t("备份或恢复正在进行，请稍后重试").getBytes(StandardCharsets.UTF_8));return;}
        if("GET".equals(request[0])&&"/backup".equals(path)){
            out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=XYU-Music-backup.zip\r\nTransfer-Encoding: chunked\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            ChunkedOutput chunks=new ChunkedOutput(out);BufferedOutputStream stream=new BufferedOutputStream(chunks,65536);
            LibraryArchive.write(context,stream,new MusicStore(context).backup());stream.flush();chunks.finish();return;
        }
        if("PUT".equals(request[0])&&"/restore".equals(path)){
            long size;try{size=Long.parseLong(headers.getOrDefault("content-length","-1"));}catch(NumberFormatException e){size=-1;}
            if(size<=0||size>1024L*1024*1024*1024||headers.containsKey("transfer-encoding")){respond(out,413,"text/plain; charset=utf-8",I18n.t("备份文件超过大小限制").getBytes(StandardCharsets.UTF_8));return;}
            try{LibraryArchive.read(context,new RequestBody(in,size));edited.run();respond(out,200,"application/json", "{\"restored\":true}".getBytes(StandardCharsets.UTF_8));}
            catch(Exception e){respond(out,400,"text/plain; charset=utf-8",(I18n.t("恢复失败：")+(e.getMessage()==null?I18n.t("请检查文件和存储空间"):e.getMessage())).getBytes(StandardCharsets.UTF_8));}return;
        }
        if("GET".equals(request[0])&&"/library".equals(path)){respond(out,200,"application/json; charset=utf-8",WebLibrary.list(context).toString().getBytes(StandardCharsets.UTF_8));return;}
        if(path.startsWith("/tracks/")){
            String[] parts=path.split("/",-1);if(parts.length<3||parts.length>4){respond(out,404,"text/plain",new byte[0]);return;}
            File song;try{song=WebLibrary.file(context,parts[2]);}catch(IOException e){respond(out,404,"text/plain; charset=utf-8",I18n.t("歌曲不存在，请刷新列表").getBytes(StandardCharsets.UTF_8));return;}
            if("GET".equals(request[0])&&parts.length==4&&parts[3].equals("cover")){
                android.graphics.Bitmap cover=Track.fromFile(song).artwork(context);if(cover==null){respond(out,404,"text/plain",new byte[0]);return;}
                try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();cover.compress(android.graphics.Bitmap.CompressFormat.PNG,100,bytes);respond(out,200,"image/png",bytes.toByteArray());}finally{cover.recycle();}return;
            }
            if("PUT".equals(request[0])&&parts.length==3){
                try{long size=Long.parseLong(headers.getOrDefault("content-length","-1"));if(size<=0||size>8*1024*1024){respond(out,413,"text/plain; charset=utf-8",I18n.t("编辑内容或封面过大").getBytes(StandardCharsets.UTF_8));return;}
                    byte[] data=new byte[(int)size];new DataInputStream(in).readFully(data);
                    org.json.JSONObject result=WebLibrary.edit(context,song,new org.json.JSONObject(new String(data,StandardCharsets.UTF_8)));
                    edited.run();respond(out,200,"application/json; charset=utf-8",result.toString().getBytes(StandardCharsets.UTF_8));
                }catch(org.json.JSONException|IllegalArgumentException e){respond(out,400,"text/plain; charset=utf-8",(I18n.t("无法保存：")+e.getMessage()).getBytes(StandardCharsets.UTF_8));}
                catch(IOException e){respond(out,500,"text/plain; charset=utf-8",I18n.t("保存失败，请检查手机存储空间后重试").getBytes(StandardCharsets.UTF_8));}return;
            }
            respond(out,404,"text/plain",new byte[0]);return;
        }
        if(!"PUT".equals(request[0])||!"/upload".equals(path)){respond(out,404,"text/plain",new byte[0]);return;}

        long length;try{length=Long.parseLong(headers.getOrDefault("content-length","-1"));}catch(Exception e){length=-1;}
        if(length<=0||length>300L*1024*1024){respond(out,413,"text/plain; charset=utf-8",I18n.t("每个文件需小于 300 MB").getBytes(StandardCharsets.UTF_8));return;}
        String name=URLDecoder.decode(headers.getOrDefault("x-file-name","music.mp3"),"UTF-8").replaceAll("[\\\\/\r\n\u0000]","_");
        if(name.length()>150)name=name.substring(name.length()-150);
        if(!name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|flac|wav|m4a|aac|ogg|opus)")){respond(out,415,"text/plain; charset=utf-8",I18n.t("请选择支持的音乐格式").getBytes(StandardCharsets.UTF_8));return;}
        File dir=Track.directory(context);if(dir.getUsableSpace()<length+10L*1024*1024){respond(out,507,"text/plain; charset=utf-8",I18n.t("手机存储空间不足").getBytes(StandardCharsets.UTF_8));return;}
        temp=new File(dir,UUID.randomUUID()+".part");try(OutputStream file=new FileOutputStream(temp)){byte[] buf=new byte[65536];long left=length;while(left>0){int n=in.read(buf,0,(int)Math.min(left,buf.length));if(n<0)throw new EOFException();file.write(buf,0,n);left-=n;}}
        try{Track.fromFile(temp);}catch(Exception e){respond(out,415,"text/plain; charset=utf-8",I18n.t("无法识别音频，请检查文件是否完整").getBytes(StandardCharsets.UTF_8));return;}
        File dest=new File(dir,UUID.randomUUID()+"_"+name);if(!temp.renameTo(dest))throw new IOException(I18n.t("保存失败"));changed.run();respond(out,201,"text/plain; charset=utf-8",I18n.t("已存入 App 音乐文件夹").getBytes(StandardCharsets.UTF_8));
    }catch(Exception ignored){}finally{if(locked)operationLock.unlock();clients.remove(s);if(temp!=null)temp.delete();}}
    private static final class RequestBody extends FilterInputStream {
        private long remaining;
        RequestBody(InputStream in,long length){super(in);remaining=length;}
        @Override public int read()throws IOException{byte[] b=new byte[1];return read(b,0,1)==-1?-1:b[0]&255;}
        @Override public int read(byte[] b,int offset,int length)throws IOException{
            if(length==0)return 0;if(remaining==0)return -1;
            int n=in.read(b,offset,(int)Math.min(length,remaining));if(n<0)throw new EOFException("Incomplete backup upload");remaining-=n;return n;
        }
        @Override public void close(){} // The socket remains open for the response.
    }
    private static final class ChunkedOutput extends OutputStream {
        private final OutputStream out;
        ChunkedOutput(OutputStream out){this.out=out;}
        @Override public void write(int value)throws IOException{write(new byte[]{(byte)value});}
        @Override public void write(byte[] data,int offset,int length)throws IOException{
            if(length==0)return;out.write((Integer.toHexString(length)+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(data,offset,length);out.write(new byte[]{13,10});
        }
        void finish()throws IOException{out.write("0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));out.flush();}
    }
    private static byte[] read(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);return out.toByteArray();}
    private static void respond(OutputStream out,int status,String type,byte[] body)throws IOException{out.write(("HTTP/1.1 "+status+" "+(status<300?"OK":"Error")+"\r\nContent-Type: "+type+"\r\nContent-Length: "+body.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src 'self' blob: data:; form-action 'none'; frame-ancestors 'none'\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(body);out.flush();}
    public void close(){localName.close();try{server.close();}catch(IOException ignored){}for(Socket s:clients)try{s.close();}catch(IOException ignored){}workers.shutdownNow();}
}
