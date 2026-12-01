package cl.bikersgon;
import android.content.*;
import android.location.*;
import android.hardware.GeomagneticField;
import org.json.*;
import java.util.*;
/** Experimental rigid-mount calibration. Rotation matrix maps device axes to magnetic ENU. */
final class LeanCalibration {
    private final SharedPreferences prefs;
    private double[] up,forward; private final ArrayList<double[]> us=new ArrayList<>(),fs=new ArrayList<>();
    private long since=-1,previous=-1; private double course,speed; private int windows; private boolean verified;
    LeanCalibration(Context c){prefs=c.getSharedPreferences("lean_calibration",0);try{JSONArray a=new JSONArray(prefs.getString("axes","[]"));if(a.length()==6){up=new double[]{a.getDouble(0),a.getDouble(1),a.getDouble(2)};forward=new double[]{a.getDouble(3),a.getDouble(4),a.getDouble(5)};}}catch(Exception ignored){up=null;forward=null;}}
    private static double dot(double[] a,double[] b){return a[0]*b[0]+a[1]*b[1]+a[2]*b[2];}
    private static double[] norm(double[] a){double l=Math.sqrt(dot(a,a));if(l<1e-8)return null;return new double[]{a[0]/l,a[1]/l,a[2]/l};}
    private static double[] cross(double[] a,double[] b){return new double[]{a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]};}
    private static double[] mean(ArrayList<double[]> a){double[] s={0,0,0};for(double[] v:a)for(int k=0;k<3;k++)s[k]+=v[k];return norm(s);}
    private static double[] mix(double[] a,double[] b,double w){return norm(new double[]{a[0]*(1-w)+b[0]*w,a[1]*(1-w)+b[1]*w,a[2]*(1-w)+b[2]*w});}
    private static double angle(double[] a,double[] b){return Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,dot(a,b)))));}
    private void reset(){since=-1;us.clear();fs.clear();}
    void invalidate(){verified=false;windows=0;reset();}
    String state(){return verified?"validada (experimental)":up==null?"aprendiendo":"verificando histórica";}
    void update(Location l,float[] r,double rotationRate){
        long t=l.getElapsedRealtimeNanos()/1000000L;double v=l.hasSpeed()?l.getSpeed()*3.6:0,b=l.getBearing();
        boolean good=r!=null&&l.hasBearing()&&v>=35&&l.hasAccuracy()&&l.getAccuracy()<=15&&Double.isFinite(rotationRate)&&rotationRate<5&&(!l.hasBearingAccuracy()||l.getBearingAccuracyDegrees()<=12);
        if(!good){if(v<7)invalidate();else reset();previous=-1;return;}
        if(previous<0||t-previous>2500||Math.abs((b-course+540)%360-180)>3||Math.abs(v-speed)>6){reset();}
        previous=t;speed=v; if(since<0){since=t;course=b;}
        double decl=new GeomagneticField((float)l.getLatitude(),(float)l.getLongitude(),(float)(l.hasAltitude()?l.getAltitude():0),l.getTime()).getDeclination();
        double a=Math.toRadians(b-decl),e=Math.sin(a),n=Math.cos(a);
        double[] u=norm(new double[]{r[6],r[7],r[8]}),f=norm(new double[]{e*r[0]+n*r[3],e*r[1]+n*r[4],e*r[2]+n*r[5]});
        if(u==null||f==null){reset();return;}us.add(u);fs.add(f);if(t-since<10000)return;
        double[] nu=mean(us),nf=mean(fs);reset();if(nu==null||nf==null)return;
        double delta=up==null?180:Math.max(angle(up,nu),angle(forward,nf));
        if(up==null||delta>10){up=nu;forward=nf;windows=1;verified=false;}else{double weight=delta<=3?0.12:0.3;up=mix(up,nu,weight);forward=mix(forward,nf,weight);windows++;}
        if(windows>=3){verified=true;JSONArray saved=new JSONArray();try{for(double x:up)saved.put(x);for(double x:forward)saved.put(x);prefs.edit().putString("axes",saved.toString()).apply();}catch(JSONException ignored){}}
    }
    void annotate(JSONObject j)throws JSONException{if(!verified||up==null||forward==null)return;for(int i=0;i<3;i++){j.put("calUp"+i,up[i]);j.put("calForward"+i,forward[i]);}j.put("calWindows",windows);}
    double lean(float[] r){if(!verified||r==null)return Double.NaN;double[] right=norm(cross(forward,up));if(right==null)return Double.NaN;double[] u={r[6],r[7],r[8]};return -Math.toDegrees(Math.atan2(dot(u,right),dot(u,up)));}
}
