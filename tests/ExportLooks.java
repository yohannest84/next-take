package studio.nexttake;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.HashSet;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Exports the exact camera tables and checks their import before delivery. */
public class ExportLooks {
    public static void main(String[] args) throws Exception {
        Path dir=Path.of("build","NextTake-LUTs");
        Files.createDirectories(dir);
        Files.copy(Path.of("looks/README.txt"),dir.resolve("README.txt"),StandardCopyOption.REPLACE_EXISTING);
        BufferedImage raw=ImageIO.read(new File("app/src/test/resources/presenter.png"));
        BufferedImage sample=new BufferedImage(SIDE,SIDE,BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics=sample.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        int cropY=(int)(raw.getHeight()*.54-raw.getWidth()*.5);
        graphics.drawImage(raw,0,0,SIDE,SIDE,0,cropY,raw.getWidth(),cropY+raw.getWidth(),null);
        graphics.dispose();
        BufferedImage sheet=new BufferedImage(SIDE*5,SIDE*((Look.NAMES.length+4)/5),BufferedImage.TYPE_INT_RGB);
        HashSet<String> names=new HashSet<>();
        for(int i=0;i<Look.NAMES.length;i++){
            Look table=Look.preset(i);
            if(!names.add(table.name))throw new AssertionError(table.name);
            Path folder=dir.resolve(GradeBook.GROUPS[GradeBook.group(i)]);
            Files.createDirectories(folder);
            Path file=folder.resolve(table.name+".cube");
            for(int row=0;row<SIDE;row++)for(int col=0;col<SIDE;col++){
                int color=apply(table,sample.getRGB(col,row));
                sheet.setRGB(i%5*SIDE+col,i/5*SIDE+row,color);
            }
            try(BufferedWriter writer=Files.newBufferedWriter(file)){
                writer.write("# Next Take original LUT, CC0-1.0\nTITLE \""+table.name+"\"\nLUT_3D_SIZE "+table.n+"\n");
                for(int b=0;b<table.data.length;b++){
                    writer.write(Float.toString((table.data[b]&255)/255f));
                    writer.write(b%3==2?'\n':' ');
                }
            }
            try(BufferedReader reader=Files.newBufferedReader(file)){
                if(!Arrays.equals(table.data,Look.parse(reader,table.name).data))throw new AssertionError(file);
            }
            System.out.println(file+" verified");
        }
        Path assets=Path.of("app/src/main/res/drawable-nodpi");
        Files.createDirectories(assets);
        ImageIO.write(sheet,"jpg",assets.resolve("look_grid.jpg").toFile());
        Path charts=Path.of("docs/grades");
        Files.createDirectories(charts);
        for(int group=0;group<GradeBook.GROUPS.length;group++){
            int w=SIDE+14,h=SIDE+40;
            BufferedImage chart=new BufferedImage(w*5+14,h*(group==0?1:2)+14,BufferedImage.TYPE_INT_RGB);
            Graphics2D c=chart.createGraphics();
            c.setColor(new Color(0x0f1115));c.fillRect(0,0,chart.getWidth(),chart.getHeight());
            c.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            c.setFont(new Font(Font.SANS_SERIF,Font.BOLD,14));
            c.setColor(new Color(0xf7f9fd));
            int slot=0;
            for(int i=0;i<Look.NAMES.length;i++){
                if(GradeBook.group(i)!=group)continue;
                int x=14+(slot%5)*w,y=14+(slot/5)*h;
                c.drawImage(sheet.getSubimage(i%5*SIDE,i/5*SIDE,SIDE,SIDE),x,y,null);
                c.drawString(Look.NAMES[i],x,y+SIDE+22);slot++;
            }
            c.dispose();
            ImageIO.write(chart,"png",charts.resolve(GradeBook.GROUPS[group]+".png").toFile());
        }
    }
    private static final int SIDE=128;
    // Match the camera shader's trilinear interpolation for the bundled 17-point tables.
    static int apply(Look t,int pixel){
        double x=((pixel>>16)&255)*16./255,y=((pixel>>8)&255)*16./255,z=(pixel&255)*16./255;
        int r=Math.min(15,(int)x),g=Math.min(15,(int)y),b=Math.min(15,(int)z);
        x-=r;y-=g;z-=b;
        int rgb=0;
        for(int c=0;c<3;c++){
            double value=0;
            for(int dz=0;dz<2;dz++)for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++){
                int i=3*((b+dz)*289+(g+dy)*17+r+dx)+c;
                value+=(dx==0?1-x:x)*(dy==0?1-y:y)*(dz==0?1-z:z)*(t.data[i]&255);
            }
            rgb=(rgb<<8)|(int)Math.round(value);
        }
        return rgb;
    }
}
