package com.xyu.music;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** Streaming HTTP backup checks, for the dedicated test emulator only. */
final class WebBackupChecks {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);}
    private static String line(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();for(int c;(c=in.read())!=-1;){if(c=='\n')return out.toString("UTF-8").replace("\r","");out.write(c);}throw new EOFException();}
    private static void copyBytes(InputStream in,OutputStream out,long count)throws IOException{byte[] b=new byte[65536];while(count>0){int n=in.read(b,0,(int)Math.min(count,b.length));if(n<0)throw new EOFException();out.write(b,0,n);count-=n;}}
    private static Map<String,String> request(String url,String method,File body,String origin,File download)throws IOException{
        URL u=new URL(url);try(Socket socket=new Socket(u.getHost(),u.getPort())){
            socket.setSoTimeout(30000);OutputStream out=socket.getOutputStream();
            String headers=method+" "+u.getPath()+" HTTP/1.1\r\nHost: "+u.getAuthority()+"\r\nConnection: close\r\n";
            if(origin!=null)headers+="Origin: "+origin+"\r\n";
            if(body!=null)headers+="Content-Length: "+body.length()+"\r\n";
            out.write((headers+"\r\n").getBytes(StandardCharsets.US_ASCII));
            if(body!=null)try(InputStream in=new FileInputStream(body)){copy(in,out);}out.flush();
            InputStream in=new BufferedInputStream(socket.getInputStream());Map<String,String> response=new HashMap<>();response.put("status",line(in).split(" ")[1]);
            for(String h;!(h=line(in)).isEmpty();){int colon=h.indexOf(':');response.put(h.substring(0,colon).toLowerCase(Locale.ROOT),h.substring(colon+1).trim());}
            if(download!=null)try(OutputStream file=new FileOutputStream(download)){
                if("chunked".equalsIgnoreCase(response.get("transfer-encoding"))){for(long n;(n=Long.parseLong(line(in),16))!=0;){copyBytes(in,file,n);check(line(in).isEmpty(),"Bad chunk ending");}check(line(in).isEmpty(),"Bad final chunk");}
                else copyBytes(in,file,Long.parseLong(response.get("content-length")));
            }
            return response;
        }
    }
    private static int restore(String url,File archive)throws IOException{return Integer.parseInt(request(url,"PUT",archive,null,null).get("status"));}
    static void run(Context context)throws Exception{
        MusicStore store=new MusicStore(context);String key="webBackupCheck",previous=store.value(key,null);
        File song=new File(Track.directory(context),UUID.randomUUID()+"_web-backup.wav");
        File archive=new File(context.getCacheDir(),"web-backup-test.zip"),invalid=new File(context.getCacheDir(),"web-backup-invalid.zip");
        ByteBuffer wav=ByteBuffer.allocate(16044).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(16036).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2).putShort((short)16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(16000);
        Files.write(song.toPath(),wav.array());store.put(key,"saved");
        try(UploadServer server=new UploadServer(context,()->{})){
            check(server.token.matches("[1-9][0-9]{3}"),"Expected a four-digit token");
            String base="http://127.0.0.1:8080/"+server.token;
            check("403".equals(request("http://127.0.0.1:8080/wrong/backup","GET",null,null,null).get("status")),"Backup accepted wrong token");
            check("403".equals(request(base+"/restore","PUT",null,"http://example.com",null).get("status")),"Cross-origin restore accepted");
            Map<String,String> download=request(base+"/backup","GET",null,null,archive);
            check("200".equals(download.get("status")),"Backup request failed");check("chunked".equalsIgnoreCase(download.get("transfer-encoding")),"Backup not streamed");check(download.get("content-disposition").contains("attachment"),"Not a browser download");
            try(ZipFile zip=new ZipFile(archive)){check(zip.getEntry("settings.json")!=null,"Missing settings");check(zip.getEntry("music/"+song.getName())!=null,"Missing music");}
            check(song.delete(),"Cannot prepare restore");store.put(key,"changed");
            check(restore(base+"/restore",archive)==200,"Restore failed");check(song.isFile(),"Missing restored song");check(Arrays.equals(wav.array(),Files.readAllBytes(song.toPath())),"Restored audio differs");check("saved".equals(store.value(key,"")),"Settings not restored");
            int count=Track.directory(context).list().length;check(restore(base+"/restore",archive)==200,"Repeat restore failed");check(count==Track.directory(context).list().length,"Repeat restore duplicated music");
            try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(invalid))){zip.putNextEntry(new ZipEntry("settings.json"));zip.write(("{\""+key+"\":\"invalid\"}").getBytes(StandardCharsets.UTF_8));zip.closeEntry();zip.putNextEntry(new ZipEntry("music/../escape.wav"));zip.write(wav.array());zip.closeEntry();}
            check(restore(base+"/restore",invalid)==400,"Traversal archive accepted");check("saved".equals(store.value(key,"")),"Invalid archive applied settings");
            // A truncated HTTP body must not apply even a complete ZIP prefix.
            store.put(key,"before-truncation");
            try(Socket socket=new Socket("127.0.0.1",8080)){
                socket.setSoTimeout(5000);OutputStream out=socket.getOutputStream();out.write(("PUT /"+server.token+"/restore HTTP/1.1\r\nHost: 127.0.0.1:8080\r\nContent-Length: "+(archive.length()+100)+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                try(InputStream in=new FileInputStream(archive)){copy(in,out);}out.flush();socket.shutdownOutput();
                check(new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8)).readLine().contains("400"),"Truncated body accepted");
            }
            check("before-truncation".equals(store.value(key,"")),"Truncated upload changed settings");
            File[] stages=context.getCacheDir().listFiles(f->f.getName().startsWith("restore-"));check(stages!=null&&stages.length==0,"Restore staging files leaked");
        }finally{song.delete();archive.delete();invalid.delete();if(previous==null)store.prefs.edit().remove(key).commit();else store.put(key,previous);}
    }
}
