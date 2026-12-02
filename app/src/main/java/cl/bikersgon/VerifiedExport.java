package cl.bikersgon;

import android.content.Context;
import android.net.Uri;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.*;

/** Build a complete temporary file first; publish only after validation and verify destination. */
final class VerifiedExport {
    interface Producer { void write(OutputStream out)throws Exception; }
    static void verifyXml(InputStream in)throws Exception {
        XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);p.setInput(in,"UTF-8");
        boolean root=false,closed=false;int points=0;
        for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.nextToken()){
            if(e==XmlPullParser.DOCDECL)throw new IOException("DTD no permitido");
            if(e==XmlPullParser.START_TAG){if(p.getDepth()==1){if(!"bikersgon".equals(p.getName()))throw new IOException("XML no reconocido");root=true;}if("point".equals(p.getName()))points++;}
            if(e==XmlPullParser.END_TAG&&p.getDepth()==1&&"bikersgon".equals(p.getName()))closed=true;
        }
        if(!root||!closed||points==0)throw new IOException("XML sin cierre o sin puntos GPS");
    }
    private static void verifyZip(File f)throws Exception{
        try(ZipFile z=new ZipFile(f)){
            java.util.Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){ZipEntry e=entries.nextElement();if(!e.isDirectory()){if(!e.getName().endsWith(".xml"))throw new IOException("Entrada ZIP inesperada");try(InputStream in=z.getInputStream(e)){verifyXml(in);}}}
        }
    }
    private static byte[] digest(InputStream in)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);return d.digest();}
    static void write(Context c,Uri uri,boolean zip,Producer producer)throws Exception{
        File temp=File.createTempFile("bg-export-",zip?".zip":".xml",c.getCacheDir());
        try{
            try(OutputStream o=new BufferedOutputStream(new FileOutputStream(temp))){producer.write(o);}
            try(RandomAccessFile f=new RandomAccessFile(temp,"rw")){f.getFD().sync();}
            if(zip)verifyZip(temp);else try(InputStream in=new BufferedInputStream(new FileInputStream(temp))){verifyXml(in);}
            byte[] expected;try(InputStream in=new FileInputStream(temp)){expected=digest(in);}
            try(InputStream in=new BufferedInputStream(new FileInputStream(temp));OutputStream o=c.getContentResolver().openOutputStream(uri,"wt")){
                if(o==null)throw new IOException("Destino no disponible");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)o.write(b,0,n);o.flush();
            }
            try(InputStream in=c.getContentResolver().openInputStream(uri)){if(in==null||!Arrays.equals(expected,digest(in)))throw new IOException("No se pudo verificar la copia guardada");}
        }finally{temp.delete();}
    }
}
