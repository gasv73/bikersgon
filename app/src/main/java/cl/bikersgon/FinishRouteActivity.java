package cl.bikersgon;
import android.app.*;
import android.os.Bundle;
public final class FinishRouteActivity extends Activity {
    @Override protected void onCreate(Bundle b){super.onCreate(b);new AlertDialog.Builder(this).setTitle("Finalizar ruta").setMessage("¿Confirmas el término de la ruta? Quedará guardada en Mis rutas.").setNegativeButton("Continuar",(d,w)->finish()).setPositiveButton("Finalizar",(d,w)->{CaptureService.requestStop(this);finish();}).setOnCancelListener(d->finish()).show();}
}
