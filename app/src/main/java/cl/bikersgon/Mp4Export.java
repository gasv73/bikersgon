package cl.bikersgon;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.WindowManager;
import org.json.JSONObject;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.*;

/** WebView submits one frame at a time. EGL/codec operations always share one worker. */
final class Mp4Export {
    static final int SAVE_REQUEST=110;
    private final MainActivity activity;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->new Thread(r,"bikersgon-mp4"));
    private Mp4Encoder encoder;
    private File working;
    private String workingName;
    private volatile File lastFile;
    private volatile String lastName="Bikersgon.mp4";
    private volatile boolean busy,saving,destroyed;
    Mp4Export(MainActivity a){activity=a;}
    boolean busy(){return busy||saving;}
    private String error(Throwable e){Throwable t=e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;String m=t.getMessage();return m==null?t.getClass().getSimpleName():m;}
    private String call(Callable<String> c){if(destroyed)return "Actividad cerrada";try{return worker.submit(c).get();}catch(Exception e){return error(e);}}
    private void screen(boolean on){activity.runOnUiThread(()->{if(on)activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);});}
    String begin(int w,int h,String name){if(busy()||destroyed)return "Ya hay una exportación activa";if(!Mp4Encoder.validSize(w,h))return "Resolución inválida";busy=true;screen(true);String reply=call(()->{try{working=File.createTempFile("bg-video-",".mp4",activity.getCacheDir());encoder=new Mp4Encoder(working,w,h);workingName=name!=null&&name.matches("Bikersgon_[A-Za-z0-9_-]+\\.mp4")?name:"Bikersgon.mp4";return "";}catch(Exception e){discard();return error(e);}});if(!reply.isEmpty()){busy=false;screen(false);}return reply;}
    String frame(String data){if(!busy)return "No hay exportación activa";return call(()->{try{if(encoder==null)throw new IOException("No hay codificador");encoder.frame(data);return "";}catch(Exception e){discard();return error(e);}});}
    String finish(){if(!busy)return "No hay exportación activa";String response=call(()->{try{if(encoder==null)throw new IOException("No hay codificador");JSONObject result=encoder.finish();encoder=null;File old=lastFile;lastFile=working;lastName=workingName;working=null;if(old!=null)old.delete();return result.toString();}catch(Exception e){discard();return error(e);}});busy=false;screen(false);return response;}
    String abort(){String r=call(()->{discard();return "";});busy=false;screen(false);return r;}
    private void discard(){if(encoder!=null){encoder.close();encoder=null;}if(working!=null){working.delete();working=null;}}
    void saveLast(){activity.runOnUiThread(()->{if(destroyed||busy()||lastFile==null||!lastFile.isFile()){message("No hay un MP4 listo para guardar.");return;}saving=true;try{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4").putExtra(Intent.EXTRA_TITLE,lastName);activity.startActivityForResult(i,SAVE_REQUEST);}catch(Exception e){saving=false;message("No se pudo abrir el guardado. Puedes reintentar.");}});}
    void result(int code,Intent data){if(code!=Activity.RESULT_OK||data==null||data.getData()==null){saving=false;message("Guardado cancelado. Puedes guardar el último MP4 sin generarlo de nuevo.");return;}File f=lastFile;Uri uri=data.getData();worker.submit(()->{String msg;try{if(f==null)throw new IOException("Sin archivo");byte[] expected=digest(new FileInputStream(f));try(InputStream in=new FileInputStream(f);OutputStream o=activity.getContentResolver().openOutputStream(uri,"wt")){if(o==null)throw new IOException("Destino no disponible");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)o.write(b,0,n);o.flush();}InputStream check=activity.getContentResolver().openInputStream(uri);if(check==null||!Arrays.equals(expected,digest(check)))throw new IOException("No se pudo verificar la copia");msg="MP4 guardado y verificado.";}catch(Exception e){msg="No se pudo guardar el MP4: "+error(e)+". Puedes reintentar.";}saving=false;message(msg);});}
    private static byte[] digest(InputStream source)throws Exception{try(InputStream in=source){MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);return d.digest();}}
    private void message(String s){activity.runOnUiThread(()->{if(!destroyed){activity.js("nativeMp4Message("+JSONObject.quote(s)+")");android.widget.Toast.makeText(activity,s,android.widget.Toast.LENGTH_LONG).show();}});}
    void close(){destroyed=true;worker.submit(()->{discard();File f=lastFile;if(f!=null)f.delete();lastFile=null;});worker.shutdown();}
}
