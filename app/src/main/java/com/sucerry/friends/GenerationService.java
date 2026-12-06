package com.sucerry.friends;

import android.app.*;
import android.content.*;
import android.os.*;
import android.content.pm.ServiceInfo;

/** Bounded, opt-in support for a user-started generation. Does not host the WebView. */
public final class GenerationService extends Service {
    private static final String CHANNEL="sucerry_generation_support_v1";
    private static final int ID=41;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock lock;
    private final Runnable expire=()->stopSelf();
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(lock!=null&&lock.isHeld())return START_NOT_STICKY;
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            NotificationChannel c=new NotificationChannel(CHANNEL,"생성 유지 (시험)",NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);c.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);nm.createNotificationChannel(c);
            PendingIntent open=PendingIntent.getActivity(this,41,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_sucerry_notification).setContentTitle("SUCERRY").setContentText("작업 진행 중").setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_SERVICE).build();
            if(Build.VERSION.SDK_INT>=34)startForeground(ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);else startForeground(ID,n);
            PowerManager pm=getSystemService(PowerManager.class);lock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"SUCERRY:activeGeneration");lock.setReferenceCounted(false);lock.acquire(15*60*1000L);
            handler.postDelayed(expire,15*60*1000L);
        }catch(RuntimeException e){stopSelf();}
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);if(lock!=null&&lock.isHeld())lock.release();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
