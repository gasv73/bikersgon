package cl.bikersgon;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.*;
import android.net.Uri;
import android.webkit.*;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends TrialActivity {
    private WebView web;
    private ValueCallback<Uri[]> picker; private String pendingText,pendingRoute,pendingKmz; private byte[] pendingVideo; private boolean transferring;
    @Override protected void onTrialReady() {
        web=new WebView(this);
        android.widget.FrameLayout root=new android.widget.FrameLayout(this);
        root.setBackgroundColor(0xff10191e);
        root.addView(web,new android.widget.FrameLayout.LayoutParams(-1,-1));
        if(android.os.Build.VERSION.SDK_INT>=35){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets bars=i.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return i;
            });
        }else{
            getWindow().setStatusBarColor(0xff10191e);getWindow().setNavigationBarColor(0xff10191e);
        }
        getWindow().getDecorView().setSystemUiVisibility(0);
        if(android.os.Build.VERSION.SDK_INT>=30){android.view.WindowInsetsController c=getWindow().getInsetsController();if(c!=null)c.setSystemBarsAppearance(0,android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);}
        setContentView(root);root.post(root::requestApplyInsets);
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
        @JavascriptInterface public String appVersion(){return BuildConfig.VERSION_NAME;}
        @JavascriptInterface public String captureStatus(){return CaptureService.status(MainActivity.this);}
        @JavascriptInterface public String capturePoints(String id){return CaptureService.points(MainActivity.this,id);}
        @JavascriptInterface public String history(){return CaptureService.history(MainActivity.this);}
        @JavascriptInterface public void renameRoute(String id,String name){CaptureService.rename(MainActivity.this,id,name);}
        @JavascriptInterface public void deleteRoute(String id){CaptureService.delete(MainActivity.this,id);}
        @JavascriptInterface public boolean bootPermission(){return android.os.Build.VERSION.SDK_INT<29||checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)==PackageManager.PERMISSION_GRANTED;}
        @JavascriptInterface public void bootSettings(){runOnUiThread(()->{if(android.os.Build.VERSION.SDK_INT==29)requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},105);else if(android.os.Build.VERSION.SDK_INT>=30)startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));});}
        @JavascriptInterface public void exportOriginal(String id){runOnUiThread(()->{if(!CaptureService.validId(id)||CaptureService.isActive()||pendingRoute!=null)return;pendingRoute=id;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/xml").putExtra(Intent.EXTRA_TITLE,RouteTransfer.exportName(MainActivity.this,id));try{startActivityForResult(i,106);}catch(Exception e){pendingRoute=null;msg("No se pudo abrir exportación.");}});}
        @JavascriptInterface public void saveKmz(String name,String kml){runOnUiThread(()->{if(pendingKmz!=null)return;pendingKmz=kml;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/vnd.google-earth.kmz").putExtra(Intent.EXTRA_TITLE,name);try{startActivityForResult(i,107);}catch(Exception e){pendingKmz=null;msg("No se pudo abrir exportación.");}});}

        @JavascriptInterface public void continueRoute(){runOnUiThread(()->CaptureService.continueRoute(MainActivity.this));}
        @JavascriptInterface public void backupRoutes(){runOnUiThread(()->transferPicker(false));}
        @JavascriptInterface public void restoreRoutes(){runOnUiThread(()->transferPicker(true));}
        @JavascriptInterface public void googleRoute(String data){
            if(!isTrialActive())return;
            if(!BuildConfig.HAS_MAPS_KEY){runOnUiThread(()->msg("Falta configurar MAPS_API_KEY en GitHub Actions y recompilar."));return;}
            if(data==null||data.length()>20000000){runOnUiThread(()->msg("Ruta demasiado extensa."));return;}
            try {
                try(java.io.FileOutputStream o=new java.io.FileOutputStream(new java.io.File(getCacheDir(),"google-route.json"))){o.write(data.getBytes(StandardCharsets.UTF_8));}
                runOnUiThread(()->{if(isTrialActive()&&!CaptureService.isActive())startActivity(new Intent(MainActivity.this,GoogleRouteActivity.class));else msg("Detén el registro antes de reproducir.");});
            }catch(Exception e){runOnUiThread(()->msg("No se pudo preparar el mapa."));}
        }
        @JavascriptInterface public boolean testImport(){return BuildConfig.TEST_IMPORT;}
        @JavascriptInterface public void start(){runOnUiThread(()->{
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},103);return;} startWithNotificationPermission();
        });}
        @JavascriptInterface public void stop(){runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Finalizar ruta").setMessage("¿Confirmas el término de la ruta? Quedará guardada en Mis rutas.").setNegativeButton("Continuar",null).setPositiveButton("Finalizar",(d,w)->CaptureService.requestStop(MainActivity.this)).show());}
        @JavascriptInterface public void saveVideo(String name,String base64){runOnUiThread(()->{if(pendingText!=null||pendingVideo!=null)return;try{pendingVideo=android.util.Base64.decode(base64,android.util.Base64.DEFAULT);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/webm");i.putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,102);}catch(Exception e){pendingVideo=null;msg("No se pudo guardar el video.");}});}
        @JavascriptInterface public void save(String name,String content){runOnUiThread(()->{
            if(pendingText!=null||pendingVideo!=null)return; pendingText=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(name.endsWith(".kml")?"application/vnd.google-earth.kml+xml":name.endsWith(".gpx")?"application/gpx+xml":"application/xml");i.putExtra(Intent.EXTRA_TITLE,name);
            try{startActivityForResult(i,102);}catch(Exception e){pendingText=null;msg("No se pudo abrir el selector de guardado");}
        });}
    }
    private void transferPicker(boolean restore){if(transferring||CaptureService.isActive()||CaptureService.hasPending(this)){msg("Finaliza la ruta antes de respaldar o restaurar.");return;}Intent i=new Intent(restore?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(restore?"*/*":"application/zip");if(!restore)i.putExtra(Intent.EXTRA_TITLE,"Bikersgon_respaldo_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmm",java.util.Locale.US).format(new java.util.Date())+".zip");try{transferring=true;startActivityForResult(i,restore?109:108);}catch(Exception e){transferring=false;msg("No se pudo abrir el selector.");}}
    void js(String s){if(web!=null)web.evaluateJavascript(s,null);} void msg(String s){js("nativeMessage("+JSONObject.quote(s)+")");}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
        super.onRequestPermissionsResult(r,p,g);
        if(r==103){if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)startWithNotificationPermission();else msg("Se necesita permiso de ubicación precisa para grabar.");}
        else if(r==104)startCapture();
    }
    private void startWithNotificationPermission(){
        if(!isTrialActive()||CaptureService.isActive())return;
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(MODE_PRIVATE).getBoolean("notification_asked",false)){
            getPreferences(MODE_PRIVATE).edit().putBoolean("notification_asked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},104);return;
        }
        startCapture();
    }
    void startCapture(){
        if(transferring||!isTrialActive()||CaptureService.isActive())return;
        LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)&&!CaptureService.hasPending(this)){msg("Activa el GPS para iniciar.");return;}
        CaptureService.requestStart(this);
    }
    @Override protected void onTrialExpired(){CaptureService.requestStop(this);}
    @Override protected void onDestroy(){if(web!=null)web.destroy();super.onDestroy();}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==108||r==109){if(c!=RESULT_OK||d==null||d.getData()==null){transferring=false;return;}Uri u=d.getData();new Thread(()->{String m;try{if(CaptureService.isActive()||CaptureService.hasPending(this))throw new java.io.IOException("Registro activo");if(r==108){try(OutputStream o=getContentResolver().openOutputStream(u)){if(o==null)throw new java.io.IOException();m="Respaldo guardado: "+RouteTransfer.backup(this,o)+" rutas.";}}else{try(java.io.InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new java.io.IOException();m=RouteTransfer.restore(this,in);}}}catch(Exception e){m="Error de respaldo/restauración: "+e.getMessage();}final String result=m;runOnUiThread(()->{transferring=false;msg(result);js("refreshRoutes()");});},"route-transfer").start();return;}if(r==106){String id=pendingRoute;pendingRoute=null;if(c==RESULT_OK&&d!=null&&id!=null){Uri u=d.getData();new Thread(()->{try(OutputStream o=getContentResolver().openOutputStream(u)){if(o==null)throw new Exception();RouteArchive.xml(this,id,o);runOnUiThread(()->msg("XML original guardado."));}catch(Exception e){runOnUiThread(()->msg("No se pudo exportar XML: "+e.getMessage()));}},"export-route").start();}return;}if(r==107){String k=pendingKmz;pendingKmz=null;if(c==RESULT_OK&&d!=null&&k!=null){try(OutputStream o=getContentResolver().openOutputStream(d.getData());java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(o)){z.putNextEntry(new java.util.zip.ZipEntry("doc.kml"));z.write(k.getBytes(StandardCharsets.UTF_8));z.closeEntry();msg("KMZ guardado.");}catch(Exception e){msg("No se pudo guardar KMZ.");}}return;}if(r==101&&picker!=null){picker.onReceiveValue(c==RESULT_OK&&d!=null&&d.getData()!=null?new Uri[]{d.getData()}:null);picker=null;}else if(r==102){String text=pendingText;byte[] video=pendingVideo;pendingText=null;pendingVideo=null;if(c==RESULT_OK&&d!=null&&(text!=null||video!=null)){try(OutputStream o=getContentResolver().openOutputStream(d.getData())){if(o==null)throw new Exception();o.write(video!=null?video:text.getBytes(StandardCharsets.UTF_8));msg("Archivo guardado.");}catch(Exception e){msg("No se pudo guardar el archivo.");}}}}
}
