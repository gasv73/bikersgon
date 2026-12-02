package cl.bikersgon;
import android.content.*;
import org.json.*;
import java.io.*;
import java.time.*;
import java.util.*;

/** Local-only endpoints, inferred places and user-confirmed journeys. */
final class RoutePlaces {
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("route_places_v1",0);}
    static double meters(double a,double b,double x,double y){return ContinuityRules.meters(a,b,x,y);}
    static final class End extends JourneyPlanner.Stage {}
    static final class Place {double lat,lon;int starts,ends;String key;Place(double a,double b){lat=a;lon=b;key=String.format(Locale.US,"%.5f,%.5f",a,b);}}
    static List<End> ends(Context c){ArrayList<End> out=new ArrayList<>();File[] fs=CaptureService.folder(c).listFiles((d,n)->n.matches("[0-9a-f-]{36}\\.jsonl"));if(fs==null)return out;SharedPreferences p=prefs(c);for(File f:fs){String id=f.getName().substring(0,36);if(CaptureService.hasPending(c)&&id.equals(c.getSharedPreferences("capture_state",0).getString("latest","")))continue;try{String stamp=f.length()+":"+f.lastModified();JSONObject o=new JSONObject(p.getString("end_"+id,"{}"));End e=new End();e.id=id;e.trip=p.getString("trip_"+id,"");if(!stamp.equals(o.optString("stamp"))){JSONObject first=null,last=null;try(BufferedReader r=CaptureService.reader(f)){String s;while((s=r.readLine())!=null){try{JSONObject q=new JSONObject(s);if(!Double.isFinite(q.optDouble("lat"))||!Double.isFinite(q.optDouble("lon"))||q.optLong("t")<=0)continue;if(first==null)first=q;last=q;}catch(Exception ignored){}}}if(first==null||last==null||first==last)continue;o=new JSONObject();o.put("stamp",stamp).put("start",first.getLong("t")).put("end",last.getLong("t")).put("a",first.getDouble("lat")).put("b",first.getDouble("lon")).put("x",last.getDouble("lat")).put("y",last.getDouble("lon"));p.edit().putString("end_"+id,o.toString()).apply();}e.start=o.getLong("start");e.end=o.getLong("end");e.a=o.getDouble("a");e.b=o.getDouble("b");e.x=o.getDouble("x");e.y=o.getDouble("y");if(e.end>e.start)out.add(e);}catch(Exception ignored){}}out.sort(Comparator.comparingLong(e->e.start));return out;}
    static Place place(List<Place> ps,double a,double b){for(Place p:ps)if(meters(a,b,p.lat,p.lon)<=30)return p;Place p=new Place(a,b);ps.add(p);return p;}
    static List<Place> places(List<End> es){List<Place> ps=new ArrayList<>();for(End e:es){place(ps,e.a,e.b).starts++;place(ps,e.x,e.y).ends++;}return ps;}
    static double[] home(Context c){return ContinuityRules.home(prefs(c).getString("home",""));}
    static boolean consecutive(End a,End b,double[] home){return ContinuityRules.automatic(a.end,b.start,a.x,a.y,b.a,b.b,home,ZoneId.systemDefault());}
    private static boolean compatible(End a,End b){return ContinuityRules.compatible(a.end,b.start,a.x,a.y,b.a,b.b);}
    private static boolean manual(End a,End b){return ContinuityRules.manual(a.end,b.start,a.x,a.y,b.a,b.b);}
    private static String trip(SharedPreferences p,End e){return p.getString("trip_"+e.id,"");}
    // A confirmed trip is a single chronological chain, never a fork. Existing links
    // (including prior manual links) remain valid when another stage is appended.
    private static List<End> union(List<End> all,List<End> selected,SharedPreferences p){
        Set<String> ids=new HashSet<>(),groups=new HashSet<>();for(End e:selected){ids.add(e.id);String g=trip(p,e);if(!g.isEmpty())groups.add(g);}
        List<End> result=new ArrayList<>();for(End e:all)if(ids.contains(e.id)||groups.contains(trip(p,e)))result.add(e);
        result.sort(Comparator.comparingLong(e->e.start));return result;
    }
    private static boolean validUnion(List<End> merged,List<End> selected,SharedPreferences p){
        Set<String> links=new HashSet<>();for(int i=1;i<selected.size();i++)links.add(selected.get(i-1).id+":"+selected.get(i).id);
        for(int i=1;i<merged.size();i++){End a=merged.get(i-1),b=merged.get(i);String g=trip(p,a);if(!compatible(a,b)||(!links.contains(a.id+":"+b.id)&&(g.isEmpty()||!g.equals(trip(p,b)))))return false;}return true;
    }
    static String group(Context c,String ids){return group(c,ids,false);}
    static synchronized String group(Context c,String ids,boolean manual){try{
        JSONArray a=new JSONArray(ids);if(a.length()<2||(manual&&a.length()!=2))return "";List<End> es=ends(c);Map<String,End> map=new HashMap<>();for(End e:es)map.put(e.id,e);
        List<End> selected=new ArrayList<>();Set<String> unique=new HashSet<>();for(int i=0;i<a.length();i++){End e=map.get(a.getString(i));if(e==null||!unique.add(e.id))return "";selected.add(e);}selected.sort(Comparator.comparingLong(e->e.start));
        double[] home=home(c);SharedPreferences p=prefs(c);for(int i=1;i<selected.size();i++){End x=selected.get(i-1),y=selected.get(i);boolean confirmed=!trip(p,x).isEmpty()&&trip(p,x).equals(trip(p,y));if(!(manual?manual(x,y):confirmed?compatible(x,y):consecutive(x,y,home)))return "";}
        List<End> merged=union(es,selected,p);if(!validUnion(merged,selected,p))return "";
        String g="";for(End e:merged){String old=trip(p,e);if(!old.isEmpty()){g=old;break;}}if(g.isEmpty())g=UUID.randomUUID().toString();
        SharedPreferences.Editor ed=p.edit();for(End e:merged)ed.putString("trip_"+e.id,g);return ed.commit()?g:"";
    }catch(Exception ex){return "";}}
    static String manualCandidates(Context c,String id){try{
        List<End> es=ends(c);End target=null;for(End e:es)if(e.id.equals(id)){target=e;break;}JSONArray out=new JSONArray();if(target==null)return out.toString();SharedPreferences p=prefs(c);
        List<End> candidates=new ArrayList<>(es);candidates.sort((a,b)->Long.compare(b.end,a.end));
        for(End e:candidates){if(!manual(e,target))continue;String g=trip(p,e);if(!g.isEmpty()&&g.equals(trip(p,target)))continue;List<End> pair=Arrays.asList(e,target);if(!validUnion(union(es,pair,p),pair,p))continue;out.put(new JSONObject().put("id",e.id).put("start",e.start).put("end",e.end).put("gapMs",target.start-e.end).put("meters",meters(e.x,e.y,target.a,target.b)));}return out.toString();
    }catch(Exception ex){return "null";}}
    static String data(Context c){try{List<End> es=ends(c);SharedPreferences p=prefs(c);for(End e:es){String prior=p.getString("continuation_"+e.id,"");if(!prior.isEmpty()){if(!group(c,new JSONArray().put(prior).put(e.id).toString()).isEmpty())p.edit().remove("continuation_"+e.id).apply();}}JSONArray locations=new JSONArray(),routes=new JSONArray(),suggestions=new JSONArray();for(Place q:places(es)){if(q.starts<3&&q.ends<3)continue;JSONObject o=new JSONObject();String home=p.getString("home","");o.put("key",q.key).put("starts",q.starts).put("ends",q.ends).put("lat",q.lat).put("lon",q.lon).put("home",home.equals(q.key)).put("name",p.getString("name_"+q.key,"")).put("ignored",p.getBoolean("ignore_"+q.key,false)).put("candidate",home.isEmpty()&&q.starts>=10&&q.ends>=10&&!p.getBoolean("nohome_"+q.key,false));locations.put(o);}for(End e:es)routes.put(new JSONObject().put("id",e.id).put("start",e.start).put("end",e.end).put("a",e.a).put("b",e.b).put("x",e.x).put("y",e.y).put("trip",p.getString("trip_"+e.id,"")).put("far",meters(e.a,e.b,e.x,e.y)>200000&&!p.getBoolean("far_ack_"+e.id,false)));
        // Prefer a compatible existing trip's last stage, rather than global adjacency in history.
        for(End e:es)e.trip=trip(p,e);
        Map<String,End> byId=new HashMap<>();for(End e:es)byId.put(e.id,e);
        for(List<String> ids:JourneyPlanner.suggestions(es,home(c),ZoneId.systemDefault())){
            List<End> selected=new ArrayList<>();for(String id:ids)selected.add(byId.get(id));
            if(validUnion(union(es,selected,p),selected,p))suggestions.put(new JSONArray(ids));
        }
        return new JSONObject().put("places",locations).put("routes",routes).put("suggestions",suggestions).toString();}catch(Exception e){return "{}";}}
    static void placeAction(Context c,String key,String action,String value){SharedPreferences p=prefs(c);SharedPreferences.Editor e=p.edit();switch(action){case "home":e.putString("home",key).remove("ignore_"+key);break;case "nohome":e.putBoolean("nohome_"+key,true);break;case "rename":e.putString("name_"+key,value.substring(0,Math.min(80,value.length())));break;case "remove":e.putBoolean("ignore_"+key,true);if(key.equals(p.getString("home","")))e.remove("home");break;case "enable":e.remove("ignore_"+key);break;}e.apply();}
    static List<Place> destinations(Context c){List<Place> out=new ArrayList<>();SharedPreferences p=prefs(c);for(Place q:places(ends(c)))if((q.ends>=3||q.key.equals(p.getString("home","")))&&!p.getBoolean("ignore_"+q.key,false))out.add(q);return out;}
    static String continuation(List<End> es,double lat,double lon,long t,double[] home){
        return JourneyPlanner.prior(es,lat,lon,t,home,ZoneId.systemDefault());
    }
    static final class Arrival {volatile List<Place> places=Collections.emptyList();volatile List<End> history=Collections.emptyList();volatile String continuation="";volatile long continuationGap=-1;volatile double continuationMeters=-1;volatile double[] home;long began,last;double a,b,stopLat,stopLon;boolean initialized,away,asked;long stop;String key="";void reset(){places=Collections.emptyList();history=Collections.emptyList();continuation="";continuationGap=-1;continuationMeters=-1;home=null;initialized=away=asked=false;stop=0;last=0;began=0;key="";}void dismiss(){asked=true;stop=0;}boolean accept(JSONObject j){if(j.optDouble("acc",999)>25)return false;double x=j.optDouble("lat"),y=j.optDouble("lon"),v=j.optDouble("speed",999);long t=j.optLong("t");if(!Double.isFinite(x)||!Double.isFinite(y)||t<=0)return false;if(!initialized){a=x;b=y;began=t;initialized=true;}if(continuation.isEmpty()&&!history.isEmpty()&&t-began<60000){String prior=continuation(history,a,b,began,home);for(End e:history)if(e.id.equals(prior)){continuationGap=began-e.end;continuationMeters=meters(e.x,e.y,a,b);continuation=prior;break;}}if(last>0&&(t<=last||t-last>10000))stop=0;last=t;if(meters(a,b,x,y)>150)away=true;if(!away)return false;Place hit=null;for(Place p:places)if(meters(p.lat,p.lon,x,y)<=30){hit=p;break;}if(hit==null){asked=false;stop=0;key="";return false;}if(!key.equals(hit.key)){asked=false;stop=0;key=hit.key;}if(v>3){stop=0;return false;}if(stop==0||meters(stopLat,stopLon,x,y)>15){stop=t;stopLat=x;stopLon=y;}if(!asked&&t-stop>=15000){asked=true;return true;}return false;}}
}
