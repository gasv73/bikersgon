package cl.bikersgon;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.android.gms.maps.*;
import com.google.android.gms.maps.model.*;
import org.json.*;
import java.util.*;
import java.io.*;

public class GoogleRouteActivity extends TrialActivity {
    private GoogleMap map;private TextView caption;private Button play,pause,reset,style;private CheckBox follow;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ArrayList<LatLng> pts=new ArrayList<>();
    private final ArrayList<Boolean> gaps=new ArrayList<>(), pauses=new ArrayList<>();
    private final ArrayList<Event> events=new ArrayList<>();
    private final ArrayList<Polyline> lines=new ArrayList<>();
    private ArrayList<LatLng> active;private Polyline line;private int activeColor,cursor,eventIndex;private long last,hold;private double progress;
    private boolean running,started,hybrid=true;private Event focus;private Circle halo;private Marker mover;private BitmapDescriptor dot;
    private static final int YELLOW=0xffffd52a,RED=0xffd84442,GREY=0xffa3aab0;
    private static final class Event{int idx;String type,title,value,time;Marker marker;}
    private int color(String t){switch(t){case "alt":return 0xff137948;case "speed":return 0xff733db7;case "pause":return RED;case "curve":return 0xffb08a00;default:return 0xffb87518;}}
    @Override protected void onTrialReady(){
        try{ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=new FileInputStream(new File(getCacheDir(),"google-route.json"))){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>20000000)throw new IOException();}}
            JSONObject root=new JSONObject(out.toString("UTF-8"));JSONArray p=root.getJSONArray("points"),e=root.getJSONArray("events");for(int i=0;i<p.length();i++){JSONObject q=p.getJSONObject(i);pts.add(new LatLng(q.getDouble("lat"),q.getDouble("lon")));gaps.add(q.optBoolean("gap"));pauses.add(q.optBoolean("pause"));}
            for(int i=0;i<e.length();i++){JSONObject q=e.getJSONObject(i);Event x=new Event();x.idx=q.getInt("idx");x.type=q.getString("type");x.title=q.getString("title");x.value=q.getString("value");x.time=q.getString("time");if(x.idx>=0&&x.idx<pts.size())events.add(x);}events.sort(Comparator.comparingInt(x->x.idx));if(pts.size()<2)throw new IOException();
        }catch(Exception ex){Toast.makeText(this,"No se pudo abrir la ruta.",Toast.LENGTH_LONG).show();finish();return;}
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setBackgroundColor(0xff10191e);
        if(Build.VERSION.SDK_INT>=35){getWindow().setDecorFitsSystemWindows(false);layout.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(b.left,b.top,b.right,b.bottom);return i;});}
        caption=new TextView(this);caption.setText("Bikersgon · Google Maps");caption.setTextColor(Color.WHITE);caption.setTextSize(18);caption.setPadding(16,12,16,12);layout.addView(caption);
        FrameLayout frame=new FrameLayout(this);frame.setId(View.generateViewId());layout.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout row=new LinearLayout(this);play=new Button(this);play.setText("Reproducir");pause=new Button(this);pause.setText("Pausar");reset=new Button(this);reset.setText("Ruta completa");for(Button b:new Button[]{play,pause,reset}){b.setEnabled(false);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));}layout.addView(row);
        LinearLayout opts=new LinearLayout(this);style=new Button(this);style.setText("Normal");style.setEnabled(false);opts.addView(style);follow=new CheckBox(this);follow.setText("Seguir cámara");follow.setChecked(true);follow.setTextColor(Color.WHITE);opts.addView(follow);layout.addView(opts);setContentView(layout);layout.requestApplyInsets();
        MapFragment fragment=MapFragment.newInstance();getFragmentManager().beginTransaction().replace(frame.getId(),fragment).commit();fragment.getMapAsync(g->{if(!isTrialActive()||isFinishing())return;map=g;map.setMapType(GoogleMap.MAP_TYPE_HYBRID);map.getUiSettings().setZoomControlsEnabled(true);map.getUiSettings().setMapToolbarEnabled(false);Bitmap bitmap=Bitmap.createBitmap(36,36,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(bitmap);Paint paint=new Paint(3);paint.setColor(Color.BLACK);c.drawCircle(18,18,16,paint);paint.setColor(Color.WHITE);c.drawCircle(18,18,12,paint);dot=BitmapDescriptorFactory.fromBitmap(bitmap);drawBase();overview();map.setOnMapLoadedCallback(()->{if(!started)fit(false);});style.setEnabled(true);});
        play.setOnClickListener(v->begin());pause.setOnClickListener(v->stop());reset.setOnClickListener(v->overview());style.setOnClickListener(v->{if(map==null)return;hybrid=!hybrid;map.setMapType(hybrid?GoogleMap.MAP_TYPE_HYBRID:GoogleMap.MAP_TYPE_NORMAL);style.setText(hybrid?"Normal":"Satélite");});
    }
    private void fit(boolean animate){LatLngBounds.Builder b=new LatLngBounds.Builder();for(LatLng p:pts)b.include(p);try{CameraUpdate u=CameraUpdateFactory.newLatLngBounds(b.build(),64);if(animate)map.animateCamera(u,1800,null);else map.moveCamera(u);}catch(Exception e){map.moveCamera(CameraUpdateFactory.newLatLngZoom(pts.get(0),12));}}
    private void drawBase(){ArrayList<LatLng> s=new ArrayList<>();for(int i=0;i<pts.size();i++){if(gaps.get(i)){if(s.size()>1)map.addPolyline(new PolylineOptions().addAll(s).color(GREY).width(5));s.clear();}s.add(pts.get(i));}if(s.size()>1)map.addPolyline(new PolylineOptions().addAll(s).color(GREY).width(5));}
    private BitmapDescriptor icon(Event e){Bitmap b=Bitmap.createBitmap(76,76,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(3);p.setColor(color(e.type));c.drawCircle(38,38,34,p);p.setColor(Color.WHITE);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);c.drawCircle(38,38,33,p);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        if("alt".equals(e.type)){Path x=new Path();x.moveTo(16,49);x.lineTo(31,24);x.lineTo(40,38);x.lineTo(48,28);x.lineTo(60,49);x.close();c.drawPath(x,p);}else if("speed".equals(e.type)){c.drawArc(17,23,59,59,180,180,false,p);c.drawLine(38,41,50,29,p);}else if("pause".equals(e.type)){p.setStyle(Paint.Style.FILL);c.drawRect(26,24,34,52,p);c.drawRect(42,24,50,52,p);}else if("curve".equals(e.type)){Path x=new Path();x.moveTo(22,56);x.quadTo(20,20,54,20);x.lineTo(54,38);c.drawPath(x,p);}else c.drawLine(18,49,58,27,p);return BitmapDescriptorFactory.fromBitmap(b);}
    private void mark(Event e){if(e.marker==null)e.marker=map.addMarker(new MarkerOptions().position(pts.get(e.idx)).title(e.title).snippet(e.value+" · "+e.time).icon(icon(e)).anchor(.5f,.5f));}
    private void removeHalo(){if(halo!=null){halo.remove();halo=null;}}
    private void clearProgress(){for(Polyline p:lines)p.remove();lines.clear();for(Event e:events){if(e.marker!=null)e.marker.remove();e.marker=null;}if(mover!=null){mover.remove();mover=null;}line=null;active=null;cursor=0;removeHalo();}
    private void advance(int target){for(int i=cursor+1;i<=target;i++){if(gaps.get(i)){if(line!=null)line.setPoints(active);line=null;active=null;continue;}int c=pauses.get(i)||pauses.get(i-1)?RED:YELLOW;if(line==null||activeColor!=c){if(line!=null)line.setPoints(active);activeColor=c;active=new ArrayList<>();active.add(pts.get(i-1));line=map.addPolyline(new PolylineOptions().color(c).width(8).zIndex(2));lines.add(line);}active.add(pts.get(i));}if(line!=null)line.setPoints(active);cursor=target;}
    private void moveMarker(){if(mover==null)mover=map.addMarker(new MarkerOptions().position(pts.get(cursor)).icon(dot).anchor(.5f,.5f).zIndex(3));else mover.setPosition(pts.get(cursor));}
    private void track(){moveMarker();if(follow.isChecked())map.animateCamera(CameraUpdateFactory.newLatLng(pts.get(cursor)),120,null);}
    private void overview(){if(map==null)return;stop();started=false;focus=null;clearProgress();advance(pts.size()-1);for(Event e:events)mark(e);fit(false);caption.setText("Ruta completa · "+events.size()+" eventos");play.setText("Reproducir");reset.setEnabled(true);}
    private void begin(){if(map==null||!isTrialActive())return;if(!started){clearProgress();focus=null;eventIndex=0;progress=0;hold=0;started=true;moveMarker();if(follow.isChecked())map.moveCamera(CameraUpdateFactory.newLatLngZoom(pts.get(0),15));else fit(false);}running=true;last=SystemClock.elapsedRealtime();play.setEnabled(false);pause.setEnabled(true);h.removeCallbacks(tick);h.post(tick);}
    private void stop(){running=false;h.removeCallbacks(tick);if(map!=null)map.stopAnimation();if(play!=null){play.setEnabled(map!=null);play.setText(started?"Continuar":"Reproducir");pause.setEnabled(false);}}
    private void highlight(Event e){focus=e;hold=0;mark(e);if(e.marker!=null)e.marker.showInfoWindow();caption.setText(e.title+" · "+e.value+" · "+e.time);removeHalo();halo=map.addCircle(new CircleOptions().center(pts.get(e.idx)).radius(35).strokeColor(color(e.type)).strokeWidth(5).fillColor(0x22ffffff).zIndex(4));}
    private final Runnable tick=new Runnable(){public void run(){if(!running||!isTrialActive())return;long t=SystemClock.elapsedRealtime(),d=Math.min(200,t-last);last=t;if(focus!=null){hold+=d;if(halo!=null){halo.setRadius(25+35*(1+Math.sin(hold/160.0)));halo.setStrokeWidth(3+5*(float)(1+Math.sin(hold/160.0)));}if(hold>=5000){if(focus.marker!=null)focus.marker.hideInfoWindow();removeHalo();focus=null;eventIndex++;}}else{progress+=d*(pts.size()-1)/45000.0;Event next=eventIndex<events.size()?events.get(eventIndex):null;if(next!=null&&next.idx<=progress){advance(next.idx);progress=next.idx;track();highlight(next);}else{int i=Math.min(pts.size()-1,(int)progress);if(i>cursor){advance(i);track();}caption.setText("Recorriendo · "+Math.round(100.0*cursor/(pts.size()-1))+" %");if(cursor==pts.size()-1&&eventIndex==events.size()){stop();started=false;play.setText("Reproducir");caption.setText("Recorrido finalizado · ruta completa");fit(true);return;}}}h.postDelayed(this,120);}};
    @Override protected void onPause(){stop();super.onPause();}
    @Override protected void onTrialExpired(){stop();}
    @Override protected void onDestroy(){h.removeCallbacks(tick);super.onDestroy();}
}
