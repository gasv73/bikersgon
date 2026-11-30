package cl.bikersgon;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class TrialGate {
    private static long utc=-1, elapsed=-1;
    static synchronized long now(){if(utc<0)return -1;long d=SystemClock.elapsedRealtime()-elapsed;return d>=0?utc+d:-1;}
    static boolean valid(){long n=now();return n>=BuildConfig.BUILD_UTC_MS-300000L&&n<BuildConfig.TRIAL_END_UTC_MS;}
    static boolean expired(){return now()>=BuildConfig.TRIAL_END_UTC_MS;}
    static int boot(Context c){try{return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT);}catch(Exception e){return -1;}}
    static synchronized void restore(Context c){
        if(now()>=0)return;
        SharedPreferences p=c.getSharedPreferences("trial_clock",Context.MODE_PRIVATE);
        int b=boot(c);long a=p.getLong("elapsed",-1),u=p.getLong("utc",-1);
        if(b>=0&&p.getInt("boot",-2)==b&&a>=0&&a<=SystemClock.elapsedRealtime()&&u>0){utc=u;elapsed=a;}
    }
    static synchronized void anchor(Context c,long t){
        utc=Math.max(t,now());elapsed=SystemClock.elapsedRealtime();
        int b=boot(c);if(b>=0)c.getSharedPreferences("trial_clock",Context.MODE_PRIVATE).edit().putInt("boot",b).putLong("utc",utc).putLong("elapsed",elapsed).apply();
    }
    static long externalTime(){
        for(String host:new String[]{"https://www.google.com/generate_204","https://www.cloudflare.com/cdn-cgi/trace"}){
            HttpsURLConnection c=null;
            try{c=(HttpsURLConnection)new URL(host+"?bg="+SystemClock.elapsedRealtime()).openConnection();c.setConnectTimeout(4500);c.setReadTimeout(4500);c.setUseCaches(false);c.setInstanceFollowRedirects(false);c.setRequestProperty("Cache-Control","no-cache");int code=c.getResponseCode();long t=c.getDate();if(code>=200&&code<300&&t>=BuildConfig.BUILD_UTC_MS-300000L)return t;}catch(Exception ignored){}finally{if(c!=null)c.disconnect();}
        }return -1;
    }
    static String date(long ms){return DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm z").withZone(ZoneId.of("America/Santiago")).format(Instant.ofEpochMilli(ms));}
    static String info(){return "Compilación: "+date(BuildConfig.BUILD_UTC_MS)+" · Vence: "+date(BuildConfig.TRIAL_END_UTC_MS);}
}
