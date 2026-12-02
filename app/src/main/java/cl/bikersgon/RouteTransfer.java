package cl.bikersgon;
import android.content.*;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;
final class RouteTransfer {
    private static final java.util.regex.Pattern KEY=java.util.regex.Pattern.compile("[a-zA-Z][a-zA-Z0-9]*");
    interface Progress {void update(int percent);}
    private static final class Counting extends FilterInputStream {long size,read;int last=-1;Progress p;Counting(InputStream i,long size,Progress p){super(i);this.size=size;this.p=p;}void add(int n){if(n<=0)return;read+=n;if(size>0){int a=(int)Math.min(95,read*95/size);if(a!=last){last=a;p.update(a);}}}public int read()throws IOException{int n=super.read();if(n>=0)add(1);return n;}public int read(byte[] b,int o,int l)throws IOException{int n=super.read(b,o,l);add(n);return n;}}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("capture_state",0);}
    static long start(Context c,String id,long fallback){long saved=prefs(c).getLong("start_"+id,0);if(saved>0)return saved;try(BufferedReader r=CaptureService.reader(CaptureService.file(c,id))){String s;while((s=r.readLine())!=null){long t=new JSONObject(s).optLong("t");if(t>0)return t;}}catch(Exception ignored){}return fallback;}
    static String displayTitle(Context c,String id){String n=prefs(c).getString("name_"+id,"");if(!prefs(c).getBoolean("custom_name_"+id,false)&&n.toLowerCase(Locale.ROOT).matches(".*\\.(xml|zip|gpx|kml|kmz)$"))return "";return n;}
    static String exportName(Context c,String id){long t=start(c,id,0);return t>0?"Bikersgon_"+new SimpleDateFormat("yyyyMMdd_HHmm",Locale.US).format(new Date(t))+".xml":"Bikersgon_sin_fecha.xml";}
    static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;");}
    static int backup(Context c,OutputStream out)throws IOException{int count=0;try(ZipOutputStream z=new ZipOutputStream(out)){File[] files=CaptureService.folder(c).listFiles((d,n)->n.matches("[0-9a-f-]{36}\\.jsonl"));if(files!=null)for(File f:files){String id=f.getName().substring(0,36);z.putNextEntry(new ZipEntry(id+"/"+exportName(c,id)));RouteArchive.xml(c,id,z);z.closeEntry();count++;}}return count;}
    private static void digest(MessageDigest d,JSONObject p){String s=p.optLong("t")+":"+Double.toString(p.optDouble("lat"))+":"+Double.toString(p.optDouble("lon"))+"\n";d.update(s.getBytes(StandardCharsets.UTF_8));}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02x",x&255));return s.toString();}
    private static HashSet<String> fingerprints(Context c)throws Exception{HashSet<String> set=new HashSet<>();File[] fs=CaptureService.folder(c).listFiles((d,n)->n.matches("[0-9a-f-]{36}\\.jsonl"));if(fs!=null)for(File f:fs){MessageDigest d=MessageDigest.getInstance("SHA-256");try(BufferedReader r=CaptureService.reader(f)){String s;while((s=r.readLine())!=null){try{JSONObject p=new JSONObject(s);if(p.has("lat")&&p.has("lon"))digest(d,p);}catch(JSONException ignored){}}}set.add(hex(d.digest()));}return set;}
    private static final class Limit extends FilterInputStream {long n;Limit(InputStream in){super(in);}private void add(int x)throws IOException{if(x>0&&(n+=x)>512L*1024*1024)throw new IOException("XML superior a 512 MB");}@Override public int read()throws IOException{int x=super.read();if(x>=0)add(1);return x;}@Override public int read(byte[] b,int o,int l)throws IOException{int x=super.read(b,o,l);add(x);return x;}@Override public void close(){} }
    private static boolean one(Context c,InputStream input,Set<String> seen,String fallbackName)throws Exception{File dir=CaptureService.folder(c);if(!dir.exists()&&!dir.mkdirs())throw new IOException("No se pudo crear almacenamiento");String id=UUID.randomUUID().toString();File gps=new File(dir,id+".restore"),imu=new File(dir,id+".imu.restore");MessageDigest dig=MessageDigest.getInstance("SHA-256");long start=0,first=0;String name="";int points=0;boolean root=false,closed=false;try{try(BufferedWriter g=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(gps),StandardCharsets.UTF_8));BufferedWriter m=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(imu),StandardCharsets.UTF_8))){XmlPullParser x=Xml.newPullParser();x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);x.setInput(new Limit(input),"UTF-8");for(int e=x.getEventType();e!=XmlPullParser.END_DOCUMENT;e=x.nextToken()){if(e==XmlPullParser.DOCDECL)throw new IOException("DTD no permitido");if(e==XmlPullParser.END_TAG&&x.getDepth()==1&&"bikersgon".equalsIgnoreCase(x.getName()))closed=true;if(e!=XmlPullParser.START_TAG)continue;String tag=x.getName();if(!root){if(!"bikersgon".equalsIgnoreCase(tag))throw new IOException("No es XML original Bikersgon");root=true;String s=x.getAttributeValue(null,"start");if(s!=null)try{start=Long.parseLong(s);}catch(Exception ignored){}s=x.getAttributeValue(null,"name");if(s!=null)name=s.substring(0,Math.min(80,s.length()));continue;}if(!tag.equals("point")&&!tag.equals("sample"))continue;JSONObject j=new JSONObject();for(int k=0;k<x.getAttributeCount();k++){String key=x.getAttributeName(k),val=x.getAttributeValue(k);if(!KEY.matcher(key).matches())continue;try{if(key.equals("time")){j.put("t",Instant.parse(val).toEpochMilli());}else{if(val.indexOf('.')<0&&val.indexOf('e')<0&&val.indexOf('E')<0){j.put(key,Long.parseLong(val));}else{double n=Double.parseDouble(val);if(Double.isFinite(n))j.put(key,n);}}}catch(Exception ignored){}}if(tag.equals("point")){double lat=j.optDouble("lat"),lon=j.optDouble("lon");if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180||j.optLong("t")<=0)throw new IOException("Punto GPS invalido");if(points++==0)first=j.optLong("t");digest(dig,j);g.write(j.toString());g.newLine();}else{m.write(j.toString());m.newLine();}}}if(!root||!closed)throw new EOFException("XML sin cierre");if(points==0)throw new IOException("XML sin puntos");String fp=hex(dig.digest());if(seen.contains(fp))return false;if(CaptureService.isActive()||CaptureService.hasPending(c))throw new IOException("Registro activo");File gf=CaptureService.file(c,id),mf=CaptureService.imu(c,id);if(!imu.renameTo(mf))throw new IOException("No se pudo restaurar sensores");if(!gps.renameTo(gf)){mf.delete();throw new IOException("No se pudo restaurar GPS");}prefs(c).edit().putLong("start_"+id,start>0?start:first).putString("name_"+id,name.toLowerCase(Locale.ROOT).matches(".*\\.(xml|zip|gpx|kml|kmz)$")?"":name).apply();seen.add(fp);return true;}finally{gps.delete();imu.delete();}}
    private static String basename(String name){String n=name==null?"Ruta importada":name.replace('\\','/');return n.substring(n.lastIndexOf('/')+1);}
    private static final class Report {
        int added,duplicates,errors,recovered,points,samples;
        String error="";
        String text(){return "Restauradas: "+added+" · duplicadas omitidas: "+duplicates+" · errores: "+errors+(recovered>0?" · Recuperación parcial: "+recovered+" rutas, "+points+" puntos GPS y "+samples+" muestras de sensores conservados. Faltan datos al final del XML original.":"")+(errors>0?" · "+error:"");}
    }
    private static void entry(Context c,InputStream in,Set<String> seen,String name,Report report)throws Exception{
        File src=File.createTempFile("bg-import-",".xml",c.getCacheDir()),fixed=null;
        try{
            boolean added=false;LegacyXmlRepair.Info recovery=null;boolean broken=false;
            // Parse and spool in one pass. Only malformed legacy input needs a second read.
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(src),65536)){
                Limit lim=new Limit(in);InputStream tee=new FilterInputStream(lim){public int read()throws IOException{int n=super.read();if(n>=0)out.write(n);return n;}public int read(byte[] b,int o,int l)throws IOException{int n=super.read(b,o,l);if(n>0)out.write(b,o,n);return n;}public void close(){}};
                try{added=one(c,tee,seen,basename(name));}catch(org.xmlpull.v1.XmlPullParserException | EOFException bad){broken=true;byte[] b=new byte[65536];while(tee.read(b)!=-1){}}
            }
            if(broken){fixed=File.createTempFile("bg-repair-",".xml",c.getCacheDir());recovery=LegacyXmlRepair.repair(src,fixed);try(InputStream repaired=new BufferedInputStream(new FileInputStream(fixed),65536)){added=one(c,repaired,seen,basename(name));}}
            if(added){report.added++;if(recovery!=null){report.recovered++;report.points+=recovery.points;report.samples+=recovery.samples;}}else report.duplicates++;
        }finally{src.delete();if(fixed!=null)fixed.delete();}
    }
    static String restore(Context c,InputStream in,String name,long size,Progress progress)throws Exception{
        if(size>0)progress.update(0);in=new Counting(in,size,progress);
        Set<String> seen=fingerprints(c);Report report=new Report();PushbackInputStream p=new PushbackInputStream(new BufferedInputStream(in),4);byte[] b=new byte[4];int n=p.read(b);if(n<1)throw new IOException("Archivo vacío");p.unread(b,0,n);
        if(n>=2&&b[0]=='P'&&b[1]=='K'){
            try(ZipInputStream z=new ZipInputStream(p)){ZipEntry e;int count=0;while((e=z.getNextEntry())!=null){if(++count>2000)throw new IOException("Demasiadas entradas ZIP");if(!e.isDirectory()&&e.getName().toLowerCase(Locale.ROOT).endsWith(".xml")){try{entry(c,z,seen,e.getName(),report);}catch(Exception ex){report.errors++;report.error="Al menos un XML no pudo recuperarse.";}}z.closeEntry();}}
        }else{try{entry(c,p,seen,name,report);}catch(Exception ex){report.errors++;report.error="XML inválido o no recuperable. Conserva el original.";}}
        progress.update(100);return report.text();
    }
}
