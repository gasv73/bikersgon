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
    private ValueCallback<Uri[]> picker; private String pendingText; private byte[] pendingVideo;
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
        @JavascriptInterface public void stop(){runOnUiThread(()->CaptureService.requestStop(MainActivity.this));}
        @JavascriptInterface public void saveVideo(String base64){runOnUiThread(()->{if(pendingText!=null||pendingVideo!=null)return;try{pendingVideo=android.util.Base64.decode(base64,android.util.Base64.DEFAULT);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/webm");i.putExtra(Intent.EXTRA_TITLE,"bikersgon-recorrido.webm");startActivityForResult(i,102);}catch(Exception e){pendingVideo=null;msg("No se pudo guardar el video.");}});}
        @JavascriptInterface public void save(String name,String content){runOnUiThread(()->{
            if(pendingText!=null||pendingVideo!=null)return; pendingText=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(name.endsWith(".kml")?"application/vnd.google-earth.kml+xml":"application/xml");i.putExtra(Intent.EXTRA_TITLE,name);
            try{startActivityForResult(i,102);}catch(Exception e){pendingText=null;msg("No se pudo abrir el selector de guardado");}
        });}
    }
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
        if(!isTrialActive()||CaptureService.isActive())return;
        LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)){msg("Activa el GPS para iniciar.");return;}
        CaptureService.requestStart(this);
    }
    @Override protected void onTrialExpired(){CaptureService.requestStop(this);}
    @Override protected void onDestroy(){if(web!=null)web.destroy();super.onDestroy();}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==101&&picker!=null){picker.onReceiveValue(c==RESULT_OK&&d!=null&&d.getData()!=null?new Uri[]{d.getData()}:null);picker=null;}else if(r==102){String text=pendingText;byte[] video=pendingVideo;pendingText=null;pendingVideo=null;if(c==RESULT_OK&&d!=null&&(text!=null||video!=null)){try(OutputStream o=getContentResolver().openOutputStream(d.getData())){if(o==null)throw new Exception();o.write(video!=null?video:text.getBytes(StandardCharsets.UTF_8));msg("Archivo guardado.");}catch(Exception e){msg("No se pudo guardar el archivo.");}}}}
}
