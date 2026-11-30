package cl.bikersgon;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.*;
import android.location.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** GPS and orientation capture owned by a location foreground service, not the Activity. */
public final class CaptureService extends Service implements SensorEventListener, LocationListener {
    private static final String CHANNEL="bikersgon_capture", STOP="cl.bikersgon.STOP_CAPTURE";
    private static final int NOTIFICATION=701;
    private static final Object LOCK=new Object();
    private static boolean running,starting,loaded;
    private static String session="",message="";
    private static int count;
    private static double lastSpeed=Double.NaN;
    private static File folder(Context c){return new File(c.getFilesDir(),"captures");}
    private static File file(Context c,String id){return new File(folder(c),id+".jsonl");}
    private static boolean validId(String id){return id!=null&&id.matches("[0-9a-f-]{36}");}
    private static void loadLatest(Context c){ // caller holds LOCK
        if(loaded)return;loaded=true;
        String id=c.getSharedPreferences("capture_state",MODE_PRIVATE).getString("latest","");
        if(!validId(id)||!file(c,id).isFile())return;
        session=id;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(file(c,id)),StandardCharsets.UTF_8))){
            String s;while((s=r.readLine())!=null){try{JSONObject p=new JSONObject(s);count++;lastSpeed=p.optDouble("speed",Double.NaN);}catch(JSONException ignored){}}
        }catch(IOException e){message="No se pudo leer todo el último registro.";}
    }
    static boolean isActive(){synchronized(LOCK){return starting||running;}}
    static void requestStart(Context c){
        synchronized(LOCK){if(starting||running)return;starting=true;message="";}
        try{c.startForegroundService(new Intent(c,CaptureService.class));}
        catch(RuntimeException e){synchronized(LOCK){starting=false;message="No se pudo iniciar el servicio GPS: "+e.getMessage();}}
    }
    static void requestStop(Context c){c.stopService(new Intent(c,CaptureService.class));}
    static String status(Context c){synchronized(LOCK){loadLatest(c);JSONObject j=new JSONObject();try{
        j.put("running",running);j.put("starting",starting);j.put("session",session);j.put("count",count);j.put("message",message);if(Double.isFinite(lastSpeed))j.put("speed",lastSpeed);
    }catch(JSONException ignored){}return j.toString();}}
    static String points(Context c,String id){
        if(!validId(id))return "[]";
        synchronized(LOCK){if((running||starting)&&id.equals(session))return "[]";}
        // A completed session is immutable; a partial final line after process death is ignored.
        StringBuilder b=new StringBuilder("[");boolean first=true;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(file(c,id)),StandardCharsets.UTF_8))){
            String s;while((s=r.readLine())!=null){try{JSONObject p=new JSONObject(s);if(!first)b.append(',');b.append(p.toString());first=false;}catch(JSONException ignored){}}
        }catch(IOException e){return "null";}
        return b.append(']').toString();
    }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LocationManager lm;private SensorManager sm;private PowerManager.WakeLock wake;
    private FileOutputStream output;private BufferedWriter writer;private boolean capturing;
    private double roll=Double.NaN,pitch=Double.NaN,gx=Double.NaN,gy=Double.NaN,gz=Double.NaN;
    private final float[] matrix=new float[9],orient=new float[3];
    private final Runnable trialCheck=new Runnable(){public void run(){if(!capturing)return;if(!TrialGate.valid()){finishCapture("Prueba vencida o sin hora validada. Registro conservado.");stopSelf();return;}handler.postDelayed(this,1000);}};
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate();lm=(LocationManager)getSystemService(LOCATION_SERVICE);sm=(SensorManager)getSystemService(SENSOR_SERVICE);NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Registro de ruta",NotificationManager.IMPORTANCE_LOW));}
    private Notification notification(int n){
        Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopPi=PendingIntent.getService(this,1,new Intent(this,CaptureService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("Bikersgon · GPS activo")
            .setContentText(n+" puntos registrados · sigue grabando en segundo plano").setContentIntent(openPi).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Detener registro",stopPi).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&STOP.equals(intent.getAction())){finishCapture("Registro detenido desde la notificación.");stopSelf();return START_NOT_STICKY;}
        if(capturing)return START_NOT_STICKY;
        try{
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION,notification(0),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(NOTIFICATION,notification(0));
            TrialGate.restore(this);
            if(!TrialGate.valid())throw new IllegalStateException("Prueba vencida o sin hora validada.");
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Falta permiso de ubicación precisa.");
            if(!lm.isProviderEnabled(LocationManager.GPS_PROVIDER))throw new IllegalStateException("Activa el GPS.");
            File dir=folder(this);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("No se pudo crear el directorio de rutas.");
            String id=UUID.randomUUID().toString();output=new FileOutputStream(file(this,id));writer=new BufferedWriter(new OutputStreamWriter(output,StandardCharsets.UTF_8));
            synchronized(LOCK){if(!getSharedPreferences("capture_state",MODE_PRIVATE).edit().putString("latest",id).commit())throw new IOException("No se pudo guardar la referencia de la ruta.");loaded=true;session=id;count=0;lastSpeed=Double.NaN;message="";}
            capturing=true;
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Bikersgon:RouteCapture");wake.setReferenceCounted(false);wake.acquire();
            Sensor rot=sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR),gyro=sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
            if(rot!=null)sm.registerListener(this,rot,SensorManager.SENSOR_DELAY_GAME);if(gyro!=null)sm.registerListener(this,gyro,SensorManager.SENSOR_DELAY_GAME);
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,this);
            synchronized(LOCK){running=true;starting=false;}
            handler.post(trialCheck);
        }catch(Exception e){finishCapture("No se pudo iniciar el GPS: "+e.getMessage());stopSelf();}
        return START_NOT_STICKY;
    }
    private void finishCapture(String reason){
        capturing=false;handler.removeCallbacks(trialCheck);
        if(lm!=null)try{lm.removeUpdates(this);}catch(Exception ignored){}
        if(sm!=null)sm.unregisterListener(this);
        if(writer!=null){try{writer.flush();if(output!=null)output.getFD().sync();}catch(IOException ignored){}try{writer.close();}catch(IOException ignored){}writer=null;}
        if(output!=null){try{output.close();}catch(IOException ignored){}output=null;}
        if(wake!=null&&wake.isHeld())wake.release();wake=null;
        synchronized(LOCK){if(reason!=null&&!reason.isEmpty())message=reason;else if(running&&message.isEmpty())message="Registro detenido. Datos conservados.";running=false;starting=false;}
        stopForeground(STOP_FOREGROUND_REMOVE);
    }
    @Override public void onDestroy(){finishCapture(null);super.onDestroy();}
    @Override public void onSensorChanged(SensorEvent e){if(!capturing)return;if(e.sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){SensorManager.getRotationMatrixFromVector(matrix,e.values);SensorManager.getOrientation(matrix,orient);pitch=Math.toDegrees(orient[1]);roll=Math.toDegrees(orient[2]);}else if(e.sensor.getType()==Sensor.TYPE_GYROSCOPE){gx=Math.toDegrees(e.values[0]);gy=Math.toDegrees(e.values[1]);gz=Math.toDegrees(e.values[2]);}}
    @Override public void onAccuracyChanged(Sensor s,int a){}
    private void num(JSONObject j,String k,double v)throws JSONException{if(Double.isFinite(v))j.put(k,v);}
    @Override public void onLocationChanged(Location l){if(!capturing)return;if(!TrialGate.valid()){finishCapture("Periodo de prueba finalizado. Registro conservado.");stopSelf();return;}
        try{JSONObject j=new JSONObject();j.put("lat",l.getLatitude());j.put("lon",l.getLongitude());j.put("t",l.getTime());j.put("seg",0);if(l.hasAltitude())num(j,"alt",l.getAltitude());if(l.hasAccuracy())num(j,"acc",l.getAccuracy());if(l.hasSpeed())num(j,"speed",l.getSpeed()*3.6);num(j,"roll",roll);num(j,"pitch",pitch);num(j,"gx",gx);num(j,"gy",gy);num(j,"gz",gz);
            writer.write(j.toString());writer.newLine();writer.flush();int n;synchronized(LOCK){n=++count;lastSpeed=j.optDouble("speed",Double.NaN);message="";}
            if(n%10==0){output.getFD().sync();try{getSystemService(NotificationManager.class).notify(NOTIFICATION,notification(n));}catch(RuntimeException ignored){}}
        }catch(Exception e){finishCapture("Error guardando la ruta: "+e.getMessage());stopSelf();}}
    @Override public void onProviderEnabled(String p){synchronized(LOCK){message="";}}
    @Override public void onProviderDisabled(String p){synchronized(LOCK){message="GPS desactivado: esperando señal.";}}
    @Override public void onStatusChanged(String p,int s,Bundle b){}
}
