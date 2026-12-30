package com.sky.teacherschedule;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipEntry;

/** قارئ Excel خفيف بلا مكتبات: .xlsx (OOXML: zip+xml+sharedStrings) و.xls قديم (OLE2/BIFF8).
    كل شيت = فصل، واسم الشيت اسم الفصل. يستخرج أسماء الطلاب من عمود الاسم. */
public class ExcelImport {
    public static class Sheet {
        public String name="";
        public List<List<String>> rows=new ArrayList<>();
        public List<String> names=new ArrayList<>();
    }

    public static List<Sheet> parse(InputStream in) throws Exception {
        byte[] data=readAll(in, 40*1024*1024);
        List<Sheet> sheets;
        if(data.length>4 && data[0]=='P' && data[1]=='K') sheets=parseXlsx(data);
        else if(data.length>8 && (data[0]&0xFF)==0xD0 && (data[1]&0xFF)==0xCF) sheets=parseXls(data);
        else throw new Exception("not-excel");
        for(Sheet s:sheets) s.names=extractNames(s.rows);
        return sheets;
    }
    static byte[] readAll(InputStream in,int max) throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[16384]; int r;
        while((r=in.read(buf))>0){ out.write(buf,0,r); if(out.size()>max) throw new Exception("too-big"); }
        return out.toByteArray();
    }

    // ---------- XLSX ----------
    static List<Sheet> parseXlsx(byte[] data) throws Exception {
        Map<String,byte[]> files=new HashMap<>();
        ZipInputStream zin=new ZipInputStream(new ByteArrayInputStream(data));
        ZipEntry e;
        while((e=zin.getNextEntry())!=null){
            String n=e.getName().replace('\\','/');
            if(n.startsWith("xl/")||n.equals("[Content_Types].xml")) files.put(n,readAll(zin,60*1024*1024));
        }
        byte[] wb=files.get("xl/workbook.xml");
        if(wb==null) throw new Exception("no-workbook");
        Map<String,String> rels=new HashMap<>();
        byte[] relXml=files.get("xl/_rels/workbook.xml.rels");
        if(relXml!=null){
            Matcher m=Pattern.compile("<Relationship[^>]*Id=\"([^\"]+)\"[^>]*Target=\"([^\"]+)\"").matcher(str(relXml));
            while(m.find()) rels.put(m.group(1),m.group(2));
            Matcher m2=Pattern.compile("<Relationship[^>]*Target=\"([^\"]+)\"[^>]*Id=\"([^\"]+)\"").matcher(str(relXml));
            while(m2.find()) rels.put(m2.group(2),m2.group(1));
        }
        List<String> shared=new ArrayList<>();
        byte[] ss=files.get("xl/sharedStrings.xml");
        if(ss!=null){
            Matcher m=Pattern.compile("<si>(.*?)</si>",Pattern.DOTALL).matcher(str(ss));
            while(m.find()) shared.add(concatT(m.group(1)));
        }
        List<Sheet> out=new ArrayList<>();
        Matcher sm=Pattern.compile("<sheet\\b[^>]*>").matcher(str(wb));
        while(sm.find()){
            String tag=sm.group();
            Sheet sh=new Sheet();
            sh.name=unescape(attr(tag,"name"));
            String rid=attr(tag,"r:id"); if(rid.isEmpty()) rid=attr(tag,"id");
            String target=rels.get(rid);
            String path;
            if(target==null) path="xl/worksheets/sheet"+(out.size()+1)+".xml";
            else if(target.startsWith("/")) path=target.substring(1);
            else if(target.startsWith("xl/")) path=target;
            else path="xl/"+target;
            byte[] sheetXml=files.get(path.replace("/./","/"));
            if(sheetXml!=null) sh.rows=parseSheetXml(str(sheetXml),shared);
            out.add(sh);
        }
        if(out.isEmpty()) throw new Exception("no-sheets");
        return out;
    }
    static List<List<String>> parseSheetXml(String xml,List<String> shared){
        List<List<String>> rows=new ArrayList<>();
        Matcher rm=Pattern.compile("<row\\b[^>]*(?:/>|>(.*?)</row>)",Pattern.DOTALL).matcher(xml);
        while(rm.find()){
            String body=rm.group(1); if(body==null) body="";
            Map<Integer,String> cells=new TreeMap<>();
            int maxCol=-1, seq=0;
            Matcher cm=Pattern.compile("<c\\b([^>]*?)(?:/>|>(.*?)</c>)",Pattern.DOTALL).matcher(body);
            while(cm.find()){
                String attrs=cm.group(1), inner=cm.group(2)==null?"":cm.group(2);
                String ref=attr(attrs,"r");
                int col=ref.isEmpty()?seq:colIndex(ref); seq=col+1;
                String type=attr(attrs,"t");
                String val="";
                if("inlineStr".equals(type)) val=concatT(inner);
                else {
                    Matcher vm=Pattern.compile("<v>(.*?)</v>",Pattern.DOTALL).matcher(inner);
                    if(vm.find()){
                        String v=unescape(vm.group(1).trim());
                        if("s".equals(type)){
                            try{ int i=Integer.parseInt(v); val=(i>=0&&i<shared.size())?shared.get(i):""; }
                            catch(Exception ignored){ val=""; }
                        } else val=v;
                    }
                }
                cells.put(col,val.trim());
                if(col>maxCol) maxCol=col;
            }
            List<String> row=new ArrayList<>();
            for(int i=0;i<=maxCol;i++) row.add(cells.containsKey(i)?cells.get(i):"");
            rows.add(row);
        }
        return rows;
    }
    static int colIndex(String ref){
        int col=0;
        for(int i=0;i<ref.length();i++){
            char c=ref.charAt(i);
            if(c>='A'&&c<='Z') col=col*26+(c-'A'+1);
            else if(c>='a'&&c<='z') col=col*26+(c-'a'+1);
            else break;
        }
        return Math.max(0,col-1);
    }
    static String concatT(String xml){
        StringBuilder sb=new StringBuilder();
        Matcher m=Pattern.compile("<t[^>]*>(.*?)</t>",Pattern.DOTALL).matcher(xml);
        while(m.find()) sb.append(unescape(m.group(1)));
        return sb.toString();
    }
    static String attr(String tag,String name){
        Matcher m=Pattern.compile(Pattern.quote(name)+"=\"([^\"]*)\"").matcher(tag);
        return m.find()?m.group(1):"";
    }
    static String unescape(String s){
        if(s==null) return "";
        Matcher nm=Pattern.compile("&#(x[0-9a-fA-F]+|\\d+);").matcher(s);
        StringBuffer nb=new StringBuffer();
        while(nm.find()){ String g=nm.group(1); int cp=g.startsWith("x")?Integer.parseInt(g.substring(1),16):Integer.parseInt(g);
            nm.appendReplacement(nb,Matcher.quoteReplacement(String.valueOf((char)cp))); }
        nm.appendTail(nb); s=nb.toString();
        return s.replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"")
                .replace("&apos;","'").replace("&#10;","\n").replace("&#13;","")
                .replace("&amp;","&");
    }
    static String str(byte[] b){ try{return new String(b,"UTF-8");}catch(Exception e){return new String(b);} }

    // ---------- XLS (OLE2 + BIFF8) ----------
    static List<Sheet> parseXls(byte[] d) throws Exception {
        int sectorSize=1<<u16(d,30), miniSize=1<<u16(d,32);
        int numFat=u32(d,44), firstDir=u32(d,48), miniCutoff=u32(d,56);
        int firstMiniFat=u32(d,60), firstDifat=u32(d,68);
        List<Integer> fatSectors=new ArrayList<>();
        for(int i=0;i<109;i++){ int s=u32(d,76+i*4); if(s>=0) fatSectors.add(s); }
        int difat=firstDifat, guard=0;
        while(difat>=0&&guard++<100){
            int off=sectorOff(difat,sectorSize);
            for(int i=0;i<sectorSize/4-1;i++){ int s=u32(d,off+i*4); if(s>=0) fatSectors.add(s); }
            difat=u32(d,off+sectorSize-4);
        }
        int[] fat=new int[fatSectors.size()*(sectorSize/4)];
        for(int i=0;i<fatSectors.size();i++){
            int off=sectorOff(fatSectors.get(i),sectorSize);
            for(int j=0;j<sectorSize/4;j++) fat[i*(sectorSize/4)+j]=u32(d,off+j*4);
        }
        byte[] dir=readChain(d,firstDir,fat,sectorSize,Integer.MAX_VALUE);
        byte[] workbook=null, miniStream=null; int firstMiniChain=-1;
        List<byte[]> entries=new ArrayList<>();
        for(int i=0;i+128<=dir.length;i+=128) entries.add(Arrays.copyOfRange(dir,i,i+128));
        for(byte[] en:entries){
            int type=en[66]&0xFF;
            if(type==5){ firstMiniChain=u32(en,116); miniStream=readChain(d,firstMiniChain,fat,sectorSize,(int)Math.min(Integer.MAX_VALUE,u64(en,120))); }
        }
        int[] miniFat=new int[0];
        if(firstMiniFat>=0){
            byte[] mf=readChain(d,firstMiniFat,fat,sectorSize,Integer.MAX_VALUE);
            miniFat=new int[mf.length/4];
            for(int i=0;i<miniFat.length;i++) miniFat[i]=u32(mf,i*4);
        }
        for(byte[] en:entries){
            int nameLen=u16(en,64); if(nameLen<2) continue;
            String name=utf16(en,0,nameLen-2);
            if(name.equalsIgnoreCase("Workbook")||name.equalsIgnoreCase("Book")){
                long size=u64(en,120); int start=u32(en,116);
                if(size<miniCutoff&&miniStream!=null) workbook=readMiniChain(miniStream,start,miniFat,miniSize,(int)size);
                else workbook=readChain(d,start,fat,sectorSize,(int)Math.min(Integer.MAX_VALUE,size));
            }
        }
        if(workbook==null) throw new Exception("no-workbook-stream");
        return parseBiff(workbook);
    }
    static int sectorOff(int sector,int sectorSize){ return 512+sector*sectorSize; }
    static byte[] readChain(byte[] d,int start,int[] fat,int sectorSize,int size){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        int s=start, guard=0;
        while(s>=0&&s<fat.length&&guard++<100000){
            int off=sectorOff(s,sectorSize);
            if(off>=d.length) break;
            out.write(d,off,Math.min(sectorSize,d.length-off));
            s=fat[s];
        }
        byte[] b=out.toByteArray();
        return size<b.length?Arrays.copyOf(b,size):b;
    }
    static byte[] readMiniChain(byte[] mini,int start,int[] miniFat,int miniSize,int size){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        int s=start, guard=0;
        while(s>=0&&s<miniFat.length&&guard++<100000){
            int off=s*miniSize; if(off>=mini.length) break;
            out.write(mini,off,Math.min(miniSize,mini.length-off));
            s=miniFat[s];
        }
        byte[] b=out.toByteArray();
        return size<b.length?Arrays.copyOf(b,size):b;
    }
    static List<Sheet> parseBiff(byte[] w){
        List<String> sheetNames=new ArrayList<>(); List<Integer> sheetOffs=new ArrayList<>();
        List<String> sst=new ArrayList<>();
        int pos=0;
        while(pos+4<=w.length){
            int type=u16(w,pos), len=u16(w,pos+2);
            if(pos+4+len>w.length) break;
            if(type==0x0085&&len>=8){ // BOUNDSHEET
                sheetOffs.add(u32(w,pos+4));
                int cch=w[pos+10]&0xFF, flags=w[pos+11]&0xFF;
                sheetNames.add(biffString(w,pos+12,cch,flags));
            } else if(type==0x00FC){ // SST + CONTINUE
                List<byte[]> segs=new ArrayList<>();
                segs.add(Arrays.copyOfRange(w,pos+4,pos+4+len));
                int p2=pos+4+len;
                while(p2+4<=w.length&&u16(w,p2)==0x003C){
                    int l2=u16(w,p2+2); if(p2+4+l2>w.length) break;
                    segs.add(Arrays.copyOfRange(w,p2+4,p2+4+l2)); p2+=4+l2;
                }
                sst=parseSst(segs);
            }
            pos+=4+len;
        }
        List<Sheet> out=new ArrayList<>();
        for(int i=0;i<sheetNames.size();i++){
            Sheet sh=new Sheet(); sh.name=sheetNames.get(i);
            Map<Integer,Map<Integer,String>> grid=new TreeMap<>();
            int p=sheetOffs.get(i), guard=0;
            while(p+4<=w.length&&guard++<200000){
                int type=u16(w,p), len=u16(w,p+2);
                if(p+4+len>w.length) break;
                if(type==0x000A) break; // EOF
                if(type==0x00FD&&len>=10){ // LABELSST
                    int row=u16(w,p+4), col=u16(w,p+6), idx=u32(w,p+10);
                    if(idx>=0&&idx<sst.size()) putCell(grid,row,col,sst.get(idx));
                } else if(type==0x0204&&len>=8){ // LABEL
                    int row=u16(w,p+4), col=u16(w,p+6), cch=u16(w,p+10);
                    int flags=len>12?w[p+12]&0xFF:0;
                    putCell(grid,row,col,biffString(w,p+13,cch,flags));
                } else if(type==0x0006&&len>=20){ // FORMULA numeric/string flag: ignore numbers
                }
                p+=4+len;
            }
            int maxRow=grid.isEmpty()?-1:Collections.max(grid.keySet());
            for(int r=0;r<=maxRow;r++){
                Map<Integer,String> rowMap=grid.get(r);
                List<String> row=new ArrayList<>();
                if(rowMap!=null&&!rowMap.isEmpty()){
                    int maxCol=Collections.max(rowMap.keySet());
                    for(int c=0;c<=maxCol;c++) row.add(rowMap.containsKey(c)?rowMap.get(c):"");
                }
                sh.rows.add(row);
            }
            out.add(sh);
        }
        return out;
    }
    static void putCell(Map<Integer,Map<Integer,String>> g,int r,int c,String v){
        Map<Integer,String> row=g.get(r);
        if(row==null){ row=new TreeMap<>(); g.put(r,row); }
        row.put(c,v==null?"":v.trim());
    }
    static String biffString(byte[] w,int off,int cch,int flags){
        boolean wide=(flags&1)!=0;
        if(off<0||off>=w.length) return "";
        int bytes=Math.min(cch*(wide?2:1),w.length-off);
        try{
            if(wide) return new String(w,off,bytes-(bytes%2),"UTF-16LE");
            return new String(w,off,bytes,"windows-1256");
        }catch(Exception e){ return new String(w,off,bytes); }
    }
    /** SST عبر مقاطع CONTINUE: عند عبور حد المقطع داخل نص، أول بايت في المقطع التالي علم ترميز */
    static List<String> parseSst(List<byte[]> segs){
        List<String> out=new ArrayList<>();
        SegCursor cur=new SegCursor(segs);
        try{
            cur.skip(4); int unique=cur.u32();
            for(int i=0;i<unique;i++){
                int cch=cur.u16(); int flags=cur.u8();
                boolean wide=(flags&1)!=0, rich=(flags&8)!=0, ext=(flags&4)!=0;
                int richRuns=rich?cur.u16():0;
                int extSize=ext?cur.u32():0;
                StringBuilder sb=new StringBuilder();
                for(int k=0;k<cch;k++){
                    if(cur.atSegEnd()){ cur.nextSeg(); wide=(cur.u8()&1)!=0; }
                    sb.append(wide?(char)cur.u16():(char)(cur.u8()&0xFF));
                }
                cur.skip(richRuns*4+extSize);
                out.add(sb.toString());
            }
        }catch(Exception ignored){}
        return out;
    }
    static class SegCursor{
        final List<byte[]> segs; int seg=0,pos=0;
        SegCursor(List<byte[]> s){segs=s;}
        boolean atSegEnd(){ return seg<segs.size()&&pos>=segs.get(seg).length; }
        void nextSeg(){ seg++; pos=0; }
        int u8()throws Exception{
            while(seg<segs.size()&&pos>=segs.get(seg).length){seg++;pos=0;}
            if(seg>=segs.size()) throw new Exception("eof");
            return segs.get(seg)[pos++]&0xFF;
        }
        int u16()throws Exception{ return u8()|(u8()<<8); }
        int u32()throws Exception{ return u16()|(u16()<<16); }
        void skip(int n)throws Exception{ for(int i=0;i<n;i++) u8(); }
    }
    static int u16(byte[] d,int o){ return o+2<=d.length?(d[o]&0xFF)|((d[o+1]&0xFF)<<8):0; }
    static int u32(byte[] d,int o){ return o+4<=d.length?u16(d,o)|(u16(d,o+2)<<16):0; }
    static long u64(byte[] d,int o){ return o+8<=d.length?(u32(d,o)&0xFFFFFFFFL)|((long)u32(d,o+4)<<32):0; }
    static String utf16(byte[] d,int o,int len){
        try{return new String(d,o,Math.min(len,d.length-o),"UTF-16LE");}catch(Exception e){return "";}
    }

    // ---------- استخراج الأسماء ----------
    static final String[] NAME_HEADERS={"اسم الطالب","اسماء الطلاب","أسماء الطلاب","الاسم","student name","student","name"};
    /** عمود الاسم: من عنوان «الاسم» إن وجد، وإلا العمود الأكثر أسماءً معقولة */
    public static List<String> extractNames(List<List<String>> rows){
        List<String> out=new ArrayList<>();
        if(rows==null||rows.isEmpty()) return out;
        int maxCol=0; for(List<String> r:rows) maxCol=Math.max(maxCol,r.size());
        int nameCol=-1, headerRow=-1;
        for(int r=0;r<Math.min(rows.size(),10)&&nameCol<0;r++){
            for(int c=0;c<rows.get(r).size();c++){
                String v=clean(rows.get(r).get(c)).toLowerCase(Locale.ROOT);
                for(String h:NAME_HEADERS) if(v.equals(h)){ nameCol=c; headerRow=r; break; }
                if(nameCol>=0) break;
            }
        }
        if(nameCol<0){
            int best=-1;
            for(int c=0;c<maxCol;c++){
                int score=0;
                for(List<String> r:rows) if(c<r.size()&&isPlausibleName(clean(r.get(c)))) score++;
                if(score>best){ best=score; nameCol=c; }
            }
        }
        if(nameCol<0) return out;
        Set<String> seen=new HashSet<>();
        for(int r=headerRow+1;r<rows.size();r++){
            if(nameCol>=rows.get(r).size()) continue;
            String n=clean(rows.get(r).get(nameCol));
            if(!isPlausibleName(n)||isHeader(n)) continue;
            if(seen.add(n.toLowerCase(Locale.ROOT))) out.add(n);
        }
        return out;
    }
    static boolean isPlausibleName(String n){
        if(n.length()<3) return false;
        int words=n.split("\\s+").length;
        return words>=1&&words<=6&&n.replaceAll("\\s","").length()>=3;
    }
    static boolean isHeader(String n){
        String low=n.toLowerCase(Locale.ROOT);
        String[] bad={"الاسم","اسم الطالب","اسماء الطلاب","أسماء الطلاب","قائمة الطلاب","قائمة","الفصل","الصف","المدرسة","الحضور","الغياب","المشاركة","الواجب","الدرجة","الدرجات","الاختبار","التاريخ","اليوم","المادة","المعلم","المشرف","رقم","مسلسل","حاضر","غائب","name","student","students","class","grade","attendance","absence","participation","homework","score","test","date","subject","teacher","school","no","number","list"};
        for(String b:bad) if(low.equals(b)) return true;
        return low.contains("قائمة")&&(low.contains("طلاب")||low.contains("أسماء")||low.contains("اسماء"));
    }
    public static String clean(String s){
        if(s==null) return "";
        String n=s.replaceAll("[\\u200E\\u200F\\u202A-\\u202E]"," ").trim();
        n=n.replaceAll("^[\\d٠-٩]+\\s*[.)\\-–—:：|/\\\\]*\\s*","");
        n=n.replaceAll("^[-–—•·*✓×✔✗]+\\s*","");
        n=n.replaceAll("[0-9٠-٩]"," ");
        n=n.replaceAll("[^\\p{L}\\s'’\\-]"," ");
        n=n.replaceAll("\\s+"," ").trim();
        n=n.replaceAll("^-+|-+$","").trim();
        return n;
    }
}
