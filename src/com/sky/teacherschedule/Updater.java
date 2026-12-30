package com.sky.teacherschedule;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
/** تحديث التطبيق من GitHub: يفحص version.json وينزّل APK ويطلب التثبيت */
public class Updater {
    static final String VERSION_URL="https://raw.githubusercontent.com/itqan-arabic/schedule-app/main/version.json";
    static final int CURRENT_CODE=26;
    static final String CURRENT_NAME="3.6.0";
    public static void check(final Activity a){
        Toast.makeText(a,Lang.tr("جارٍ فحص التحديثات…"),Toast.LENGTH_SHORT).show();
        new Thread(()->{
            try{
                String txt=fetch(VERSION_URL);
                JSONObject j=new JSONObject(txt);
                final int code=j.optInt("versionCode",0);
                final String name=j.optString("versionName","");
                final String url=j.optString("apkUrl","");
                final String notes=j.optString("notes","");
                a.runOnUiThread(()->{
                    if(code<=CURRENT_CODE){
                        new AlertDialog.Builder(a).setTitle(Lang.tr("تحديث التطبيق"))
                          .setMessage(Lang.tr("أنت تستخدم أحدث إصدار")+" ("+CURRENT_NAME+")")
                          .setPositiveButton(Lang.tr("حسنًا"),null).show();
                    }else{
                        new AlertDialog.Builder(a).setTitle(Lang.tr("يتوفر تحديث جديد"))
                          .setMessage(Lang.tr("الإصدار")+" "+name+(notes.isEmpty()?"":"\n"+notes))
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
        HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(20000);
        c.setRequestProperty("Cache-Control","no-cache");
        InputStream in=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;while((n=in.read(buf))>0)b.write(buf,0,n);
        in.close();return b.toString("UTF-8");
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
                a.runOnUiThread(()->{pd.dismiss();install(a,f);});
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
