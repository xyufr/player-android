package com.xyu.music;

import android.content.Context;
import android.net.wifi.WifiManager;
import java.net.InetAddress;
import java.util.concurrent.*;
import javax.jmdns.JmDNS;
import javax.jmdns.impl.JmDNSImpl;
import javax.jmdns.ServiceInfo;

/** Advertise a real .local hostname only during an active upload session. */
final class LocalUploadName implements AutoCloseable {
    private final Context context;
    private final Runnable changed;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private JmDNS dns;
    private WifiManager.MulticastLock lock;
    private String boundAddress;
    private volatile String hostname;
    private volatile String status=I18n.t("正在启用 localmusic.local…");
    private volatile boolean closed;
    LocalUploadName(Context context,Runnable changed){this.context=context.getApplicationContext();this.changed=changed;worker.scheduleWithFixedDelay(this::refresh,0,1,TimeUnit.SECONDS);}
    String hostname(){return hostname;}
    String status(){return status;}
    private void publish(String name,String message){if(closed)return;if(!java.util.Objects.equals(hostname,name)||!status.equals(message)){hostname=name;status=message;changed.run();}}
    private void refresh(){
        if(closed)return;
        String address=UploadServer.address();
        if(!java.util.Objects.equals(address,boundAddress)){
            publish(null,I18n.t("正在启用 localmusic.local…"));release();boundAddress=address;
            if(address==null){publish(null,I18n.t("请连接 Wi-Fi 后重新开启上传"));return;}
            try{
                WifiManager wifi=(WifiManager)context.getSystemService(Context.WIFI_SERVICE);
                if(wifi!=null){lock=wifi.createMulticastLock("xyu-music-upload");lock.setReferenceCounted(false);lock.acquire();}
                dns=JmDNS.create(InetAddress.getByName(address),"localmusic");
                // Never advertise the secret token in multicast TXT records.
                dns.registerService(ServiceInfo.create("_http._tcp.local.","Local Music Upload",8080,"path=/"));
            }catch(Exception e){release();publish(null,I18n.t("当前网络无法启用单词地址，请使用备用 IP 地址"));return;}
        }
        if(dns!=null&&!closed){if(!((JmDNSImpl)dns).isAnnounced()){publish(null,I18n.t("正在启用 localmusic.local…"));return;}String name=dns.getHostName();if(name.endsWith("."))name=name.substring(0,name.length()-1);publish(name,I18n.t("单词地址已就绪；请在同一 Wi-Fi 下打开"));}
    }
    private void release(){if(dns!=null){try{dns.close();}catch(Exception ignored){}dns=null;}if(lock!=null){try{if(lock.isHeld())lock.release();}catch(RuntimeException ignored){}lock=null;}}
    @Override public void close(){if(closed)return;closed=true;hostname=null;worker.execute(this::release);worker.shutdown();}
}
