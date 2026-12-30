package com.sky.teacherschedule;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.widget.Toast;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
/** تحديث التطبيق من GitHub: فحص تلقائي يومي + نسخ احتياطي قبل التثبيت (دون عرض سجل تغييرات) */
public class Updater {
    static final String VERSION_URL="https://raw.githubusercontent.com/itqan-arabic/schedule-app/main/version.json";
    static final int FALLBACK_CODE=40;
    static final String FALLBACK_NAME="4.3.1";
    static int currentCode(Context c){try{return (int)c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();}catch(Exception e){return FALLBACK_CODE;}}
    static String currentName(Context c){try{String n=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;return n==null?FALLBACK_NAME:n;}catch(Exception e){return FALLBACK_NAME;}}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("updater",Context.MODE_PRIVATE);}
    /** هل يوجد تحديث معروف من آخر فحص؟ */
    public static boolean updateAvailable(Context c){return prefs(c).getInt("pendingCode",0)>currentCode(c);}
    public static String pendingName(Context c){return prefs(c).getString("pendingName","");}
    /** فحص تلقائي صامت عند الفتح، مرة واحدة يوميًا على الأكثر */
    public static void autoCheck(final Activity a,final Runnable onDone){
        long last=prefs(a).getLong("lastCheck",0);
        if(System.currentTimeMillis()-last<24L*3600*1000){if(onDone!=null)onDone.run();return;}
        new Thread(()->{
            try{
                JSONObject j=new JSONObject(fetch(VERSION_URL));
                cache(a,j);
            }catch(Exception ignored){}
            if(onDone!=null)a.runOnUiThread(onDone);
        }).start();
    }
    static void cache(Context c,JSONObject j){
        prefs(c).edit()
            .putLong("lastCheck",System.currentTimeMillis())
            .putInt("pendingCode",j.optInt("versionCode",0))
            .putString("pendingName",j.optString("versionName",""))
            .putString("pendingJson",j.toString())
            .apply();
    }
    public static void check(final Activity a){
        Toast.makeText(a,Lang.tr("جارٍ فحص التحديثات…"),Toast.LENGTH_SHORT).show();
        new Thread(()->{
            try{
                JSONObject j=new JSONObject(fetch(VERSION_URL));
                cache(a,j);
                final int code=j.optInt("versionCode",0);
                final String name=j.optString("versionName","");
                final String url=j.optString("apkUrl","");
                a.runOnUiThread(()->{
                    if(code<=currentCode(a)){
                        new AlertDialog.Builder(a).setTitle(Lang.tr("تحديث التطبيق"))
                          .setMessage(Lang.tr("أنت تستخدم أحدث إصدار")+" ("+currentName(a)+")")
                          .setPositiveButton(Lang.tr("حسنًا"),null).show();
                    }else{
                        new AlertDialog.Builder(a).setTitle(Lang.tr("يتوفر تحديث جديد"))
                          .setMessage(Lang.tr("الإصدار")+" "+name
                              +"\n\n"+Lang.tr("سيُحفظ نسخ احتياطي تلقائي قبل التثبيت."))
                          .setPositiveButton(Lang.tr("تنزيل وتثبيت"),(d,w)->download(a,url,name))
                          .setNegativeButton(Lang.tr("لاحقًا"),null).show();
                    }});
            }catch(Exception e){
                a.runOnUiThread(()->new AlertDialog.Builder(a).setTitle(Lang.tr("تحديث التطبيق"))
                  .setMessage(Lang.tr("تعذر فحص التحديثات. تحقق من الاتصال بالإنترنت وحاول مرة أخرى."))
                  .setPositiveButton(Lang.tr("حسنًا"),null).show());
            }}).start();
    }
    static String fetch(String u)throws Exception{
        // كسر كاش GitHub الخام (max-age=300) حتى يرى الفحص اليدوي أحدث نسخة فورًا
        String bust=u+(u.contains("?")?"&":"?")+"t="+System.currentTimeMillis();
        HttpURLConnection c=(HttpURLConnection)new URL(bust).openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(20000);
        c.setUseCaches(false);c.setDefaultUseCaches(false);
        c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");
        c.setRequestProperty("Pragma","no-cache");
        InputStream in=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;while((n=in.read(buf))>0)b.write(buf,0,n);
        in.close();return b.toString("UTF-8");
    }
    /** نسخ احتياطي تلقائي قبل التثبيت: Downloads + نقطة استعادة داخلية */
    static String backupBeforeUpdate(Activity a){
        String stamp=new SimpleDateFormat("yyyy-MM-dd-HHmm",Locale.US).format(new Date());
        String fileName="Schedule-backup-before-update-"+stamp+".json";
        byte[] data;
        try{data=Store.exportJson(a).getBytes("UTF-8");}catch(Exception e){return null;}
        // نقطة استعادة داخلية دائمة
        try{
            File dir=new File(a.getFilesDir(),"restore-points");dir.mkdirs();
            File f=new File(dir,fileName);
            FileOutputStream out=new FileOutputStream(f);out.write(data);out.close();
            prefs(a).edit().putString("lastRestorePoint",f.getAbsolutePath()).apply();
        }catch(Exception ignored){}
        // نسخة في Downloads
        try{
            if(Build.VERSION.SDK_INT>=29){
                ContentValues cv=new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME,fileName);
                cv.put(MediaStore.Downloads.MIME_TYPE,"application/json");
                cv.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS);
                Uri uri=a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
                if(uri!=null){
                    OutputStream out=a.getContentResolver().openOutputStream(uri);
                    out.write(data);out.close();
                    return "Downloads/"+fileName;
                }
            }else{
                File dir=a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if(dir!=null){dir.mkdirs();File f=new File(dir,fileName);
                    FileOutputStream out=new FileOutputStream(f);out.write(data);out.close();
                    return f.getAbsolutePath();}
            }
        }catch(Exception ignored){}
        return prefs(a).getString("lastRestorePoint",null);
    }
    static void download(final Activity a,final String url,final String name){
        if(url==null||url.isEmpty())return;
        // إذن التثبيت أولًا حتى لا يضيع التنزيل
        if(Build.VERSION.SDK_INT>=26&&!a.getPackageManager().canRequestPackageInstalls()){
            prefs(a).edit().putString("pendingUrl",url).putString("pendingVer",name).apply();
            new AlertDialog.Builder(a).setTitle(Lang.tr("تثبيت التحديث"))
              .setMessage(Lang.tr("اسمح بتثبيت التطبيقات من Schedule ثم ارجع للتطبيق وسيبدأ التحديث تلقائيًا."))
              .setPositiveButton(Lang.tr("فتح الإعدادات"),(d,w)->{
                  try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                      Uri.parse("package:"+a.getPackageName())));}catch(Exception ignored){}})
              .setNegativeButton(Lang.tr("لاحقًا"),null).show();
            return;
        }
        final ProgressDialog pd=new ProgressDialog(a);
        pd.setMessage(Lang.tr("جارٍ تنزيل التحديث…"));pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);pd.setCancelable(false);pd.show();
        new Thread(()->{
            String err=null;File f=null;
            String[] urls={url,url.replace("raw.githubusercontent.com/itqan-arabic/schedule-app/main/","github.com/itqan-arabic/schedule-app/raw/main/")};
            for(int attempt=0;attempt<urls.length&&f==null;attempt++){
                try{f=fetchApk(a,urls[attempt],name,pd);}catch(Exception e){err=e.getMessage();}
            }
            if(f==null){
                final String e2=err;
                a.runOnUiThread(()->{pd.dismiss();
                    new AlertDialog.Builder(a).setTitle(Lang.tr("فشل تنزيل التحديث"))
                      .setMessage((e2==null?"":e2)+"\n"+Lang.tr("تحقق من الاتصال وحاول مرة أخرى."))
                      .setPositiveButton(Lang.tr("إعادة المحاولة"),(d,w)->download(a,url,name))
                      .setNegativeButton(Lang.tr("لاحقًا"),null).show();});
                return;
            }
            final File apk=f;
            final String backup=backupBeforeUpdate(a);
            a.runOnUiThread(()->{pd.dismiss();
                if(backup==null){
                    new AlertDialog.Builder(a).setTitle(Lang.tr("تثبيت التحديث"))
                      .setMessage(Lang.tr("تعذر حفظ النسخ الاحتياطي قبل التحديث. هل تتابع التثبيت؟"))
                      .setPositiveButton(Lang.tr("متابعة التثبيت"),(d,w)->install(a,apk))
                      .setNegativeButton(Lang.tr("لاحقًا"),null).show();
                }else{
                    Toast.makeText(a,Lang.tr("تم حفظ نسخ احتياطي قبل التحديث")+": "+backup,Toast.LENGTH_LONG).show();
                    install(a,apk);
                }});
        }).start();
    }
    /** تنزيل مع كسر كاش + فحص HTTP وسلامة ZIP (APK) حتى لا يُثبَّت ملف خطأ متكاش */
    static File fetchApk(Activity a,String url,String name,ProgressDialog pd)throws Exception{
        String bust=url+(url.contains("?")?"&":"?")+"t="+System.currentTimeMillis();
        HttpURLConnection c=(HttpURLConnection)new URL(bust).openConnection();
        c.setConnectTimeout(30000);c.setReadTimeout(120000);c.setInstanceFollowRedirects(true);
        c.setUseCaches(false);c.setDefaultUseCaches(false);
        c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");
        c.setRequestProperty("Pragma","no-cache");
        c.setRequestProperty("User-Agent","Schedule-Updater");
        int code=c.getResponseCode();
        if(code!=200)throw new IOException("HTTP "+code);
        long total=c.getContentLengthLong();
        File dir=new File(a.getFilesDir(),"updates");dir.mkdirs();
        File f=new File(dir,"Schedule-"+name+".apk");
        File tmp=new File(dir,"Schedule-"+name+".part");
        InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tmp);
        byte[] buf=new byte[65536];int n;long done=0;
        while((n=in.read(buf))>0){out.write(buf,0,n);done+=n;
            if(total>0){final int p=(int)(done*100/total);a.runOnUiThread(()->pd.setProgress(p));}}
        out.close();in.close();c.disconnect();
        if(total>0&&done!=total){tmp.delete();throw new IOException(Lang.tr("تنزيل غير مكتمل")+" "+done+"/"+total);}
        if(done<1000000){tmp.delete();throw new IOException(Lang.tr("ملف التحديث صغير جدًا")+" ("+done+")");}
        // تحقق توقيع ZIP
        FileInputStream chk=new FileInputStream(tmp);byte[] magic=new byte[2];
        int r=chk.read(magic);chk.close();
        if(r!=2||magic[0]!='P'||magic[1]!='K'){tmp.delete();throw new IOException(Lang.tr("ملف التحديث غير صالح"));}
        if(f.exists())f.delete();
        if(!tmp.renameTo(f))throw new IOException("rename failed");
        return f;
    }
    /** استئناف تحديث معلّق بعد منح إذن التثبيت */
    public static void maybeResume(Activity a){
        String url=prefs(a).getString("pendingUrl",""),name=prefs(a).getString("pendingVer","");
        if(url.isEmpty())return;
        if(Build.VERSION.SDK_INT>=26&&!a.getPackageManager().canRequestPackageInstalls())return;
        prefs(a).edit().remove("pendingUrl").remove("pendingVer").apply();
        download(a,url,name);
    }
    static void install(Activity a,File f){
        Uri uri=Uri.parse("content://com.sky.teacherschedule.apk/"+f.getName());
        Intent i=new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri,"application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setClipData(android.content.ClipData.newRawUri("apk",uri));
        try{a.startActivity(i);}catch(Exception e){
            new AlertDialog.Builder(a).setTitle(Lang.tr("تثبيت التحديث"))
              .setMessage(Lang.tr("تعذر فتح مثبّت التحديث")+": "+e.getMessage())
              .setPositiveButton(Lang.tr("حسنًا"),null).show();}
    }
}
