package cl.bikersgon;
import android.app.*;
import android.os.Bundle;
public final class FinishRouteActivity extends Activity {
    @Override protected void onCreate(Bundle b){super.onCreate(b);boolean arrival=getIntent().getBooleanExtra("arrival",false);if(!CaptureService.isActive()&&!CaptureService.hasPending(this)){finish();return;}if(arrival){try{if(!getIntent().getStringExtra("session").equals(new org.json.JSONObject(CaptureService.status(this)).optString("session"))){finish();return;}}catch(Exception e){finish();return;}}new AlertDialog.Builder(this).setTitle(arrival?"¿Has terminado tu ruta?":"Finalizar ruta").setMessage(arrival?"Llegaste al origen o a un destino habitual. ¿Guardar la ruta?":"¿Confirmas el término de la ruta? Quedará guardada en Mis rutas.").setNegativeButton("Continuar",(d,w)->{if(arrival)CaptureService.continueRoute(this);finish();}).setPositiveButton("Finalizar y guardar",(d,w)->{CaptureService.requestStop(this);finish();}).setOnCancelListener(d->{if(arrival)CaptureService.continueRoute(this);finish();}).show();}
}
