package cl.bikersgon;
import android.content.*;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;JourneyReminder.restore(c);if(!CaptureService.hasPending(c))return;
        if(Build.VERSION.SDK_INT>=29&&c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
        CaptureService.requestStart(c);
    }
}
