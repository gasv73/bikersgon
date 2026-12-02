package cl.bikersgon;
import android.app.*;
import android.content.*;
import java.time.*;
final public class JourneyReminder extends BroadcastReceiver {
    static final String CHANNEL="bikersgon_journey";
    static boolean schedule(Context c,String id,int h,int m){try{if(h<0||h>23||m<0||m>59)return false;if(android.os.Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return false;long t=LocalDate.now().plusDays(1).atTime(h,m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();RoutePlaces.prefs(c).edit().putLong("reminder_at",t).putString("reminder_route",id).apply();restore(c);return true;}catch(Exception e){return false;}}
    static void restore(Context c){long t=RoutePlaces.prefs(c).getLong("reminder_at",0);if(t<=System.currentTimeMillis())return;PendingIntent p=PendingIntent.getBroadcast(c,704,new Intent(c,JourneyReminder.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t,p);}
    @Override public void onReceive(Context c,Intent i){RoutePlaces.prefs(c).edit().remove("reminder_at").remove("reminder_route").apply();NotificationManager n=c.getSystemService(NotificationManager.class);n.createNotificationChannel(new NotificationChannel(CHANNEL,"Viajes por etapas",NotificationManager.IMPORTANCE_DEFAULT));PendingIntent p=PendingIntent.getActivity(c,705,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);try{n.notify(704,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_notification_helmet).setContentTitle("Bikersgon · continuar viaje").setContentText("Recuerda iniciar el registro de la próxima etapa.").setContentIntent(p).setAutoCancel(true).build());}catch(SecurityException ignored){}}
}
