package cl.bikersgon;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Recover only the known legacy export shape: complete GPS block, truncated sensor tail. */
final class LegacyXmlRepair {
    static final class Info {
        final int points, samples;
        Info(int points,int samples){this.points=points;this.samples=samples;}
    }
    static Info repair(File src,File dst)throws IOException {
        int points=0,samples=0,phase=0;
        boolean incomplete=false;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(src),StandardCharsets.UTF_8));
            BufferedWriter w=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(dst),StandardCharsets.UTF_8))) {
            String line;
            while((line=r.readLine())!=null){
                String s=line.trim();
                if(s.isEmpty())continue;
                if(incomplete)throw new IOException("Daño dentro del XML, no solo al final");
                switch(phase){
                    case 0: if(!s.startsWith("<?xml")||!s.endsWith("?>"))throw new IOException("Encabezado no reconocido");phase=1;break;
                    case 1: if(!s.startsWith("<bikersgon ")||!s.endsWith(">"))throw new IOException("XML Bikersgon no reconocido");phase=2;break;
                    case 2: if(!s.equals("<recorrido>"))throw new IOException("Recorrido no reconocido");phase=3;break;
                    case 3: if(s.equals("</recorrido>")){phase=4;break;}if(!s.startsWith("<point ")||!s.endsWith("/>"))throw new IOException("Bloque GPS incompleto");points++;break;
                    case 4: if(!s.startsWith("<sensores ")||!s.endsWith(">"))throw new IOException("Sensores no reconocidos");phase=5;break;
                    case 5:
                        if(s.equals("</sensores>")){phase=6;break;}
                        if(!s.startsWith("<sample "))throw new IOException("Registro de sensor no reconocido");
                        if(!s.endsWith("/>")){if(s.indexOf('>',0)>=0||s.indexOf('<',1)>=0)throw new IOException("Registro de sensor dañado");incomplete=true;continue;}
                        samples++;break;
                    case 6: if(!s.equals("</bikersgon>"))throw new IOException("Cierre no reconocido");phase=7;break;
                    default: throw new IOException("Contenido después del cierre");
                }
                w.write(line);w.newLine();
            }
            if(points==0||phase<4||phase==7)throw new IOException("No es un XML recuperable por truncamiento final");
            if(phase==4)w.write("<sensores frecuenciaObjetivoHz=\"20\">\n");
            if(phase<=5)w.write("</sensores>\n");
            w.write("</bikersgon>\n");
        }
        return new Info(points,samples);
    }
}
