package cl.bikersgon;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.ext.DefaultHandler2;

/** Converts foreign GPS records to the internal interchange schema without inventing time or sensors. */
final class ForeignRoute extends DefaultHandler2 {
    static final int MAX=250000;
    static final class P {double lat,lon,alt=Double.NaN,speed=Double.NaN,lean=Double.NaN;long time;int seg; P(double lat,double lon,int seg){this.lat=lat;this.lon=lon;this.seg=seg;}}
    final ArrayList<P> points=new ArrayList<>(),lines=new ArrayList<>(),track=new ArrayList<>();
    final ArrayList<Long> times=new ArrayList<>();final ArrayDeque<String> stack=new ArrayDeque<>();
    String root="",field="";StringBuilder buf=new StringBuilder();P point;int depth,segment=-1,pointDepth,trackDepth,lineDepth,lineStart;boolean clamp;
    static long time(String s){try{return Instant.parse(s.trim()).toEpochMilli();}catch(Exception e){try{return OffsetDateTime.parse(s.trim()).toInstant().toEpochMilli();}catch(Exception ignored){return 0;}}}
    static double num(String s){try{double n=Double.parseDouble(s.trim());return Double.isFinite(n)?n:Double.NaN;}catch(Exception e){return Double.NaN;}}
    static boolean valid(P p){return Double.isFinite(p.lat)&&Double.isFinite(p.lon)&&Math.abs(p.lat)<=90&&Math.abs(p.lon)<=180;}
    void add(List<P> list,P p)throws SAXException{if(!valid(p))throw new SAXException("Coordenadas invalidas");if(list.size()>=MAX)throw new SAXException("Ruta superior a 250000 puntos");list.add(p);}
    public void startElement(String uri,String local,String q,Attributes a)throws SAXException{String n=local.isEmpty()?q:local;stack.push(n);depth++;if(depth==1){root=n.toLowerCase(Locale.ROOT);if(!root.equals("gpx")&&!root.equals("kml"))throw new SAXException("Formato no compatible: "+root);}
        if(root.equals("gpx")){if(n.equals("trkseg")||n.equals("rte"))segment++;if(n.equals("trkpt")||n.equals("rtept")){point=new P(num(a.getValue("lat")),num(a.getValue("lon")),Math.max(0,segment));pointDepth=depth;}else if(point!=null&&Arrays.asList("ele","time","speed","lean").contains(n)){field=n;buf.setLength(0);}}
        else if(n.equals("Track")&&uri.contains("google.com/kml")){trackDepth=depth;segment++;track.clear();times.clear();clamp=true;}else if(n.equals("LineString")){lineDepth=depth;lineStart=lines.size();segment++;clamp=true;}else if((trackDepth>0&&(n.equals("when")||n.equals("coord")||n.equals("altitudeMode")))||(lineDepth>0&&(n.equals("coordinates")||n.equals("altitudeMode")))){field=n;buf.setLength(0);}}
    public void characters(char[] c,int s,int n)throws SAXException{if(!field.isEmpty()){if(buf.length()+n>24000000)throw new SAXException("Campo XML demasiado grande");buf.append(c,s,n);}}
    public void endElement(String uri,String local,String q)throws SAXException{String n=local.isEmpty()?q:local;if(n.equals(field)){String v=buf.toString().trim();field="";buf.setLength(0);if(point!=null){switch(n){case "ele":point.alt=num(v);break;case "time":point.time=time(v);break;case "speed":point.speed=num(v)*3.6;break;case "lean":point.lean=num(v);break;}}
        else if(n.equals("altitudeMode"))clamp=v.toLowerCase(Locale.ROOT).startsWith("clamp");else if(n.equals("when")){if(times.size()>=MAX)throw new SAXException("Demasiados tiempos");times.add(time(v));}else if(n.equals("coord")){String[] a=v.split("\\s+");if(a.length<2)throw new SAXException("coord invalida");P p=new P(num(a[1]),num(a[0]),segment);if(a.length>2)p.alt=num(a[2]);add(track,p);}else if(n.equals("coordinates")){for(String tuple:v.split("\\s+")){if(tuple.isEmpty())continue;String[] a=tuple.split(",");if(a.length<2)throw new SAXException("coordinates invalidas");P p=new P(num(a[1]),num(a[0]),segment);if(a.length>2)p.alt=num(a[2]);add(lines,p);}}}
        if(point!=null&&depth==pointDepth){add(points,point);point=null;}if(trackDepth==depth){if(!times.isEmpty()&&times.size()!=track.size())throw new SAXException("Cantidad de tiempos y coordenadas distinta");for(int i=0;i<track.size();i++){P p=track.get(i);if(!times.isEmpty())p.time=times.get(i);if(clamp)p.alt=Double.NaN;add(points,p);}trackDepth=0;}if(lineDepth==depth){if(clamp)for(int i=lineStart;i<lines.size();i++)lines.get(i).alt=Double.NaN;lineDepth=0;}depth--;stack.pop();}
    @Override public void startDTD(String name,String publicId,String systemId)throws SAXException{throw new SAXException("DTD no permitido");}
    @Override public InputSource resolveEntity(String publicId,String systemId)throws SAXException{throw new SAXException("Entidad externa no permitida");}
    static List<P> parse(File in)throws Exception{SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);ForeignRoute h=new ForeignRoute();XMLReader r=f.newSAXParser().getXMLReader();r.setProperty("http://xml.org/sax/properties/lexical-handler",h);r.setContentHandler(h);r.setEntityResolver(h);try(InputStream stream=new BufferedInputStream(new FileInputStream(in))){r.parse(new InputSource(stream));}List<P> p=h.points.isEmpty()?h.lines:h.points;if(p.size()<2)throw new IOException("Ruta sin suficientes puntos GPS");return p;}
    static void convert(File in,File out)throws Exception{List<P> ps=parse(in);long first=ps.get(0).time;try(BufferedWriter w=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(out),StandardCharsets.UTF_8))){w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<bikersgon version=\"0.2.7\" speedUnit=\"km/h\" start=\""+first+"\"><recorrido>\n");for(P p:ps){w.write("<point lat=\""+p.lat+"\" lon=\""+p.lon+"\" seg=\""+p.seg+"\"");if(p.time>0)w.write(" time=\""+Instant.ofEpochMilli(p.time)+"\"");if(Double.isFinite(p.alt))w.write(" alt=\""+p.alt+"\"");if(Double.isFinite(p.speed)&&p.speed>=0)w.write(" speed=\""+p.speed+"\"");if(Double.isFinite(p.lean))w.write(" lean=\""+p.lean+"\"");w.write("/>\n");}w.write("</recorrido><sensores/></bikersgon>\n");}}
}
