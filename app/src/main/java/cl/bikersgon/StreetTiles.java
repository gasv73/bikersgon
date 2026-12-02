package cl.bikersgon;
import android.content.Context;
import android.net.Uri;
import android.net.http.HttpResponseCache;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.net.*;
import java.util.*;
/** Native network adapter: only the currently visible OSM tiles; normal HTTP cache. */
final class StreetTiles {
    static synchronized void init(Context c){try{if(HttpResponseCache.getInstalled()==null)HttpResponseCache.install(new File(c.getCacheDir(),"street-http"),64L*1024*1024);}catch(IOException ignored){}}
    static WebResourceResponse get(Uri u){
        if(!"https".equals(u.getScheme())||!"bikersgon.local".equals(u.getHost()))return null;
        try{String path=u.getPath();if(path==null||!path.matches("/tiles/[0-9]{1,2}/[0-9]{1,7}/[0-9]{1,7}\\.png"))return error();String[] q=path.split("/");int z=Integer.parseInt(q[2]),x=Integer.parseInt(q[3]),y=Integer.parseInt(q[4].replace(".png",""));if(z<2||z>18||x<0||y<0||x>=(1<<z)||y>=(1<<z))return error();
            HttpURLConnection c=(HttpURLConnection)new URL("https://tile.openstreetmap.org/"+z+"/"+x+"/"+y+".png").openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setInstanceFollowRedirects(false);c.setUseCaches(true);c.setRequestProperty("User-Agent","Bikersgon/0.2.7 (Android; https://github.com/gasv73/bikersgon)");
            try{if(c.getResponseCode()!=200)return error();ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>1024*1024)return error();out.write(b,0,n);}}Map<String,String> headers=new HashMap<>();headers.put("Access-Control-Allow-Origin","*");String cache=c.getHeaderField("Cache-Control");headers.put("Cache-Control",cache==null?"public, max-age=604800":cache);return new WebResourceResponse("image/png",null,200,"OK",headers,new ByteArrayInputStream(out.toByteArray()));}finally{c.disconnect();}
        }catch(Exception e){return error();}
    }
    private static WebResourceResponse error(){return new WebResourceResponse("text/plain","UTF-8",503,"Map unavailable",Collections.singletonMap("Access-Control-Allow-Origin","*"),new ByteArrayInputStream(new byte[0]));}
}
