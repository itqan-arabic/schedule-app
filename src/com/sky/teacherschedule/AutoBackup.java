package com.sky.teacherschedule;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
/** نسخ احتياطي تلقائي أسبوعي إلى Downloads/Schedule مع الاحتفاظ بأحدث 4 نسخ فقط. */
public class AutoBackup {
    static final int KEEP=4;
    static final String PREFIX="schedule-auto-backup-";
    /** يستحق نسخة إن مرّ أسبوع على آخر نسخة تلقائية (أو لم تُعمل أبدًا) */
    public static boolean due(Context c){
        if(!Store.autoBackup(c))return false;
        long last=Store.lastAutoBackup(c);
        return last<=0||System.currentTimeMillis()-last>=7L*24*3600*1000;
    }
    /** ينفّذ النسخة الآن إن استحقت؛ يرجع true عند النجاح. يُستدعى من منبّه أسبوعي ومن فتح التطبيق. */
    public static synchronized boolean runIfDue(Context c){
        if(!due(c))return false;
        return runNow(c);
    }
    public static synchronized boolean runNow(Context c){
        try{
            String name=PREFIX+new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date())+".json";
            byte[] data=Store.exportJson(c).getBytes("UTF-8");
            boolean ok=Build.VERSION.SDK_INT>=29?writeMediaStore(c,name,data):writeLegacy(c,name,data);
            if(ok)Store.setLastAutoBackup(c,System.currentTimeMillis());
            return ok;
        }catch(Exception e){return false;}
    }
    static boolean writeMediaStore(Context c,String name,byte[] data)throws Exception{
        ContentResolver cr=c.getContentResolver();
        // احذف نسخة اليوم نفسها إن وُجدت حتى لا تتكرر بأسماء (1)
        try{
            cr.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                MediaStore.Downloads.DISPLAY_NAME+"=? AND "+MediaStore.Downloads.RELATIVE_PATH+" LIKE ?",
                new String[]{name,"Download/Schedule%"});
        }catch(Exception ignored){}
        ContentValues cv=new ContentValues();
        cv.put(MediaStore.Downloads.DISPLAY_NAME,name);
        cv.put(MediaStore.Downloads.MIME_TYPE,"application/json");
        cv.put(MediaStore.Downloads.RELATIVE_PATH,"Download/Schedule");
        cv.put(MediaStore.Downloads.IS_PENDING,1);
        Uri uri=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
        if(uri==null)return false;
        try(OutputStream out=cr.openOutputStream(uri)){out.write(data);}
        ContentValues done=new ContentValues();done.put(MediaStore.Downloads.IS_PENDING,0);
        cr.update(uri,done,null,null);
        pruneMediaStore(c);
        return true;
    }
    /** الاحتفاظ بأحدث KEEP نسخ تلقائية وحذف الأقدم */
    static void pruneMediaStore(Context c){
        try{
            ContentResolver cr=c.getContentResolver();
            List<Long> ids=new ArrayList<>();
            try(Cursor cur=cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Downloads._ID},
                    MediaStore.Downloads.DISPLAY_NAME+" LIKE ? AND "+MediaStore.Downloads.RELATIVE_PATH+" LIKE ?",
                    new String[]{PREFIX+"%","Download/Schedule%"},
                    MediaStore.Downloads.DATE_ADDED+" DESC")){
                if(cur!=null)while(cur.moveToNext())ids.add(cur.getLong(0));
            }
            for(int i=KEEP;i<ids.size();i++){
                try{cr.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ids.get(i)),null,null);}
                catch(Exception ignored){}
            }
        }catch(Exception ignored){}
    }
    /** أندرويد 9 وأقدم: مجلد التطبيق الخارجي Downloads/Schedule دون أذونات إضافية */
    static boolean writeLegacy(Context c,String name,byte[] data)throws Exception{
        File base=c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
        if(base==null)base=c.getFilesDir();
        File dir=new File(base,"Schedule");
        if(!dir.exists()&&!dir.mkdirs())return false;
        try(FileOutputStream out=new FileOutputStream(new File(dir,name))){out.write(data);}
        File[] files=dir.listFiles((d,n)->n.startsWith(PREFIX));
        if(files!=null&&files.length>KEEP){
            Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
            for(int i=KEEP;i<files.length;i++){try{files[i].delete();}catch(Exception ignored){}}
        }
        return true;
    }
}
