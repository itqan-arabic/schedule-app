package com.sky.teacherschedule;
import android.content.Context;
import android.graphics.*;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
/** تعرّف ضوئي داخل الجهاز بالعربية والإنجليزية (Tesseract ara+eng). */
public class OcrEngine {
    public static String recognize(Context ctx, Bitmap bmp) throws Exception {
        File dir=new File(ctx.getFilesDir(),"tessdata");
        if(!dir.exists()) dir.mkdirs();
        for(String lang:new String[]{"ara","eng"}){
            File f=new File(dir,lang+".traineddata");
            if(!f.exists()||f.length()<100000){
                try(InputStream in=ctx.getAssets().open("tessdata/"+lang+".traineddata");
                    OutputStream out=new FileOutputStream(f)){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))>0) out.write(buf,0,n);
                }
            }
        }
        Bitmap scaled=bmp;
        if(bmp.getWidth()<2000){float f=2000f/bmp.getWidth();
            scaled=Bitmap.createScaledBitmap(bmp,2000,Math.round(bmp.getHeight()*f),true);}
        Bitmap gray=grayscale(scaled);
        TessBaseAPI api=new TessBaseAPI();
        try{
            if(!api.init(ctx.getFilesDir().getAbsolutePath(),"ara+eng"))
                throw new Exception("تعذّرت تهيئة محرك القراءة");
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            api.setImage(gray);
            String text=api.getUTF8Text();
            return text==null?"":text;
        } finally { api.recycle(); if(gray!=bmp) gray.recycle(); }
    }
    /** كلمات بإحداثيات لفهم شبكة aSc المطبوعة. */
    public static java.util.List<AscParser.Word> recognizeWords(Context ctx,Bitmap bmp)throws Exception{
        recognize(ctx,bmp); // تهيئة بيانات اللغة (تُنسخ عند الحاجة)
        Bitmap scaled=bmp;
        if(bmp.getWidth()<2400){float f=2400f/bmp.getWidth();
            scaled=Bitmap.createScaledBitmap(bmp,2400,Math.round(bmp.getHeight()*f),true);}
        Bitmap gray=grayscale(scaled);
        TessBaseAPI api=new TessBaseAPI();
        java.util.List<AscParser.Word> out=new java.util.ArrayList<>();
        try{
            if(!api.init(ctx.getFilesDir().getAbsolutePath(),"ara+eng"))
                throw new Exception("تعذّرت تهيئة محرك القراءة");
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            api.setImage(gray);
            api.getUTF8Text();
            com.googlecode.tesseract.android.ResultIterator it=api.getResultIterator();
            if(it!=null){
                it.begin();
                do{
                    String t=it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD);
                    int[] bb=it.getBoundingBox(TessBaseAPI.PageIteratorLevel.RIL_WORD);
                    if(t!=null&&!t.trim().isEmpty()&&bb!=null&&bb.length==4)
                        out.add(new AscParser.Word(t.trim(),bb[0],bb[1],bb[2]-bb[0],bb[3]-bb[1]));
                }while(it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD));
                it.delete();
            }
            return out;
        } finally { api.recycle(); if(gray!=bmp) gray.recycle(); }
    }
    /**
     * قراءة صورة طويلة (جدول إشراف) شرائح أفقية متداخلة بدقة عالية حتى آخر صف.
     * الصورة الكاملة دفعة واحدة تجعل Tesseract يفوّت الصفوف السفلية في الجداول
     * الطويلة ذات الخط الصغير؛ الشرائح تكبّر كل جزء وتقرؤه على حدة ثم تُدمج
     * الكلمات بإحداثياتها الأصلية دون تكرار منطقة التداخل.
     */
    public static java.util.List<AscParser.Word> recognizeWordsStrips(Context ctx,Bitmap bmp,String lang)throws Exception{
        recognize(ctx,bmp); // تهيئة بيانات اللغة
        int targetW=2400;
        Bitmap scaled=bmp;
        if(bmp.getWidth()!=targetW){float f=(float)targetW/bmp.getWidth();
            scaled=Bitmap.createScaledBitmap(bmp,targetW,Math.round(bmp.getHeight()*f),true);}
        int H=scaled.getHeight();
        int strips=Math.max(1,(int)Math.ceil(H/900.0));
        int stripH=(int)Math.ceil((double)H/strips);
        int overlap=Math.min(220,stripH/3);
        java.util.List<AscParser.Word> out=new java.util.ArrayList<>();
        TessBaseAPI api=new TessBaseAPI();
        try{
            if(!api.init(ctx.getFilesDir().getAbsolutePath(),lang))
                throw new Exception("تعذّرت تهيئة محرك القراءة");
            for(int s=0;s<strips;s++){
                int y0=Math.max(0,s*stripH-overlap);
                int y1=Math.min(H,(s+1)*stripH+overlap);
                Bitmap part=Bitmap.createBitmap(scaled,0,y0,scaled.getWidth(),y1-y0);
                Bitmap gray=binarizeRemoveLines(part);
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);
                api.setImage(gray);
                api.getUTF8Text();
                com.googlecode.tesseract.android.ResultIterator it=api.getResultIterator();
                if(it!=null){
                    it.begin();
                    do{
                        String t=it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD);
                        int[] bb=it.getBoundingBox(TessBaseAPI.PageIteratorLevel.RIL_WORD);
                        if(t!=null&&!t.trim().isEmpty()&&bb!=null&&bb.length==4){
                            AscParser.Word w=new AscParser.Word(t.trim(),bb[0],bb[1]+y0,bb[2]-bb[0],bb[3]-bb[1]);
                            boolean dup=false;
                            for(AscParser.Word e:out)
                                if(e.text.equals(w.text)&&Math.abs(e.cx()-w.cx())<Math.max(e.w,w.w)*0.6
                                   &&Math.abs(e.cy()-w.cy())<Math.max(e.h,w.h)*0.8){dup=true;break;}
                            if(!dup) out.add(w);
                        }
                    }while(it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD));
                    it.delete();
                }
                gray.recycle(); part.recycle();
            }
            return out;
        } finally { api.recycle(); if(scaled!=bmp) scaled.recycle(); }
    }
    /**
     * ثنائية + إزالة خطوط الجدول الأفقية والعمودية الطويلة.
     * خطوط الجدول تلتصق بالحروف والأرقام المضغوطة فتُفسد التواريخ والأسماء؛
     * إزالتها هي ما يجعل صفوف الإشراف تُقرأ كاملة حتى آخر اسم.
     */
    /** قراءة جدول إشراف كامل كنص: تكبير + إزالة خطوط الجدول + PSM كتلة واحدة. */
    public static String recognizeDutyText(Context ctx,Bitmap bmp)throws Exception{
        recognize(ctx,bmp);
        int targetW=2400;
        Bitmap scaled=bmp;
        if(bmp.getWidth()!=targetW){float f=(float)targetW/bmp.getWidth();
            scaled=Bitmap.createScaledBitmap(bmp,targetW,Math.round(bmp.getHeight()*f),true);}
        Bitmap clean=binarizeRemoveLines(scaled);
        TessBaseAPI api=new TessBaseAPI();
        try{
            if(!api.init(ctx.getFilesDir().getAbsolutePath(),"eng"))
                throw new Exception("تعذّرت تهيئة محرك القراءة");
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);
            api.setVariable("tessedit_char_whitelist",
                "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-/.()#:");
            api.setImage(clean);
            String text=api.getUTF8Text();
            return text==null?"":text;
        } finally { api.recycle(); clean.recycle(); if(scaled!=bmp) scaled.recycle(); }
    }
    static Bitmap binarizeRemoveLines(Bitmap src){
        int w=src.getWidth(),h=src.getHeight();
        int[] px=new int[w*h];
        src.getPixels(px,0,w,0,0,w,h);
        boolean[] ink=new boolean[w*h];
        for(int i=0;i<px.length;i++){
            int c=px[i];
            int lum=((c>>16&255)*299+(c>>8&255)*587+(c&255)*114)/1000;
            ink[i]=lum<160;
        }
        int minRun=Math.max(40,w/30);
        // خطوط أفقية
        for(int y=0;y<h;y++){
            int run=0;
            for(int x=0;x<=w;x++){
                if(x<w&&ink[y*w+x]) run++;
                else{ if(run>=minRun) for(int k=x-run;k<x;k++) ink[y*w+k]=false; run=0; }
            }
        }
        // خطوط عمودية
        for(int x=0;x<w;x++){
            int run=0;
            for(int y=0;y<=h;y++){
                if(y<h&&ink[y*w+x]) run++;
                else{ if(run>=minRun) for(int k=y-run;k<y;k++) ink[k*w+x]=false; run=0; }
            }
        }
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        for(int i=0;i<px.length;i++) px[i]=ink[i]?0xFF000000:0xFFFFFFFF;
        out.setPixels(px,0,w,0,0,w,h);
        return out;
    }
    static Bitmap grayscale(Bitmap src){
        Bitmap out=Bitmap.createBitmap(src.getWidth(),src.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);
        Paint p=new Paint();
        ColorMatrix cm=new ColorMatrix();
        cm.setSaturation(0);
        // رفع التباين قليلًا لمساعدة القراءة
        ColorMatrix contrast=new ColorMatrix(new float[]{
            1.25f,0,0,0,-30, 0,1.25f,0,0,-30, 0,0,1.25f,0,-30, 0,0,0,1,0});
        cm.postConcat(contrast);
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        c.drawBitmap(src,0,0,p);
        return out;
    }
}
