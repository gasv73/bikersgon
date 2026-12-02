package cl.bikersgon;
import java.time.*;
import java.time.temporal.ChronoUnit;

/** Eligibility uses original GPS timestamps, local calendar days and actual elapsed time. */
final class ContinuityRules {
    static final long WEEK=7L*24*60*60*1000;
    static double meters(double a,double b,double x,double y){return 6371000*Math.hypot(Math.toRadians(x-a),Math.toRadians(y-b)*Math.cos(Math.toRadians((a+x)/2)));}
    static boolean compatible(long end,long start,double x,double y,double a,double b){return end>0&&start>end&&meters(x,y,a,b)<=30;}
    static boolean automatic(long end,long start,double x,double y,double a,double b,double[] home,ZoneId zone){
        if(!compatible(end,start,x,y,a,b)||start-end>WEEK)return false;
        long days=ChronoUnit.DAYS.between(Instant.ofEpochMilli(end).atZone(zone).toLocalDate(),Instant.ofEpochMilli(start).atZone(zone).toLocalDate());
        return days>=0&&(days<=1||(home!=null&&meters(home[0],home[1],a,b)>200000));
    }
    static boolean manual(long end,long start,double x,double y,double a,double b){return compatible(end,start,x,y,a,b)&&start-end>WEEK;}
    static double[] home(String key){try{String[] p=key.split(",",-1);if(p.length!=2)return null;double a=Double.parseDouble(p[0]),b=Double.parseDouble(p[1]);return Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a)<=90&&Math.abs(b)<=180?new double[]{a,b}:null;}catch(RuntimeException e){return null;}}
}
