package cl.bikersgon;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.*;
import android.location.*;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import android.view.WindowManager;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends TrialActivity implements SensorEventListener, LocationListener {
    private WebView web; private LocationManager lm; private SensorManager sm;
    private ValueCallback<Uri[]> picker; private String pendingText; private byte[] pendingVideo; private boolean recording;
    private double roll=Double.NaN, pitch=Double.NaN, gx=Double.NaN, gy=Double.NaN, gz=Double.NaN;
    private final float[] matrix=new float[9], orient=new float[3];
    @Override protected void onTrialReady() {
        web=new WebView(this); setContentView(web);
        if(android.os.Build.VERSION.SDK_INT>=35) { web.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets bars=i.getInsets(android.view.WindowInsets.Type.systemBars()); v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return i;}); web.requestApplyInsets(); }
        lm=(LocationManager)getSystemService(LOCATION_SERVICE); sm=(SensorManager)getSystemService(SENSOR_SERVICE);
        WebSettings s=web.getSettings(); s.setJavaScriptEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(true); s.setDomStorageEnabled(true); s.setAllowFileAccessFromFileURLs(false); s.setAllowUniversalAccessFromFileURLs(false);
        web.addJavascriptInterface(new Bridge(),"NativeBikersgon");
        web.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;} });
        web.setWebChromeClient(new WebChromeClient(){ @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams params){
            if(!BuildConfig.TEST_IMPORT){cb.onReceiveValue(null);return true;} if(picker!=null)picker.onReceiveValue(null);picker=cb;
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");try{startActivityForResult(i,101);}catch(Exception e){picker.onReceiveValue(null);picker=null;}return true;
        }});
        web.loadUrl("file:///android_asset/index.html");
    }
    public class Bridge {
        @JavascriptInterface public String trialInfo(){return TrialGate.info();}
        @JavascriptInterface public void googleRoute(String data){
            if(!isTrialActive())return;
            if(!BuildConfig.HAS_MAPS_KEY){runOnUiThread(()->msg("Falta configurar MAPS_API_KEY en GitHub Actions y recompilar."));return;}
            if(data==null||data.length()>20000000){runOnUiThread(()->msg("Ruta demasiado extensa."));return;}
            try {
                try(java.io.FileOutputStream o=new java.io.FileOutputStream(new java.io.File(getCacheDir(),"google-route.json"))){o.write(data.getBytes(StandardCharsets.UTF_8));}
                runOnUiThread(()->{if(isTrialActive()&&!recording)startActivity(new Intent(MainActivity.this,GoogleRouteActivity.class));else msg("Detén el registro antes de reproducir.");});
            }catch(Exception e){runOnUiThread(()->msg("No se pudo preparar el mapa."));}
        }
        @JavascriptInterface public boolean testImport(){return BuildConfig.TEST_IMPORT;}
        @JavascriptInterface public void start(){runOnUiThread(()->{
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},103);return;} startCapture();
        });}
        @JavascriptInterface public void stop(){runOnUiThread(()->stopCapture(true));}
        @JavascriptInterface public void saveVideo(String base64){runOnUiThread(()->{if(pendingText!=null||pendingVideo!=null)return;try{pendingVideo=android.util.Base64.decode(base64,android.util.Base64.DEFAULT);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/webm");i.putExtra(Intent.EXTRA_TITLE,"bikersgon-recorrido.webm");startActivityForResult(i,102);}catch(Exception e){pendingVideo=null;msg("No se pudo guardar el video.");}});}
        @JavascriptInterface public void save(String name,String content){runOnUiThread(()->{
            if(pendingText!=null||pendingVideo!=null)return; pendingText=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(name.endsWith(".kml")?"application/vnd.google-earth.kml+xml":"application/xml");i.putExtra(Intent.EXTRA_TITLE,name);
            try{startActivityForResult(i,102);}catch(Exception e){pendingText=null;msg("No se pudo abrir el selector de guardado");}
        });}
    }
    void js(String s){if(web!=null)web.evaluateJavascript(s,null);} void msg(String s){js("nativeMessage("+JSONObject.quote(s)+")");}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==103){if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)startCapture();else msg("Se necesita permiso de ubicación precisa para grabar.");}}
    void startCapture(){if(recording||!isTrialActive())return;try{
        if(!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)){msg("Activa el GPS para iniciar.");return;}
        roll=pitch=gx=gy=gz=Double.NaN; recording=true;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Sensor rot=sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR), gyro=sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if(rot!=null)sm.registerListener(this,rot,SensorManager.SENSOR_DELAY_GAME);if(gyro!=null)sm.registerListener(this,gyro,SensorManager.SENSOR_DELAY_GAME);
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,this);js("nativeStarted()");
    }catch(Exception e){stopCapture(false);msg("No se pudo iniciar el GPS: "+e.getMessage());}}
    void stopCapture(boolean notify){if(!recording)return;recording=false;lm.removeUpdates(this);sm.unregisterListener(this);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(notify)js("nativeStopped()");}
    @Override public void onSensorChanged(SensorEvent e){if(e.sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){SensorManager.getRotationMatrixFromVector(matrix,e.values);SensorManager.getOrientation(matrix,orient);pitch=Math.toDegrees(orient[1]);roll=Math.toDegrees(orient[2]);}else if(e.sensor.getType()==Sensor.TYPE_GYROSCOPE){gx=Math.toDegrees(e.values[0]);gy=Math.toDegrees(e.values[1]);gz=Math.toDegrees(e.values[2]);}}
    @Override public void onAccuracyChanged(Sensor s,int a){}
    private void num(JSONObject j,String k,double v)throws Exception{if(Double.isFinite(v))j.put(k,v);}
    @Override public void onLocationChanged(Location l){if(!recording)return;try{JSONObject j=new JSONObject();j.put("lat",l.getLatitude());j.put("lon",l.getLongitude());j.put("t",l.getTime());j.put("seg",0);if(l.hasAltitude())num(j,"alt",l.getAltitude());if(l.hasAccuracy())num(j,"acc",l.getAccuracy());if(l.hasSpeed())num(j,"speed",l.getSpeed()*3.6);num(j,"roll",roll);num(j,"pitch",pitch);num(j,"gx",gx);num(j,"gy",gy);num(j,"gz",gz);js("nativePoint("+j.toString()+")");}catch(Exception ignored){}}
    @Override public void onProviderEnabled(String p){} @Override public void onProviderDisabled(String p){if(recording)msg("GPS desactivado: no se recibirán nuevos puntos.");} @Override public void onStatusChanged(String p,int s,Bundle b){}
    @Override protected void onStop(){super.onStop();if(recording){stopCapture(true);msg("Registro detenido al salir de la aplicación (versión de prueba).");}}
    @Override protected void onTrialExpired(){if(recording)stopCapture(true);}
    @Override protected void onDestroy(){stopCapture(false);if(web!=null)web.destroy();super.onDestroy();}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==101&&picker!=null){picker.onReceiveValue(c==RESULT_OK&&d!=null&&d.getData()!=null?new Uri[]{d.getData()}:null);picker=null;}else if(r==102){String text=pendingText;byte[] video=pendingVideo;pendingText=null;pendingVideo=null;if(c==RESULT_OK&&d!=null&&(text!=null||video!=null)){try(OutputStream o=getContentResolver().openOutputStream(d.getData())){if(o==null)throw new Exception();o.write(video!=null?video:text.getBytes(StandardCharsets.UTF_8));msg("Archivo guardado.");}catch(Exception e){msg("No se pudo guardar el archivo.");}}}}
}
