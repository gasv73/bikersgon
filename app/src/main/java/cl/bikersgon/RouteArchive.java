package cl.bikersgon;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.json.*;
final class RouteArchive {
    static void xml(Context c,String id,OutputStream out)throws IOException{
        if(!CaptureService.validId(id)||!CaptureService.file(c,id).isFile())throw new IOException("Ruta no encontrada");
        BufferedWriter w=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8));
        w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<bikersgon version=\"0.2.5\" speedUnit=\"km/h\" start=\""+RouteTransfer.start(c,id,0)+"\" name=\""+RouteTransfer.escape(c.getSharedPreferences("capture_state",0).getString("name_"+id,""))+"\">\n<recorrido>\n");
        rows(w,CaptureService.file(c,id),"point");w.write("</recorrido>\n<sensores frecuenciaObjetivoHz=\"20\">\n");
        if(CaptureService.imu(c,id).isFile())rows(w,CaptureService.imu(c,id),"sample");w.write("</sensores>\n</bikersgon>\n");w.flush();
    }
    private static void rows(BufferedWriter w,File f,String tag)throws IOException{try(BufferedReader r=CaptureService.reader(f)){String s;while((s=r.readLine())!=null){JSONObject j;try{j=new JSONObject(s);}catch(JSONException e){continue;}w.write("<"+tag);java.util.Iterator<String> keys=j.keys();while(keys.hasNext()){String k=keys.next();Object x=j.opt(k);if(k.matches("[a-zA-Z][a-zA-Z0-9]*")&&x instanceof Number){String v=k.equals("t")&&tag.equals("point")?Instant.ofEpochMilli(((Number)x).longValue()).toString():x.toString();w.write(" "+(k.equals("t")&&tag.equals("point")?"time":k)+"=\""+v+"\"");}}w.write("/>\n");}}}
    static void archive(Context c,String id){if(!CaptureService.validId(id))return;File f=new File(CaptureService.folder(c),id+".xml"),tmp=new File(f.getPath()+".tmp");try(FileOutputStream o=new FileOutputStream(tmp)){xml(c,id,o);o.getFD().sync();}catch(IOException e){tmp.delete();return;}if(!tmp.renameTo(f))tmp.delete();}
}
