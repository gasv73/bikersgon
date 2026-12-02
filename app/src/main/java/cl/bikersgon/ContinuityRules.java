package cl.bikersgon;
import java.time.*;
import java.time.temporal.ChronoUnit;

/** Automatic proposals are bounded; explicit links preserve chronological order only. */
final class ContinuityRules {
    static final long WEEK=7L*24*60*60*1000;
    static final double SAME_DAY_METERS=30, OTHER_DAY_METERS=200000;
    static double meters(double a,double b,double x,double y){
        double p=Math.toRadians(a),q=Math.toRadians(x),dy=q-p,dx=Math.toRadians(y-b);
        double h=Math.sin(dy/2)*Math.sin(dy/2)+Math.cos(p)*Math.cos(q)*Math.sin(dx/2)*Math.sin(dx/2);
        return 12742000*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));
    }
    private static boolean coordinates(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a)<=90&&Math.abs(b)<=180;}
    // Confirmed links (including manual links) must never overlap. Distance is tested
    // only when proposing a new automatic link, not when extending a confirmed trip.
    static boolean compatible(long end,long start,double x,double y,double a,double b){return end>0&&start>end&&coordinates(x,y)&&coordinates(a,b);}
    static boolean automatic(long end,long start,double x,double y,double a,double b,double[] home,ZoneId zone){
        if(!compatible(end,start,x,y,a,b)||start-end>WEEK)return false;
        long days=ChronoUnit.DAYS.between(Instant.ofEpochMilli(end).atZone(zone).toLocalDate(),Instant.ofEpochMilli(start).atZone(zone).toLocalDate());
        if(days<0)return false;
        double distance=meters(x,y,a,b);
        if(days==0)return distance<=SAME_DAY_METERS;
        if(distance>OTHER_DAY_METERS)return false;
        return days==1||(home!=null&&home.length==2&&coordinates(home[0],home[1])&&meters(home[0],home[1],a,b)>200000);
    }
    // Manual links may cover any distance or interval, but require explicit consent.
    static boolean manual(long end,long start,double x,double y,double a,double b){return compatible(end,start,x,y,a,b);}
    static double[] home(String key){try{String[] p=key.split(",",-1);if(p.length!=2)return null;double a=Double.parseDouble(p[0]),b=Double.parseDouble(p[1]);return coordinates(a,b)?new double[]{a,b}:null;}catch(RuntimeException e){return null;}}
}
