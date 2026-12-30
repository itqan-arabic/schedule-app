package com.sky.teacherschedule;
import android.app.*;
import android.content.*;
import android.os.Build;
import android.media.*;
import android.net.Uri;
public class AlarmReceiver extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        Lang.init(c);
        if(i.hasExtra("mute")){ applyMute(c,i.getIntExtra("mute",0)==1); Notifier.scheduleAll(c); return; }
        int snd=Store.sound(c); if(snd<0||snd>2)snd=0;
        String ch="alerts_sound_"+snd;
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel nc=new NotificationChannel(ch,Lang.tr("تنبيهات الجدول والإشراف"),NotificationManager.IMPORTANCE_HIGH);
            int[] raw={R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm};
            Uri uri=Uri.parse("android.resource://"+c.getPackageName()+"/"+raw[snd]);
            nc.setSound(uri,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            nc.enableVibration(true);
            nm.createNotificationChannel(nc);
        }
        if(i.getBooleanExtra("duty",false)){
            int phase=i.getIntExtra("phase",1);
            String type=i.getStringExtra("type");if(type==null)type="بوابة";
            String title=phase==3?Lang.tr("🛡️ إشراف ")+Lang.tr(type)+Lang.tr(" اليوم")
                :Lang.tr(phase==1?"🚪 مشرف بوابة المدرسة اليوم":"🚪 إشراف البوابة عند الانصراف");
            String body=Lang.tr("المشرف اليوم: ")+i.getStringExtra("teacher")+" — "+
                (phase==3?Store.fmt(i.getIntExtra("start",0))+"–"+Store.fmt(i.getIntExtra("end",0))
                :Lang.tr(phase==1?"إشراف الصباح 6:15–7:00، وإشراف الانصراف من 12:15 حتى مغادرة كل الطلاب"
                         :"إشراف الانصراف يبدأ 12:15 حتى مغادرة كل الطلاب"));
            Intent open=new Intent(c,MainActivity.class);
            PendingIntent pi=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
             .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi)
             .setSound(Uri.parse("android.resource://"+c.getPackageName()+"/"+new int[]{R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm}[snd]));
            nm.notify((int)(i.getLongExtra("id",1)%100000000),b.build());
            Notifier.scheduleAll(c);
            return;
        }
        if(i.getBooleanExtra("event",false)){
            String kind=i.getStringExtra("kind");
            String title=(kind==null?"":Lang.tr(kind)+" — ")+i.getStringExtra("title");
            String body=i.getStringExtra("date")+
                (i.getStringExtra("notes")==null||i.getStringExtra("notes").isEmpty()?"":" — "+i.getStringExtra("notes"));
            Intent open=new Intent(c,MainActivity.class);
            PendingIntent pi=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
             .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi)
             .setSound(Uri.parse("android.resource://"+c.getPackageName()+"/"+new int[]{R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm}[snd]));
            nm.notify((int)((i.getLongExtra("id",1)^0xe7e7)%100000000),b.build());
            Notifier.scheduleAll(c);
            return;
        }
        if(i.getBooleanExtra("cover",false)){
            int lead=i.getIntExtra("lead",5);
            String kind=i.getStringExtra("kind");
            String title=Lang.tr("حصة ")+(kind==null?"":Lang.tr(kind))+
                (lead==0?Lang.tr(" بدأت الآن"):Lang.tr(" بعد ")+lead+Lang.tr(" دقائق"));
            String with=i.getStringExtra("withTeacher");
            String body=i.getStringExtra("teacher")+" — "+Subjects.display(i.getStringExtra("subject"))+
                Lang.tr(" — الفصول: ")+i.getStringExtra("classes")+" — "+Store.fmt(i.getIntExtra("start",0))+
                (with!=null&&!with.isEmpty()?Lang.tr(" — مع: ")+with:"");
            Intent open=new Intent(c,MainActivity.class);
            PendingIntent pi=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
             .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi)
             .setSound(Uri.parse("android.resource://"+c.getPackageName()+"/"+new int[]{R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm}[snd]));
            nm.notify((int)((i.getLongExtra("id",1)^0x5eed)%100000000),b.build());
            Notifier.scheduleAll(c);
            return;
        }
        int lead=i.getIntExtra("lead",5);
        String title=lead==0?Lang.tr("بدأت الحصة الآن"):Lang.tr("حصة بعد ")+lead+Lang.tr(" دقائق");
        String body=i.getStringExtra("teacher")+" — "+Subjects.display(i.getStringExtra("subject"))+Lang.tr(" — الفصول: ")+i.getStringExtra("classes")+" — "+Store.fmt(i.getIntExtra("start",0));
        Intent open=new Intent(c,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
         .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi)
             .setSound(Uri.parse("android.resource://"+c.getPackageName()+"/"+new int[]{R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm}[snd]));
        nm.notify((int)(i.getLongExtra("id",1)%100000000),b.build());
        Notifier.scheduleAll(c);
    }
    /** كتم/إرجاع الصوت: DND إن أُذن، وإلا وضع الاهتزاز مع حفظ السابق */
    static void applyMute(Context c,boolean mute){
        try{
            NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
            AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
            android.content.SharedPreferences sp=c.getSharedPreferences("schedule",Context.MODE_PRIVATE);
            if(Build.VERSION.SDK_INT>=23&&nm.isNotificationPolicyAccessGranted()){
                nm.setInterruptionFilter(mute?NotificationManager.INTERRUPTION_FILTER_PRIORITY
                                             :NotificationManager.INTERRUPTION_FILTER_ALL);
                return;
            }
            if(mute){
                sp.edit().putInt("prevRinger",am.getRingerMode()).apply();
                am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
            }else{
                am.setRingerMode(sp.getInt("prevRinger",AudioManager.RINGER_MODE_NORMAL));
            }
        }catch(Exception ignored){}
    }
}
