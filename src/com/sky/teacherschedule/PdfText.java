package com.sky.teacherschedule;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.InflaterInputStream;
/**
 * استخراج كلمات بإحداثيات من طبقة نص PDF بلا مكتبات. Pure Java.
 * يدعم مخرجات aSc وMicrosoft Word (Print to PDF): الأخيرة تكتب الخط بحجم
 * ضخم (327) وإحداثيات ضخمة ثم تصغّرها بمصفوفات cm متداخلة، فلا بد من
 * تتبّع مصفوفة التحويل الحالية (CTM) مع q/Q بدل تجاهل الخطوط الكبيرة.
 */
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
            String body=br.group(1);
            // صورة المصفوفة: <a> <b> [<c1> <c2> ...]
            Matcher pa=Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^\\]]*)\\]").matcher(body);
            while(pa.find()){
                int a=Integer.parseInt(pa.group(1),16);
                Matcher vals=Pattern.compile("<([0-9A-Fa-f]+)>").matcher(pa.group(3));
                int k=a;
                while(vals.find()) map.put(k++,hexToStr(vals.group(1)));
            }
            Matcher p=Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").matcher(body);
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
        // أسماء الخطوط (/F1 أو /TT1...) -> خرائط ToUnicode
        Map<String,Map<Integer,String>> fonts=new HashMap<>();
        Matcher fm=Pattern.compile("/([A-Za-z]+\\d*)\\s+(\\d+)\\s+0\\s+R").matcher(pdf);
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
        // ارتفاع الصفحة لتحويل إحداثيات PDF (من أسفل) إلى من أعلى كالـOCR
        double pageH=842;
        Matcher mb=Pattern.compile("/MediaBox\\s*\\[\\s*[-0-9.]+\\s+[-0-9.]+\\s+[-0-9.]+\\s+([-0-9.]+)\\s*\\]").matcher(pdf);
        if(mb.find()) pageH=Double.parseDouble(mb.group(1));
        List<List<AscParser.Word>> pages=new ArrayList<>();
        List<Integer> ids=new ArrayList<>(objs.keySet()); Collections.sort(ids);
        for(int id:ids){
            String body=objs.get(id);
            if(!body.contains("stream")) continue;
            // تدفقات ملفات الخطوط والصور ليست صفحات: بايتاتها قد تحتوي BT/TJ صدفة
            String dict=body.substring(0,body.indexOf("stream"));
            if(dict.contains("/Length1")||dict.contains("/Subtype /Image")
                ||dict.contains("/Type /Font")||dict.contains("/ToUnicode")) continue;
            String content=streamOf(body);
            if(content==null||!content.contains("BT")||!content.contains(" Tf")
                ||(!content.contains("TJ")&&!content.contains("Tj"))) continue;
            List<AscParser.Word> words=parseContent(content,fonts,pageH);
            if(words.size()>20) pages.add(words);
        }
        return pages;
    }
    // مصفوفة [a b c d e f]: x'=a*x+c*y+e ، y'=b*x+d*y+f
    static double[] compose(double[] outer,double[] inner){
        return new double[]{
            outer[0]*inner[0]+outer[2]*inner[1],
            outer[1]*inner[0]+outer[3]*inner[1],
            outer[0]*inner[2]+outer[2]*inner[3],
            outer[1]*inner[2]+outer[3]*inner[3],
            outer[0]*inner[4]+outer[2]*inner[5]+outer[4],
            outer[1]*inner[4]+outer[3]*inner[5]+outer[5]};
    }
    static final String NUM="[-+]?(?:\\d+\\.?\\d*|\\.\\d+)";
    static List<AscParser.Word> parseContent(String content,Map<String,Map<Integer,String>> fonts,double pageH){
        List<AscParser.Word> words=new ArrayList<>();
        Deque<double[]> stack=new ArrayDeque<>();
        double[] ctm={1,0,0,1,0,0};
        double[] tm={1,0,0,1,0,0}; // مصفوفة النص الحالية
        String font="F1"; double size=12;
        // مسح تسلسلي للعوامل بترتيب ظهورها حتى تُطبَّق cm/q/Q في مواضعها
        Pattern ops=Pattern.compile(
            "(?<cm>(?:"+NUM+"\\s+){5}"+NUM+"\\s+cm)"
            +"|(?<save>(?<![A-Za-z])q(?![A-Za-z]))"
            +"|(?<restore>(?<![A-Za-z])Q(?![A-Za-z]))"
            +"|/(?<font>[A-Za-z]+\\d*)\\s+(?<fsize>"+NUM+")\\s+Tf"
            +"|(?<tm>(?:"+NUM+"\\s+){5}"+NUM+"\\s+Tm)"
            +"|(?<tdx>"+NUM+")\\s+(?<tdy>"+NUM+")\\s+T[dD]"
            +"|\\[(?<tj>[^\\]]*)\\]\\s*TJ"
            +"|<(?<hex>[0-9A-Fa-f\\s]+)>\\s*Tj"
            +"|\\((?<str>(?:\\\\.|[^\\\\,)])*)\\)\\s*(?:Tj|')");
        Matcher m=ops.matcher(content);
        while(m.find()){
            if(m.group("cm")!=null){
                double[] mm=nums(m.group("cm"));
                ctm=compose(ctm,mm); // cm الجديدة تُطبَّق أولًا على النقطة
            }else if(m.group("save")!=null){
                stack.push(ctm.clone());
            }else if(m.group("restore")!=null){
                if(!stack.isEmpty()) ctm=stack.pop();
            }else if(m.group("font")!=null){
                font=m.group("font"); size=Double.parseDouble(m.group("fsize"));
            }else if(m.group("tm")!=null){
                tm=nums(m.group("tm"));
            }else if(m.group("tdx")!=null){
                double dx=Double.parseDouble(m.group("tdx")),dy=Double.parseDouble(m.group("tdy"));
                tm=compose(tm,new double[]{1,0,0,1,dx,dy});
            }else{
                String text;
                if(m.group("tj")!=null) text=decodeTJ(m.group("tj"),fonts.get(font));
                else if(m.group("hex")!=null) text=decodeHex(m.group("hex").replaceAll("\\s",""),fonts.get(font));
                else text=unescape(m.group("str"));
                if(text==null||text.trim().isEmpty()) continue;
                // موضع النص على الصفحة وحجمه الفعلي بعد كل التحويلات
                double px=ctm[0]*tm[4]+ctm[2]*tm[5]+ctm[4];
                double py=ctm[1]*tm[4]+ctm[3]*tm[5]+ctm[5];
                double scaleY=Math.hypot(ctm[2],ctm[3])*Math.hypot(tm[2],tm[3]);
                double scaleX=Math.hypot(ctm[0],ctm[1])*Math.hypot(tm[0],tm[1]);
                double eff=size*scaleY;
                if(eff<1.5||eff>90) continue; // زخارف/عناوين ضخمة فقط
                float charW=(float)(size*scaleX*0.52);
                if(charW<=0) charW=(float)(eff*0.52);
                float curX=(float)px;
                // py خط الأساس؛ أعلى الكلمة فوقه بمقدار حجم الخط
                float top=(float)(pageH-py); // من أعلى الصفحة
                for(String part:text.split("(?<=\\s)|(?=\\s)")){
                    if(part.trim().isEmpty()){curX+=charW*part.length();continue;}
                    float w=charW*part.length();
                    words.add(new AscParser.Word(part.trim(),curX,top,w,(float)eff));
                    curX+=w;
                }
                // تقدّم موضع النص حتى لا تتراكب كتل Tj متتابعة بلا Tm
                tm=compose(tm,new double[]{1,0,0,1,
                    scaleX>0?(curX-px)/scaleX:0,0});
            }
        }
        return words;
    }
    static double[] nums(String s){
        Matcher m=Pattern.compile(NUM).matcher(s);
        double[] out=new double[6];int i=0;
        while(m.find()&&i<6) out[i++]=Double.parseDouble(m.group());
        return out;
    }
    static String decodeTJ(String arr,Map<Integer,String> map){
        StringBuilder text=new StringBuilder();
        Matcher tok=Pattern.compile("<([0-9A-Fa-f]+)>|\\((?:\\\\.|[^\\\\,)])*\\)|(-?\\d+(?:\\.\\d+)?)").matcher(arr);
        while(tok.find()){
            if(tok.group(1)!=null){
                text.append(decodeHex(tok.group(1),map));
            }else if(tok.group().startsWith("(")){
                String s=tok.group();
                text.append(unescape(s.substring(1,s.length()-1)));
            }else{
                double adj=Double.parseDouble(tok.group(2));
                if(adj<-400){ // فجوة مكانية تفصل كلمتين/خليتين
                    int spaces=Math.max(1,(int)Math.round(-adj/1000.0/0.52));
                    for(int k=0;k<spaces;k++) text.append(' ');
                }
            }
        }
        return text.toString();
    }
    static String decodeHex(String h,Map<Integer,String> map){
        StringBuilder sb=new StringBuilder();
        if(h.length()%4==0&&map!=null&&!map.isEmpty()){
            for(int i=0;i+4<=h.length();i+=4){
                int code=Integer.parseInt(h.substring(i,i+4),16);
                String s=map.get(code);
                sb.append(s!=null?s:" ");
            }
        }else if(h.length()%2==0){
            // خط بسيط بلا ToUnicode: بايتات ASCII مباشرة
            for(int i=0;i+2<=h.length();i+=2){
                int code=Integer.parseInt(h.substring(i,i+2),16);
                sb.append(code>=32&&code<127?(char)code:' ');
            }
        }
        return sb.toString();
    }
    static String unescape(String s){
        if(s==null) return "";
        return s.replace("\\(","(").replace("\\)",")")
                .replace("\\n","\n").replace("\\r","").replace("\\\\","\\");
    }
}
