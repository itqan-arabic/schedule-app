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
/** تحديث التطبيق من GitHub: فحص تلقائي يومي + سجل تغييرات + نسخ احتياطي قبل التثبيت */
public class Updater {
    static final String VERSION_URL="https://raw.githubusercontent.com/itqan-arabic/schedule-app/main/version.json";
    static final int FALLBACK_CODE=29;
    static final String FALLBACK_NAME="3.8.1";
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
    /** نص سجل التغييرات: notes + changelog + history (متوافق مع الصيغة القديمة) */
    static String changelogText(JSONObject j){
        StringBuilder sb=new StringBuilder();
        String notes=j.optString("notes","");
        if(!notes.isEmpty())sb.append(notes);
        String cl=j.optString("changelog","");
        if(!cl.isEmpty()){if(sb.length()>0)sb.append("\n\n");sb.append(cl);}
        JSONArray h=j.optJSONArray("history");
        if(h!=null&&h.length()>0){
            if(sb.length()>0)sb.append("\n\n");
            sb.append(Lang.tr("سجل التغييرات")).append(":");
            for(int i=0;i<h.length();i++){
                JSONObject e=h.optJSONObject(i);if(e==null)continue;
                sb.append("\n• ").append(e.optString("versionName",""));
                String n=e.optString("notes","");
                if(!n.isEmpty())sb.append(" — ").append(n);
            }
        }
        return sb.toString();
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
                final String changes=changelogText(j);
                a.runOnUiThread(()->{
                    if(code<=currentCode(a)){
                        new AlertDialog.Builder(a).setTitle(Lang.tr("تحديث التطبيق"))
                          .setMessage(Lang.tr("أنت تستخدم أحدث إصدار")+" ("+currentName(a)+")"
                              +(changes.isEmpty()?"":"\n\n"+changes))
                          .setPositiveButton(Lang.tr("حسنًا"),null).show();
                    }else{
                        new AlertDialog.Builder(a).setTitle(Lang.tr("يتوفر تحديث جديد"))
                          .setMessage(Lang.tr("الإصدار")+" "+name
                              +(changes.isEmpty()?"":"\n\n"+changes)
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
        final ProgressDialog pd=new ProgressDialog(a);
        pd.setMessage(Lang.tr("جارٍ تنزيل التحديث…"));pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(false);pd.show();
        new Thread(()->{
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
                c.setConnectTimeout(20000);c.setReadTimeout(60000);c.setInstanceFollowRedirects(true);
                int total=c.getContentLength();
                File f=new File(a.getCacheDir(),"Schedule-"+name+".apk");
                InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(f);
                byte[] buf=new byte[65536];int n;long done=0;
                while((n=in.read(buf))>0){out.write(buf,0,n);done+=n;
                    if(total>0){final int p=(int)(done*100/total);a.runOnUiThread(()->pd.setProgress(p));}}
                out.close();in.close();
                final String backup=backupBeforeUpdate(a);
                a.runOnUiThread(()->{pd.dismiss();
                    if(backup==null){
                        new AlertDialog.Builder(a).setTitle(Lang.tr("تثبيت التحديث"))
                          .setMessage(Lang.tr("تعذر حفظ النسخ الاحتياطي قبل التحديث. هل تتابع التثبيت؟"))
                          .setPositiveButton(Lang.tr("متابعة التثبيت"),(d,w)->install(a,f))
                          .setNegativeButton(Lang.tr("لاحقًا"),null).show();
                    }else{
                        Toast.makeText(a,Lang.tr("تم حفظ نسخ احتياطي قبل التحديث")+": "+backup,Toast.LENGTH_LONG).show();
                        install(a,f);
                    }});
            }catch(Exception e){
                a.runOnUiThread(()->{pd.dismiss();
                    Toast.makeText(a,Lang.tr("فشل تنزيل التحديث"),Toast.LENGTH_LONG).show();});
            }}).start();
    }
    static void install(Activity a,File f){
        if(Build.VERSION.SDK_INT>=26&&!a.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(a).setTitle(Lang.tr("تثبيت التحديث"))
              .setMessage(Lang.tr("اسمح بتثبيت التطبيقات من Schedule ثم اضغط تحديث التطبيق مرة أخرى."))
              .setPositiveButton(Lang.tr("فتح الإعدادات"),(d,w)->{
                  try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                      Uri.parse("package:"+a.getPackageName())));}catch(Exception ignored){}})
              .setNegativeButton(Lang.tr("لاحقًا"),null).show();
            return;
        }
        Uri uri=Uri.parse("content://com.sky.teacherschedule.apk/"+f.getName());
        Intent i=new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri,"application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
        try{a.startActivity(i);}catch(Exception e){
            Toast.makeText(a,Lang.tr("تعذر فتح مثبّت التحديث"),Toast.LENGTH_LONG).show();}
    }
}
