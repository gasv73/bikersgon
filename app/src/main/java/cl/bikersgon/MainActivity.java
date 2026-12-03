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
    private final Mp4Export mp4=new Mp4Export(this);
    private ValueCallback<Uri[]> picker; private String pendingText,pendingRoute,pendingKmz,pendingRoutePage="history"; private byte[] pendingVideo; private static volatile boolean transferring; private static volatile String transferPhase="idle",transferPage="history",transferMessage=""; private static volatile long transferSeq; private static volatile int transferPercent=-1;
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
        StreetTiles.init(this);web.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;} @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return StreetTiles.get(r.getUrl());} });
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
        @JavascriptInterface public void confirmContinuation(String prior){CaptureService.confirmContinuation(MainActivity.this,prior);}
        @JavascriptInterface public boolean journeyReminder(String id,int hour,int minute){if(!CaptureService.validId(id))return false;return JourneyReminder.schedule(MainActivity.this,id,hour,minute);}
        @JavascriptInterface public void farAcknowledged(String id){if(CaptureService.validId(id))RoutePlaces.prefs(MainActivity.this).edit().putBoolean("far_ack_"+id,true).apply();}
        @JavascriptInterface public String placeData(){return RoutePlaces.data(MainActivity.this);}
        @JavascriptInterface public void placeAction(String key,String action,String value){RoutePlaces.placeAction(MainActivity.this,key,action,value);}
        @JavascriptInterface public String groupTrip(String ids){return RoutePlaces.group(MainActivity.this,ids);}
        @JavascriptInterface public String groupTripManual(String ids){if(transferring||CaptureService.isActive()||CaptureService.hasPending(MainActivity.this))return "";return RoutePlaces.group(MainActivity.this,ids,true);}
        @JavascriptInterface public void requestManualCandidates(int seq,String id){new Thread(()->{String choices=RoutePlaces.manualCandidates(MainActivity.this,id);runOnUiThread(()->js("nativeManualCandidates("+seq+","+JSONObject.quote(choices)+")"));},"manual-continuation").start();}
        @JavascriptInterface public String history(){return CaptureService.history(MainActivity.this);}
        @JavascriptInterface public String transferState(){JSONObject o=new JSONObject();try{o.put("seq",transferSeq);o.put("percent",transferPercent);o.put("phase",transferPhase);o.put("page",transferPage);o.put("message",transferMessage);}catch(Exception ignored){}return o.toString();}
        @JavascriptInterface public void requestHistory(int seq){new Thread(()->{String rows;try{rows=CaptureService.history(MainActivity.this);}catch(Exception e){rows="null";}final String data=rows,places=RoutePlaces.data(MainActivity.this);runOnUiThread(()->js("nativeHistory("+seq+","+JSONObject.quote(data)+","+JSONObject.quote(places)+")"));},"history-read").start();}
        @JavascriptInterface public void renameRoute(String id,String name){if(!transferring)CaptureService.rename(MainActivity.this,id,name);}
        @JavascriptInterface public void deleteRoute(String id){if(!transferring)CaptureService.delete(MainActivity.this,id);}
        @JavascriptInterface public boolean bootPermission(){return android.os.Build.VERSION.SDK_INT<29||checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)==PackageManager.PERMISSION_GRANTED;}
        @JavascriptInterface public void bootSettings(){runOnUiThread(()->{if(android.os.Build.VERSION.SDK_INT==29)requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},105);else if(android.os.Build.VERSION.SDK_INT>=30)startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));});}
        @JavascriptInterface public void exportOriginal(String id,String page){runOnUiThread(()->{if(!CaptureService.validId(id)||CaptureService.isActive()||CaptureService.hasPending(MainActivity.this)||transferring||pendingRoute!=null)return;pendingRoute=id;pendingRoutePage=("capture".equals(page)||"export".equals(page))?page:"history";Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/xml").putExtra(Intent.EXTRA_TITLE,RouteTransfer.exportName(MainActivity.this,id));try{startActivityForResult(i,106);}catch(Exception e){pendingRoute=null;msg("No se pudo abrir exportación.");}});}
        @JavascriptInterface public void saveKmz(String name,String kml){runOnUiThread(()->{if(pendingKmz!=null)return;pendingKmz=kml;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/vnd.google-earth.kmz").putExtra(Intent.EXTRA_TITLE,name);try{startActivityForResult(i,107);}catch(Exception e){pendingKmz=null;msg("No se pudo abrir exportación.");}});}

        @JavascriptInterface public void continueRoute(){runOnUiThread(()->CaptureService.continueRoute(MainActivity.this));}
        @JavascriptInterface public void backupRoutes(){runOnUiThread(()->transferPicker(false));}
        @JavascriptInterface public void restoreRoutes(){runOnUiThread(()->transferPicker(true));}
        @JavascriptInterface public boolean hasGoogleMap(){return BuildConfig.HAS_MAPS_KEY;}
        @JavascriptInterface public void googleRoute(String data){
            if(!isTrialActive())return;
            if(!BuildConfig.HAS_MAPS_KEY){runOnUiThread(()->mapError("Google Maps no configurado. Usa el mapa real OpenStreetMap."));return;}
            if(data==null||data.length()>20000000){runOnUiThread(()->mapError("Ruta demasiado extensa."));return;}
            try {
                try(java.io.FileOutputStream o=new java.io.FileOutputStream(new java.io.File(getCacheDir(),"google-route.json"))){o.write(data.getBytes(StandardCharsets.UTF_8));}
                runOnUiThread(()->{if(isTrialActive()&&!CaptureService.isActive())startActivity(new Intent(MainActivity.this,GoogleRouteActivity.class));else mapError("Detén el registro antes de reproducir.");});
            }catch(Exception e){runOnUiThread(()->mapError("No se pudo preparar el mapa."));}
        }
        @JavascriptInterface public boolean testImport(){return BuildConfig.TEST_IMPORT;}
        @JavascriptInterface public void start(){runOnUiThread(()->{
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},103);return;} startWithNotificationPermission();
        });}
        @JavascriptInterface public void stop(){runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Finalizar ruta").setMessage("¿Confirmas el término de la ruta? Quedará guardada en Mis rutas.").setNegativeButton("Continuar",null).setPositiveButton("Finalizar",(d,w)->CaptureService.requestStop(MainActivity.this)).show());}
        @JavascriptInterface public String videoCapabilities(){return Mp4Encoder.capabilities();}
        @JavascriptInterface public String videoBegin(int width,int height,String name){if(!isTrialActive()||transferring||CaptureService.isActive()||CaptureService.hasPending(MainActivity.this))return "Finaliza el registro antes de generar video";return mp4.begin(width,height,name);}
        @JavascriptInterface public String videoFrame(String jpeg){return mp4.frame(jpeg);}
        @JavascriptInterface public String videoFinish(){return mp4.finish();}
        @JavascriptInterface public String videoAbort(){return mp4.abort();}
        @JavascriptInterface public void videoSaveLast(){mp4.saveLast();}
        @JavascriptInterface public void saveVideo(String name,String base64){runOnUiThread(()->{if(pendingText!=null||pendingVideo!=null)return;try{pendingVideo=android.util.Base64.decode(base64,android.util.Base64.DEFAULT);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/webm");i.putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,102);}catch(Exception e){pendingVideo=null;msg("No se pudo guardar el video.");}});}
        @JavascriptInterface public void save(String name,String content){runOnUiThread(()->{
            if(pendingText!=null||pendingVideo!=null)return; pendingText=content;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(name.endsWith(".kml")?"application/vnd.google-earth.kml+xml":name.endsWith(".gpx")?"application/gpx+xml":"application/xml");i.putExtra(Intent.EXTRA_TITLE,name);
            try{startActivityForResult(i,102);}catch(Exception e){pendingText=null;msg("No se pudo abrir el selector de guardado");}
        });}
    }
    private void transferPicker(boolean restore){if(transferring||CaptureService.isActive()||CaptureService.hasPending(this)){msg("Finaliza la ruta antes de respaldar o restaurar.");return;}Intent i=new Intent(restore?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(restore?"*/*":"application/zip");if(!restore)i.putExtra(Intent.EXTRA_TITLE,"Bikersgon_respaldo_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmm",java.util.Locale.US).format(new java.util.Date())+".zip");try{transferring=true;startActivityForResult(i,restore?109:108);}catch(Exception e){transferring=false;msg("No se pudo abrir el selector.");}}
    private void transferUpdate(String page,String phase,String message){transferPercent="busy".equals(phase)?-1:"success".equals(phase)?100:-1;transferPage=page;transferPhase=phase;transferMessage=message;transferSeq++;js("nativeTransferChanged()");}
    private long documentSize(Uri uri){try(android.database.Cursor q=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){if(q!=null&&q.moveToFirst()&&!q.isNull(0))return q.getLong(0);}catch(Exception ignored){}return -1;}
    private String displayName(Uri uri){try(android.database.Cursor q=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(q!=null&&q.moveToFirst()){String s=q.getString(0);if(s!=null&&!s.isEmpty())return s;}}catch(Exception ignored){}return "archivo XML / ZIP";}
    private void mapError(String s){js("nativeMapMessage("+JSONObject.quote(s)+")");android.widget.Toast.makeText(this,s,android.widget.Toast.LENGTH_LONG).show();}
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
        if(transferring||mp4.busy()||!isTrialActive()||CaptureService.isActive())return;
        LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);
        if(!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)&&!CaptureService.hasPending(this)){msg("Activa el GPS para iniciar.");return;}
        CaptureService.requestStart(this);
    }
    @Override protected void onTrialExpired(){CaptureService.requestStop(this);}
    @Override protected void onDestroy(){mp4.close();if(web!=null)web.destroy();super.onDestroy();}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==Mp4Export.SAVE_REQUEST){mp4.result(c,d);return;}if(r==108||r==109){if(c!=RESULT_OK||d==null||d.getData()==null){transferring=false;transferUpdate("history","cancelled","Operación cancelada.");return;}Uri u=d.getData();String name=displayName(u);transferUpdate("history","busy",(r==109?"Restaurando ":"Respaldando ")+name+"…");new Thread(()->{String message,phase="success";try{if(CaptureService.isActive()||CaptureService.hasPending(this))throw new java.io.IOException("Registro activo");if(r==108){final int[] n={0};VerifiedExport.write(this,u,true,o->n[0]=RouteTransfer.backup(this,o));message="Respaldo verificado: "+n[0]+" rutas.";}else{try(java.io.InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new java.io.IOException();message=RouteTransfer.restore(this,in,name,documentSize(u),percent->{transferPercent=percent;});if(!message.contains("errores: 0")&&message.startsWith("Restauradas: 0 · duplicadas omitidas: 0"))phase="error";else if(message.contains("Recuperación parcial:")||!message.contains("errores: 0"))phase="warning";else if(message.startsWith("Restauradas: 0")&&!message.contains("duplicadas omitidas: 0"))message="El archivo ya estaba restaurado. "+message;else message="Restauración finalizada. "+message;}}}catch(Exception e){android.util.Log.e("Bikersgon","Transferencia",e);phase="error";message="No se pudo completar la operación. Conserva tus archivos originales.";}final String result=message,state=phase;runOnUiThread(()->{transferring=false;transferUpdate("history",state,result);});},"route-transfer").start();return;}if(r==106){String id=pendingRoute,page=pendingRoutePage;pendingRoute=null;if(c==RESULT_OK&&d!=null&&d.getData()!=null&&id!=null){Uri u=d.getData();transferring=true;transferUpdate(page,"busy","Exportando y verificando XML original…");new Thread(()->{String phase="success",message="XML original guardado y verificado.";try{VerifiedExport.write(this,u,false,o->RouteArchive.xml(this,id,o));}catch(Exception e){android.util.Log.e("Bikersgon","Exportación XML",e);phase="error";message="No se pudo verificar la exportación. No uses esa copia como respaldo.";}final String state=phase,result=message;runOnUiThread(()->{transferring=false;transferUpdate(page,state,result);});},"export-route").start();}return;}if(r==107){String k=pendingKmz;pendingKmz=null;if(c==RESULT_OK&&d!=null&&k!=null){try(OutputStream o=getContentResolver().openOutputStream(d.getData());java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(o)){z.putNextEntry(new java.util.zip.ZipEntry("doc.kml"));z.write(k.getBytes(StandardCharsets.UTF_8));z.closeEntry();msg("KMZ guardado.");}catch(Exception e){msg("No se pudo guardar KMZ.");}}return;}if(r==101&&picker!=null){picker.onReceiveValue(c==RESULT_OK&&d!=null&&d.getData()!=null?new Uri[]{d.getData()}:null);picker=null;}else if(r==102){String text=pendingText;byte[] video=pendingVideo;pendingText=null;pendingVideo=null;if(c==RESULT_OK&&d!=null&&(text!=null||video!=null)){try(OutputStream o=getContentResolver().openOutputStream(d.getData())){if(o==null)throw new Exception();o.write(video!=null?video:text.getBytes(StandardCharsets.UTF_8));msg("Archivo guardado.");}catch(Exception e){msg("No se pudo guardar el archivo.");}}}}
}
