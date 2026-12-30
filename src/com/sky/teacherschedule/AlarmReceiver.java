package com.sky.teacherschedule;
import android.app.*;
import android.content.*;
import android.os.Build;
import android.media.*;
import android.net.Uri;
public class AlarmReceiver extends BroadcastReceiver {
    public void onReceive(Context c,Intent i){
        Lang.init(c);
        if(i.getBooleanExtra("autobackup",false))return; // منبّه قديم: لا حفظ تلقائي
        if(i.getBooleanExtra("widgettick",false)){
            NextLessonWidget.updateAll(c);Notifier.scheduleWidgetTick(c);return;
        }
        if(i.hasExtra("mute")){ applyMute(c,i.getIntExtra("mute",0)==1); Notifier.scheduleAll(c); return; }
        int snd=Store.sound(c); if(snd<0||snd>2)snd=0;
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(i.hasExtra("bell")){ ringSchoolBell(c,i,nm); Notifier.scheduleAll(c); return; }
        // تنبيه الحصة/الاحتياطي هادئ: رنين خفيف بلا اهتزاز؛ الإشراف والفعاليات بالصوت المختار
        boolean calm=!i.getBooleanExtra("duty",false)&&!i.getBooleanExtra("event",false);
        String ch=calm?"lesson_calm_v711":"alerts_sound_v711_"+snd;
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel nc=new NotificationChannel(ch,
                Lang.tr(calm?"تنبيه الحصة الهادئ":"تنبيهات الجدول والإشراف"),
                calm?NotificationManager.IMPORTANCE_DEFAULT:NotificationManager.IMPORTANCE_HIGH);
            int[] raw={R.raw.alert_bell,R.raw.alert_chime,R.raw.alert_alarm};
            Uri uri=Uri.parse("android.resource://"+c.getPackageName()+"/"+(calm?R.raw.alert_chime:raw[snd]));
            nc.setSound(uri,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            nc.enableVibration(!calm);
            nm.createNotificationChannel(nc);
        }
        if(i.getBooleanExtra("duty",false)){
            int phase=i.getIntExtra("phase",1);
            String type=i.getStringExtra("type");if(type==null)type="بوابة";
            String title=phase==3?Lang.tr("🛡️ إشراف ")+Lang.tr(type)+Lang.tr(" اليوم")
                :Lang.tr(phase==1?"🚪 مشرف بوابة المدرسة اليوم":"🚪 إشراف البوابة عند الانصراف");
            String body=Lang.tr("بعد 10 دقائق — المشرف اليوم: ")+i.getStringExtra("teacher")+" — "+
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
             .setSound(Uri.parse("android.resource://"+c.getPackageName()+"/"+R.raw.alert_chime));
            b.addAction(android.R.drawable.ic_menu_agenda,Lang.tr("✓ سجّل حضور الفصل"),
                attendanceIntent(c,i.getStringExtra("classes"),i.getStringExtra("subject"),
                    i.getStringExtra("date")!=null?i.getStringExtra("date"):todayIso()));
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
             .setSound(Uri.parse("android.resource://"+c.getPackageName()+"/"+R.raw.alert_chime));
        b.addAction(android.R.drawable.ic_menu_agenda,Lang.tr("✓ سجّل حضور الفصل"),
            attendanceIntent(c,i.getStringExtra("classes"),i.getStringExtra("subject"),todayIso()));
        nm.notify((int)(i.getLongExtra("id",1)%100000000),b.build());
        Notifier.scheduleAll(c);
    }


    /** زر «سجّل حضور الفصل» في إشعار الحصة: يفتح تبويب الطلاب على الفصل واليوم والمادة جاهزين */
    static PendingIntent attendanceIntent(Context c,String classes,String subject,String date){
        String cls="";
        if(classes!=null){
            String[] parts=classes.trim().split("[,،/\\s]+");
            if(parts.length>0)cls=parts[0].trim();}
        Intent open=new Intent(c,MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("widgetTab",4);
        open.putExtra("attendanceClass",cls);
        if(date!=null&&date.matches("\\d{4}-\\d{2}-\\d{2}"))open.putExtra("attendanceDate",date);
        if(subject!=null)open.putExtra("attendanceSubject",Subjects.display(subject));
        return PendingIntent.getActivity(c,(int)(System.currentTimeMillis()%100000000),open,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static String todayIso(){
        return new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US).format(new java.util.Date());
    }
    /** جرس مدرسي عند بداية/نهاية حصة المعلم المحدد في «من أنا» فقط */
    void ringSchoolBell(Context c,Intent i,NotificationManager nm){
        String me=Store.myTeacher(c).trim();
        String teacher=i.getStringExtra("teacher");
        if(!Store.schoolBell(c)||me.isEmpty()||teacher==null||!me.equalsIgnoreCase(teacher.trim()))return;
        int phase=i.getIntExtra("bell",1);
        String ch="school_bell_v711";
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel nc=new NotificationChannel(ch,Lang.tr("جرس المدرسة"),NotificationManager.IMPORTANCE_HIGH);
            nc.setSound(null,null);nc.enableVibration(true);
            nm.createNotificationChannel(nc);
        }
        String title=Lang.tr(phase==1?"🔔 بدأت الحصة — جرس المدرسة":"🔔 انتهت الحصة — جرس المدرسة");
        String body=teacher+" — "+Subjects.display(i.getStringExtra("subject"))+
            Lang.tr(" — الفصول: ")+i.getStringExtra("classes")+" — "+
            Store.fmt(i.getIntExtra("start",0))+"–"+Store.fmt(i.getIntExtra("end",0));
        Intent open=new Intent(c,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,ch):new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body)
         .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi);
        if(phase==1)b.addAction(android.R.drawable.ic_menu_agenda,Lang.tr("✓ سجّل حضور الفصل"),
            attendanceIntent(c,i.getStringExtra("classes"),i.getStringExtra("subject"),todayIso()));
        nm.notify((int)((i.getLongExtra("id",1)^0xbe11^phase)%100000000),b.build());
        // تشغيل الجرس نفسه بصوت المنبه حتى يُسمع بوضوح
        final PendingResult pr=goAsync();
        try{
            android.content.res.AssetFileDescriptor afd=c.getResources().openRawResourceFd(R.raw.school_bell);
            final MediaPlayer mp=new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength());afd.close();
            mp.setOnCompletionListener(m->{m.release();pr.finish();});
            mp.setOnErrorListener((m,w,e)->{m.release();pr.finish();return true;});
            mp.prepare();mp.start();
        }catch(Exception ex){pr.finish();}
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
