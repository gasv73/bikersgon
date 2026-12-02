package cl.bikersgon;
import java.time.ZoneId;
import java.util.*;

/** Work with entire trips as chronological units; propose links without changing stored routes. */
final class JourneyPlanner {
    static class Stage {String id,trip="";long start,end;double a,b,x,y;}
    private static final class Unit {
        final List<Stage> stages=new ArrayList<>();Unit prev,next;
        Stage head(){return stages.get(0);} Stage tail(){return stages.get(stages.size()-1);}
        boolean grouped(){return !head().trip.isEmpty();}
        boolean hasTrip(){for(Unit u=this;u!=null;u=u.prev)if(u.grouped())return true;return false;}
    }
    private static List<Unit> units(List<? extends Stage> es){
        Map<String,Unit> groups=new HashMap<>();List<Unit> out=new ArrayList<>();
        for(Stage e:es){Unit u;if(e.trip.isEmpty()){u=new Unit();out.add(u);}else{u=groups.get(e.trip);if(u==null){u=new Unit();groups.put(e.trip,u);out.add(u);}}u.stages.add(e);}
        for(Unit u:out)u.stages.sort(Comparator.comparingLong(e->e.start));
        out.sort(Comparator.comparingLong(u->u.head().start));return out;
    }
    private static boolean better(Unit candidate,Unit best){
        if(best==null)return true;
        if(candidate.hasTrip()!=best.hasTrip())return candidate.hasTrip();
        if(candidate.tail().end!=best.tail().end)return candidate.tail().end>best.tail().end;
        return candidate.tail().id.compareTo(best.tail().id)<0;
    }
    static List<List<String>> suggestions(List<? extends Stage> es,double[] home,ZoneId zone){
        List<Unit> us=units(es);List<List<String>> out=new ArrayList<>();
        for(int i=0;i<us.size();i++){Unit target=us.get(i),best=null;Stage b=target.head();
            for(int j=0;j<i;j++){Unit u=us.get(j);if(u.next!=null)continue;Stage a=u.tail();
                if(ContinuityRules.automatic(a.end,b.start,a.x,a.y,b.a,b.b,home,zone)&&better(u,best))best=u;
            }
            if(best!=null){best.next=target;target.prev=best;}
        }
        // Existing groups remain intact (even if an internal link was confirmed manually).
        for(Unit u:us)if(u.prev==null&&u.next!=null){List<String> ids=new ArrayList<>();for(Unit v=u;v!=null;v=v.next)for(Stage e:v.stages)ids.add(e.id);out.add(ids);}
        return out;
    }
    static String prior(List<? extends Stage> es,double lat,double lon,long t,double[] home,ZoneId zone){
        Unit best=null;for(Unit u:units(es)){Stage a=u.tail();if(ContinuityRules.automatic(a.end,t,a.x,a.y,lat,lon,home,zone)&&better(u,best))best=u;}
        return best==null?"":best.tail().id;
    }
}
