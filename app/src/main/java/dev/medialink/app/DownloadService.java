package dev.medialink.app;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.CancellationException;

public class DownloadService extends Service {
    static final String PREFS="medialink", CHANNEL="transfers";
    static volatile boolean active=false;
    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;
    private Thread worker;
    private SharedPreferences prefs;
    private int notificationId=10;

    @Override public void onCreate() {
        super.onCreate();
        prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Media downloads",NotificationManager.IMPORTANCE_LOW));
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null && "cancel".equals(intent.getAction())) { cancel(); if(worker==null) stopSelf(); return START_NOT_STICKY; }
        if(worker!=null) return START_NOT_STICKY;
        cancelled=false; active=true;
        startForeground(notificationId,notification("Preparing download",0));
        worker=new Thread(this::runJob,"MediaLink-download");
        worker.start();
        return START_NOT_STICKY;
    }
    private void cancel() { cancelled=true; if(worker!=null) worker.interrupt(); }
    @Override public void onDestroy(){cancel();super.onDestroy();}
    @Override public void onTimeout(int startId,int fgsType){cancel();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    void check(){if(cancelled || Thread.currentThread().isInterrupted()) throw new CancellationException();}
    Notification notification(String status,int progress) {
        PendingIntent launch=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,DownloadService.class).setAction("cancel"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("MediaLink").setContentText(status).setContentIntent(launch)
                .setOnlyAlertOnce(true).setOngoing(true).setProgress(100,Math.max(0,progress),progress<0)
                .addAction(new Notification.Action.Builder(null,"Cancel",stop).build()).build();
    }
    void status(String s,int progress) {
        prefs.edit().putString("status",s).putInt("progress",progress).apply();
        getSystemService(NotificationManager.class).notify(notificationId,notification(s,progress));
    }
    void cleanupPending() {
        String pending=prefs.getString("pending","");
        if(!pending.isEmpty()){
            Uri uri=Uri.parse(pending);
            boolean unpublished=false;
            try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{MediaStore.MediaColumns.IS_PENDING},null,null,null)){
                unpublished=cursor!=null && cursor.moveToFirst() && cursor.getInt(0)==1;
            }
            if(unpublished)getContentResolver().delete(uri,null,null);
            prefs.edit().remove("pending").commit();
        }
    }
    void runJob() {
        String result="Download failed."; int progress=0;
        try {
            cleanupPending();
            List<MediaRules.Candidate> sources=MediaRules.candidates(prefs.getString("sources",""),prefs.getInt("quality",0));
            long rate=prefs.getInt("limit",0)*1024L;
            String title=prefs.getString("title","Media");
            Exception failure=null;
            for(MediaRules.Candidate source:sources) {
                check();
                try {
                    String name=download(source,title,rate);
                    result="Saved: "+name;progress=100;failure=null;break;
                } catch(CancellationException e){throw e;}
                  catch(Exception e){ check(); failure=e; status("Source unavailable. Trying next source…",0); }
            }
            if(failure!=null) throw failure;
        } catch(CancellationException e){result="Cancelled. Retry to start again.";}
          catch(Exception e){result="Download failed: "+(e instanceof IllegalArgumentException?e.getMessage():e instanceof IOException?"Network, media or storage error.":"Unable to save media.")+" Retry when ready.";}
        finally {
            try {cleanupPending();}catch(Exception ignored){}
            prefs.edit().putString("status",result).putInt("progress",progress).putBoolean("running",false).commit();
            active=false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }
    private HttpURLConnection open(URI source) throws IOException {
        URI current=source;
        for(int i=0;i<6;i++){
            check();
            HttpURLConnection c=(HttpURLConnection)current.toURL().openConnection();
            connection=c;
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(10000);
            c.setRequestProperty("Accept-Encoding","identity");
            int code=c.getResponseCode();
            if(code>=300 && code<400) {
                String next=c.getHeaderField("Location"); c.disconnect();connection=null;
                if(next==null) throw new IOException("Missing redirect");
                current=MediaRules.direct(current.resolve(next).toString());continue;
            }
            if(code!=200){c.disconnect();connection=null;throw new IOException("HTTP "+code);}
            return c;
        }
        throw new IOException("Too many redirects");
    }
    private String download(MediaRules.Candidate source,String title,long rate) throws Exception {
        Uri dest=null;boolean complete=false;
        try {
            HttpURLConnection c=open(source.uri);
            String mime=c.getContentType();
            if(mime==null) throw new IOException("Missing media type");
            mime=mime.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
            String ext=MediaRules.extension(mime);
            String name=MediaRules.filename(title,ext);
            long expected=c.getContentLengthLong();
            boolean audio=mime.startsWith("audio/");
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
            values.put(MediaStore.MediaColumns.MIME_TYPE,mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,audio?Environment.DIRECTORY_MUSIC:Environment.DIRECTORY_MOVIES);
            values.put(MediaStore.MediaColumns.IS_PENDING,1);
            check();
            dest=getContentResolver().insert(audio?MediaStore.Audio.Media.EXTERNAL_CONTENT_URI:MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
            if(dest==null) throw new IOException("Storage unavailable");
            if(!prefs.edit().putString("pending",dest.toString()).commit()) throw new IOException("Cannot save recovery state");
            long total=0, started=SystemClock.elapsedRealtime(), last=0;
            byte[] buffer=new byte[16384];
            try(InputStream in=c.getInputStream(); OutputStream out=getContentResolver().openOutputStream(dest,"w")){
                if(out==null)throw new IOException("Storage unavailable");
                int n;
                while((n=in.read(buffer))!=-1){
                    check();out.write(buffer,0,n);total+=n;
                    if(rate>0){
                        long target=total*1000L/rate;
                        while(true){
                            long remaining=target-(SystemClock.elapsedRealtime()-started);
                            if(remaining<=0)break;
                            check();Thread.sleep(Math.min(200,remaining));
                        }
                    }
                    long now=SystemClock.elapsedRealtime();
                    if(now-last>=400){
                        status("Downloading • "+(total/1024)+" KiB",expected>0?(int)Math.min(99,total*100.0/expected):-1);last=now;
                    }
                }
                out.flush();
            }
            check();
            if(total==0 || (expected>=0 && total!=expected)) throw new IOException("Incomplete file");
            values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(getContentResolver().update(dest,values,null,null)!=1)throw new IOException("Cannot publish media");
            complete=true;
            prefs.edit().remove("pending").commit();
            try(android.database.Cursor cursor=getContentResolver().query(dest,new String[]{MediaStore.MediaColumns.DISPLAY_NAME},null,null,null)){
                if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
            }catch(Exception ignored){}
            return name;
        } finally {
            HttpURLConnection c=connection;connection=null;if(c!=null)c.disconnect();
            if(!complete && dest!=null){getContentResolver().delete(dest,null,null);prefs.edit().remove("pending").commit();}
        }
    }
}
