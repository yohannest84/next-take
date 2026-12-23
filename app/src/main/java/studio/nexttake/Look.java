package studio.nexttake;

import java.io.*;
import java.util.*;

final class Look {
    static final String[] NAMES=GradeBook.names();
    private static final Look[] cache=new Look[NAMES.length];
    final String name;
    final int n;
    final byte[] data;
    final float[] min = {0,0,0}, max = {1,1,1};
    Look(String name, int n) {
        if (n<2 || n>64) throw new IllegalArgumentException("Choose a 2–64 point 3D LUT.");
        this.name=name; this.n=n; data=new byte[3*n*n*n];
    }
    void put(int i, double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Invalid LUT value.");
        data[i]=(byte)Math.round(255*Math.max(0, Math.min(1, value)));
    }
    static synchronized Look preset(int style) {
        if(cache[style]==null)cache[style]=build(style);
        return cache[style];
    }
    private static Look build(int style){
        Look table=new Look(NAMES[style],17);
        if(style>=GradeBook.ORIGINALS){
            GradeBook.fill(style,table);return table;
        }
        int i=0;
        for(int b=0;b<17;b++) for(int g=0;g<17;g++) for(int r=0;r<17;r++) {
            double x=r/16., y=g/16., z=b/16., l=.213*x+.715*y+.072*z;
            double[] out=switch(style) {
                case 1 -> new double[]{1.04*x+.04*(1-l), .99*y+.017, .89*z+.025};
                case 2 -> new double[]{x*1.08-.08*(1-l), y*.98+.037*(1-l), z*.96+.09*(1-l)};
                case 3 -> { double v=1.18*l-.083; yield new double[]{v,v,v}; }
                case 4 -> new double[]{.8*x+.15*l+.056,.81*y+.12*l+.039,.78*z+.10*l+.063};
                default -> new double[]{x,y,z};
            };
            for(double v:out) table.put(i++,v);
        }
        return table;
    }
    static Look parse(Reader input, String name) throws IOException {
        BufferedReader reader=new BufferedReader(input);
        Look table=null;
        float[] lo={0,0,0}, hi={1,1,1};
        int p=0, chars=0;
        String line;
        while((line=reader.readLine())!=null) {
            chars+=line.length()+1;
            if (chars>16000000) throw new IOException("LUT exceeds 16 MB.");
            int comment=line.indexOf('#');
            line=(comment<0?line:line.substring(0,comment)).replace("\uFEFF","").trim();
            if (line.isEmpty() || line.startsWith("TITLE")) continue;
            String[] a=line.split("\\s+");
            if(a[0].equals("LUT_3D_SIZE") && a.length==2 && table==null) {
                table=new Look(name,Integer.parseInt(a[1]));
            } else if ((a[0].equals("DOMAIN_MIN") || a[0].equals("DOMAIN_MAX")) && a.length==4) {
                float[] dst=a[0].endsWith("MIN")?lo:hi;
                for(int j=0;j<3;j++) dst[j]=Float.parseFloat(a[j+1]);
            } else if (a.length==3 && table!=null && p<table.data.length) {
                for(String v:a) table.put(p++,Double.parseDouble(v));
            } else throw new IOException("Expected a 3D .cube file.");
        }
        if(table==null || p!=table.data.length) throw new IOException("Incomplete 3D LUT.");
        for(int j=0;j<3;j++) {
            if (!Float.isFinite(lo[j]) || !Float.isFinite(hi[j]) || lo[j]>=hi[j]) throw new IOException("Invalid LUT domain.");
            table.min[j]=lo[j]; table.max[j]=hi[j];
        }
        return table;
    }
}
