package studio.nexttake;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Exports the exact camera tables and checks their import before delivery. */
public class ExportLooks {
    public static void main(String[] args) throws Exception {
        Path dir=Path.of("looks");
        Files.createDirectories(dir);
        for(int i=0;i<Look.NAMES.length;i++){
            Look table=Look.preset(i);
            Path file=dir.resolve(table.name+".cube");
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
    }
}
