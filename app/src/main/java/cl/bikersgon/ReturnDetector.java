package cl.bikersgon;
import java.util.*;
import org.json.JSONObject;
final class ReturnDetector {
    static final class P {final double lat,lon,speed;final long t;final int seg;P(JSONObject j){lat=j.optDouble("lat");lon=j.optDouble("lon");speed=j.optDouble("speed",Double.NaN);t=j.optLong("t");seg=j.optInt("seg");}}
    private final ArrayList<P> refs=new ArrayList<>(),tail=new ArrayList<>();private P outbound10;private P origin,prev,headingAnchor,stopAnchor;private long movingStart,stopStart,lastReverse;private int reverseCount,lastIndex;private boolean away,asked;
    void reset(){refs.clear();tail.clear();outbound10=null;origin=prev=headingAnchor=stopAnchor=null;movingStart=stopStart=lastReverse=0;reverseCount=0;lastIndex=Integer.MAX_VALUE;away=asked=false;}
    void dismiss(){asked=true;stopStart=0;stopAnchor=null;}
    private static double meters(P a,P b){double dy=Math.toRadians(b.lat-a.lat),dx=Math.toRadians(b.lon-a.lon)*Math.cos(Math.toRadians((a.lat+b.lat)/2));return 6371000*Math.hypot(dx,dy);}
    private static double heading(P a,P b){return Math.toDegrees(Math.atan2((b.lon-a.lon)*Math.cos(Math.toRadians((a.lat+b.lat)/2)),b.lat-a.lat));}
    private static double delta(double a,double b){return Math.abs((a-b+540)%360-180);}
    boolean accept(JSONObject j){if(j.optDouble("acc",999)>25)return false;P p=new P(j);if(!Double.isFinite(p.lat)||!Double.isFinite(p.lon)||p.t<=0)return false;if(origin==null){origin=prev=headingAnchor=p;refs.add(p);tail.add(p);return false;}if(p.t<=prev.t)return false;boolean link=p.seg==prev.seg&&p.t-prev.t<=10000;double step=link?meters(prev,p):0;double v=Double.isFinite(p.speed)?p.speed:link?step*3600/(p.t-prev.t):Double.NaN;prev=p;double home=meters(origin,p);if(!link){tail.clear();tail.add(p);headingAnchor=p;stopStart=0;stopAnchor=null;reverseCount=0;lastIndex=Integer.MAX_VALUE;lastReverse=0;return false;}if(movingStart==0&&v>=10)movingStart=p.t;
        if(outbound10==null&&home>=10&&home<=45&&v>=5)outbound10=p;
        if(step>=3&&v>=3){tail.add(p);while(tail.size()>2&&meters(tail.get(0),p)>45)tail.remove(0);}

        if(!away&&movingStart>0&&p.t-movingStart<=180000&&meters(refs.get(refs.size()-1),p)>=12&&v>=5)refs.add(p);
        if(home>=150&&movingStart>0&&p.t-movingStart>=180000)away=true;
        if(!away&&home>=300&&movingStart>0&&refs.size()>=4)away=true;
        // Keep collecting the outbound reference for the full first three minutes, even after leaving the origin.
        if(away&&movingStart>0&&p.t-movingStart<=180000&&home>meters(origin,refs.get(refs.size()-1))&&meters(refs.get(refs.size()-1),p)>=12&&v>=5)refs.add(p);
        if(!away)return false;if(home>100&&asked){asked=false;reverseCount=0;lastIndex=Integer.MAX_VALUE;lastReverse=0;}
        if(meters(headingAnchor,p)>=8){double hd=heading(headingAnchor,p);headingAnchor=p;if(v>=5){int best=-1;double near=21;for(int i=1;i<refs.size();i++){double d=meters(refs.get(i),p);if(d<near&&delta(hd,heading(refs.get(i-1),refs.get(i)))>=150){best=i;near=d;}}if(best>=0){if(lastReverse==0||p.t-lastReverse>120000||best>lastIndex+3){reverseCount=1;lastIndex=best;}else if(best<lastIndex){reverseCount++;lastIndex=best;}lastReverse=p.t;}}}
        boolean geometric=false;
        if(outbound10!=null&&tail.size()>=2){P end=tail.get(tail.size()-1),begin=null;for(int i=tail.size()-2;i>=0;i--){P q=tail.get(i);if(meters(q,end)>=10){begin=q;break;}}
            if(begin!=null&&meters(end,p)<=5+Math.min(10,j.optDouble("acc",10))&&home<=30){double angle=delta(heading(origin,outbound10),heading(begin,end));double error=meters(origin,end)*Math.abs(Math.sin(Math.toRadians(delta(heading(begin,end),heading(end,origin)))));geometric=error<=5+Math.min(10,j.optDouble("acc",10))&&(angle<=30||Math.abs(angle-90)<=30||angle>=150);}}
        boolean evidence=(reverseCount>=3&&p.t-lastReverse<=180000)||geometric;
        if(home<=30&&evidence&&v<=3){if(stopAnchor==null||meters(stopAnchor,p)>15){stopAnchor=p;stopStart=p.t;}if(!asked&&p.t-stopStart>=15000){asked=true;return true;}}else{stopStart=0;stopAnchor=null;}return false;
    }
}
