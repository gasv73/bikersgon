package cl.bikersgon;
import android.app.Activity;
import android.os.*;
import android.widget.*;
import android.view.Gravity;

public abstract class TrialActivity extends Activity {
    private final Handler timer=new Handler(Looper.getMainLooper());
    private boolean initialized,checking,locked,resumed;
    private final Runnable check=new Runnable(){public void run(){if(!resumed||locked)return;if(TrialGate.expired()){expire();return;}timer.postDelayed(this,1000);}};
    protected abstract void onTrialReady();
    protected void onTrialExpired(){}
    protected final boolean isTrialActive(){return initialized&&!locked&&TrialGate.valid();}
    @Override protected void onResume(){super.onResume();resumed=true;if(locked)return;TrialGate.restore(this);if(TrialGate.expired())expire();else if(TrialGate.valid())ready();else if(!checking)verify();}
    private void ready(){if(!initialized){initialized=true;onTrialReady();}timer.removeCallbacks(check);timer.post(check);}
    private void verify(){checking=true;screen("Validando hora de red…",false);new Thread(()->{long t=TrialGate.externalTime();runOnUiThread(()->{checking=false;if(isFinishing()||isDestroyed())return;if(t>0)TrialGate.anchor(this,t);if(TrialGate.expired())expire();else if(TrialGate.valid()){if(resumed)ready();}else screen("No se pudo verificar la hora externa. Conéctate a Internet y reintenta.",true);});},"trial-time").start();}
    private void expire(){if(locked)return;locked=true;timer.removeCallbacks(check);if(initialized)onTrialExpired();screen("Periodo de prueba finalizado. Instala una nueva versión.",false);}
    private void screen(String message,boolean retry){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);box.setPadding(36,36,36,36);TextView t=new TextView(this);t.setText("BIKERSGON\n\n"+message+"\n\n"+TrialGate.info());t.setTextSize(19);t.setGravity(Gravity.CENTER);box.addView(t,new LinearLayout.LayoutParams(-1,-2));if(retry){Button b=new Button(this);b.setText("Reintentar");b.setOnClickListener(v->{if(!checking)verify();});box.addView(b);}setContentView(box);}
    @Override protected void onPause(){resumed=false;timer.removeCallbacks(check);super.onPause();}
    @Override protected void onDestroy(){timer.removeCallbacks(check);super.onDestroy();}
}
