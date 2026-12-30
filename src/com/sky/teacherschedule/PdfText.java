package com.sky.teacherschedule;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.InflaterInputStream;
/** استخراج كلمات بإحداثيات من طبقة نص PDF (مخرجات aSc / Print to PDF) بلا مكتبات. Pure Java. */
public class PdfText {
    static String readAll(InputStream in)throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;
        while((n=in.read(b))>0)o.write(b,0,n);
        return new String(o.toByteArray(),"ISO-8859-1");
    }
    static Map<Integer,String> objects(String pdf){
        Map<Integer,String> map=new HashMap<>();
        Matcher m=Pattern.compile("(\\d+)\\s+0\\s+obj(.*?)endobj",Pattern.DOTALL).matcher(pdf);
        while(m.find()) map.put(Integer.parseInt(m.group(1)),m.group(2));
        return map;
    }
    static String streamOf(String obj){
        int i=obj.indexOf("stream"); if(i<0) return null;
        int start=i+6;
        if(start<obj.length()&&obj.charAt(start)=='\r') start++;
        if(start<obj.length()&&obj.charAt(start)=='\n') start++;
        int end=obj.lastIndexOf("endstream"); if(end<start) return null;
        String raw=obj.substring(start,end);
        // محاولة فك FlateDecode
        try{
            InflaterInputStream inf=new InflaterInputStream(
                new ByteArrayInputStream(raw.getBytes("ISO-8859-1")));
            ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;
            while((n=inf.read(b))>0)o.write(b,0,n);
            if(o.size()>0) return new String(o.toByteArray(),"ISO-8859-1");
        }catch(Exception ignored){}
        return raw;
    }
    static Map<Integer,String> cmap(String s){
        Map<Integer,String> map=new HashMap<>();
        if(s==null) return map;
        Matcher bf=Pattern.compile("beginbfchar(.*?)endbfchar",Pattern.DOTALL).matcher(s);
        while(bf.find()){
            Matcher p=Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").matcher(bf.group(1));
            while(p.find()) map.put(Integer.parseInt(p.group(1),16),hexToStr(p.group(2)));
        }
        Matcher br=Pattern.compile("beginbfrange(.*?)endbfrange",Pattern.DOTALL).matcher(s);
        while(br.find()){
            Matcher p=Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").matcher(br.group(1));
            while(p.find()){
                int a=Integer.parseInt(p.group(1),16),b=Integer.parseInt(p.group(2),16),c=Integer.parseInt(p.group(3),16);
                for(int k=a;k<=b&&k-a<1000;k++) map.put(k,String.valueOf((char)(c+(k-a))));
            }
        }
        return map;
    }
    static String hexToStr(String hex){
        StringBuilder sb=new StringBuilder();
        for(int i=0;i+4<=hex.length();i+=4)
            sb.append((char)Integer.parseInt(hex.substring(i,i+4),16));
        if(sb.length()==0&&hex.length()>=2)
            for(int i=0;i+2<=hex.length();i+=2) sb.append((char)Integer.parseInt(hex.substring(i,i+2),16));
        return sb.toString();
    }
    /** صفحات: كل صفحة قائمة كلمات. */
    public static List<List<AscParser.Word>> extract(InputStream in)throws Exception{
        String pdf=readAll(in);
        Map<Integer,String> objs=objects(pdf);
        // أسماء الخطوط F1/F2 -> خرائط ToUnicode
        Map<String,Map<Integer,String>> fonts=new HashMap<>();
        Matcher fm=Pattern.compile("/(F\\d+)\\s+(\\d+)\\s+0\\s+R").matcher(pdf);
        while(fm.find()){
            String name=fm.group(1); int objId=Integer.parseInt(fm.group(2));
            if(fonts.containsKey(name)) continue;
            String body=objs.get(objId); if(body==null) continue;
            Matcher tu=Pattern.compile("/ToUnicode\\s+(\\d+)\\s+0\\s+R").matcher(body);
            if(tu.find()){
                String cmapObj=objs.get(Integer.parseInt(tu.group(1)));
                fonts.put(name,cmap(streamOf(cmapObj==null?"":cmapObj)));
            }
        }
        List<List<AscParser.Word>> pages=new ArrayList<>();
        List<Integer> ids=new ArrayList<>(objs.keySet()); Collections.sort(ids);
        for(int id:ids){
            String body=objs.get(id);
            if(!body.contains("stream")) continue;
            String content=streamOf(body);
            if(content==null||!content.contains(" Tm")||!content.contains("TJ")) continue;
            List<AscParser.Word> words=parseContent(content,fonts);
            if(words.size()>20) pages.add(words);
        }
        return pages;
    }
    static List<AscParser.Word> parseContent(String content,Map<String,Map<Integer,String>> fonts){
        List<AscParser.Word> words=new ArrayList<>();
        // كتل BT..ET
        Matcher bt=Pattern.compile("BT(.*?)ET",Pattern.DOTALL).matcher(content);
        while(bt.find()){
            String block=bt.group(1);
            Matcher fontM=Pattern.compile("/(F\\d+)\\s+([0-9.]+)\\s+Tf").matcher(block);
            String font="F1"; float size=12;
            if(fontM.find()){font=fontM.group(1);size=Float.parseFloat(fontM.group(2));}
            Matcher tm=Pattern.compile("[-0-9.]+\\s+[-0-9.]+\\s+[-0-9.]+\\s+[-0-9.]+\\s+([-0-9.]+)\\s+([-0-9.]+)\\s+Tm").matcher(block);
            if(!tm.find()||size>60) continue;
            float x=Float.parseFloat(tm.group(1)),y=Float.parseFloat(tm.group(2));
            Map<Integer,String> map=fonts.get(font);
            StringBuilder text=new StringBuilder();
            Matcher tj=Pattern.compile("\\[(.*?)\\]\\s*TJ",Pattern.DOTALL).matcher(block);
            while(tj.find()){
                // رموز متتابعة: <hex> أو رقم ضبط مسافة؛ الفجوة الكبيرة تفصل كلمتين/خليتين
                Matcher tok=Pattern.compile("<([0-9A-Fa-f]+)>|(-?\\d+(?:\\.\\d+)?)").matcher(tj.group(1));
                while(tok.find()){
                    if(tok.group(1)!=null){
                        String h=tok.group(1);
                        for(int i=0;i+4<=h.length();i+=4){
                            int code=Integer.parseInt(h.substring(i,i+4),16);
                            String s=map!=null?map.get(code):null;
                            text.append(s!=null?s:" ");
                        }
                    }else{
                        double adj=Double.parseDouble(tok.group(2));
                        if(adj<-400){ // فجوة مكانية: مسافات بعدد يعادل عرضها
                            int spaces=Math.max(1,(int)Math.round(-adj/1000.0/0.52));
                            for(int k=0;k<spaces;k++) text.append(' ');
                        }
                    }
                }
            }
            // نصوص ( ... ) Tj
            Matcher tj2=Pattern.compile("\\((?:\\\\.|[^\\\\,)])*\\)\\s*Tj").matcher(block);
            while(tj2.find()){
                String s=tj2.group();
                text.append(s.substring(1,s.lastIndexOf(')'))
                    .replace("\\(","(").replace("\\)",")").replace("\\\\","\\"));
            }
            String full=text.toString();
            if(full.trim().isEmpty()) continue;
            // تقسيم لكلمات مع تقدير العرض
            float charW=size*0.52f;
            float curX=x;
            for(String part:full.split("(?<=\\s)|(?=\\s)")){
                if(part.trim().isEmpty()){curX+=charW*part.length();continue;}
                float w=charW*part.length();
                words.add(new AscParser.Word(part.trim(),curX,y-size,w,size));
                curX+=w;
            }
        }
        return words;
    }
}
