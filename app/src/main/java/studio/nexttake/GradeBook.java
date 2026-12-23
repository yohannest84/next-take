package studio.nexttake;

/** Authored SDR grades. Each row defines a full transform, independent of the intensity slider. */
final class GradeBook {
    static final String[] GROUPS={"Originals","Portrait","Studio","Cinema","Film","Daylight","Coast","Night","Pastel","Bold","Mono"};
    static final int ORIGINALS=5, PER_GROUP=10;
    static int group(int index){return index<ORIGINALS?0:1+(index-ORIGINALS)/PER_GROUP;}
    static String[] names(){
        String[] names=new String[ORIGINALS+RECIPES.length];
        String[] original={"Clean","Honey","Fjord","Silver","Print"};
        System.arraycopy(original,0,names,0,ORIGINALS);
        for(int i=0;i<RECIPES.length;i++)names[i+ORIGINALS]=RECIPES[i].name;
        return names;
    }
    private static final class Recipe {
        final String name;
        final double contrast,mid,black,sat,cos,sin;
        final double[] dark,light;
        // Each channel in a split tone is signed around 0x80, in 1/255 units.
        Recipe(String name,int contrast,int mid,int black,int saturation,int degrees,int dark,int light){
            this.name=name;
            this.contrast=contrast*.01;this.mid=mid*.01;this.black=black*.01;
            sat=saturation*.01;cos=Math.cos(Math.toRadians(degrees));sin=Math.sin(Math.toRadians(degrees));
            this.dark=tone(dark);this.light=tone(light);
        }
        private static double[] tone(int rgb){
            return new double[]{((rgb>>16)-128)/255.,(((rgb>>8)&255)-128)/255.,((rgb&255)-128)/255.};
        }
    }
    static void fill(int index,Look table){
        Recipe f=RECIPES[index-ORIGINALS];
        int offset=0;
        double[] rgb=new double[3];
        for(int b=0;b<table.n;b++)for(int g=0;g<table.n;g++)for(int r=0;r<table.n;r++){
            double x=r/(table.n-1.),y=g/(table.n-1.),z=b/(table.n-1.);
            double l=.213*x+.715*y+.072*z;
            if(f.name.equals("Infrared"))l=.09*x+.89*y+.02*z;
            if(f.name.equals("Newsprint"))l=.42*x+.47*y+.11*z;
            // S-curve around middle gray, plus independently shaped shadows and mids.
            double mid=4*l*(1-l),low=(1-l)*(1-l);
            double value=l+mid*(f.contrast*(l-.5)+f.mid)+f.black*low;
            double u=z-l,v=x-l;
            double red=(v*f.cos-u*f.sin)*f.sat,blue=(u*f.cos+v*f.sin)*f.sat;
            rgb[0]=red;rgb[1]=-(.213*red+.072*blue)/.715;rgb[2]=blue;
            double shadows=(1-l)*(.35+mid),lights=l*(.18+mid);
            for(int c=0;c<3;c++){
                double out=value+rgb[c]+shadows*f.dark[c]+lights*f.light[c];
                table.put(offset++,out);
            }
        }
    }
    private static final Recipe[] RECIPES={
        // Name, contrast, midtone lift, black level, saturation, hue rotation, shadows, highlights
        // Portrait
        new Recipe("Soft Key",5,6,3,92,0,0x7C8089,0x89847F),
        new Recipe("Close Up",14,4,1,104,1,0x777E86,0x857F7D),
        new Recipe("Velvet",-6,1,7,89,-3,0x897A8C,0x867E7E),
        new Recipe("Day Room",3,9,2,107,0,0x82858A,0x808589),
        new Recipe("Porcelain",-9,10,4,78,3,0x7C8391,0x8A8184),
        new Recipe("Cocoa",16,-3,4,98,-1,0x887B75,0x92827A),
        new Recipe("Bloom",-3,8,5,97,-5,0x8A7788,0x918684),
        new Recipe("Canvas",7,2,6,80,2,0x778581,0x95877C),
        new Recipe("Natural",9,3,0,99,0,0x7F8081,0x818281),
        new Recipe("Bronze",19,1,2,113,4,0x747F82,0x988774),
        // Studio
        new Recipe("High Key",-6,14,5,91,0,0x808080,0x858889),
        new Recipe("Crisp",19,2,0,108,-1,0x777A83,0x838585),
        new Recipe("Steel",10,-3,2,73,3,0x707F90,0x77818F),
        new Recipe("Gallery",3,0,7,68,-3,0x817E85,0x898681),
        new Recipe("Strobe",32,1,-3,80,0,0x707079,0x939398),
        new Recipe("Slate",13,-7,3,52,1,0x738293,0x848186),
        new Recipe("Prime",8,4,0,116,-3,0x808080,0x808080),
        new Recipe("Pearl",-13,9,6,63,4,0x818B8A,0x8F818F),
        new Recipe("Hard Key",28,-4,-6,104,-2,0x7C787D,0x90867F),
        new Recipe("Ink",24,-9,1,64,5,0x6F7C89,0x868084),
        // Cinema
        new Recipe("Scope",18,0,3,87,1,0x588891,0xA58569),
        new Recipe("Dusk",9,-7,4,88,-6,0x7874A0,0xA57C79),
        new Recipe("Thriller",24,-8,1,64,8,0x538B89,0x809270),
        new Recipe("Block",23,2,-1,114,-5,0x578298,0xAF876E),
        new Recipe("Metro",8,-5,9,76,12,0x668F86,0x96788C),
        new Recipe("Nocturne",20,-11,0,82,-4,0x605C9B,0x887E9F),
        new Recipe("Drama",26,1,3,71,2,0x766B85,0xAC8778),
        new Recipe("Border",16,4,8,62,12,0x737E66,0xA99062),
        new Recipe("Horizon",4,4,5,106,8,0x537C9B,0x9A8279),
        new Recipe("Epic",31,-1,-2,92,-10,0x697391,0x9D976F),
        // Film
        new Recipe("Negative",-11,2,13,82,0,0x798E96,0x9B8475),
        new Recipe("Slide",25,-2,0,131,4,0x827496,0x8F837B),
        new Recipe("Super 8",6,4,14,77,13,0x90865F,0xAF9065),
        new Recipe("Archive",-17,-3,16,42,-6,0x998279,0x947D6A),
        new Recipe("Matinee",14,2,7,84,-10,0x778770,0xA38978),
        new Recipe("Classic",8,-2,9,95,6,0x8D7771,0x878B6B),
        new Recipe("Expired",-9,6,12,121,-16,0x9F68A0,0x74997F),
        new Recipe("Lab",17,0,3,105,13,0x677CA0,0x9D7077),
        new Recipe("Memory",-14,8,8,94,-7,0x827489,0x9C8177),
        new Recipe("Halation",13,1,8,112,-4,0x987375,0xB1776B),
        // Daylight
        new Recipe("Dawn",-5,7,3,102,-7,0x78789D,0xB98978),
        new Recipe("Noon",18,8,-2,93,0,0x7D8790,0x888D8D),
        new Recipe("Sunbeam",4,12,2,120,5,0x898273,0xAC9469),
        new Recipe("Overcast",-8,0,3,74,1,0x728489,0x7B898B),
        new Recipe("Orchard",8,4,4,109,12,0x7A916E,0x979174),
        new Recipe("Desert",16,5,6,79,4,0x9C7C63,0xB19465),
        new Recipe("Meadow",-6,6,6,89,18,0x6C917A,0x8A9372),
        new Recipe("Sienna",13,-4,2,104,-12,0x957669,0xA87A5C),
        new Recipe("Daybreak",12,7,0,87,-8,0x806D8F,0x9E8E86),
        new Recipe("Clear Air",5,3,-2,111,5,0x69889A,0x7C8993),
        // Coast
        new Recipe("Marine",18,-2,3,112,9,0x49849C,0x849492),
        new Recipe("Sea Foam",-12,8,7,78,-8,0x5DA197,0x7CA28C),
        new Recipe("Lagoon",6,5,1,126,-13,0x589899,0x8F9172),
        new Recipe("Arctic",10,6,3,58,3,0x627EA5,0x6A8BAB),
        new Recipe("Surf",21,4,-3,108,-9,0x587C9F,0x8993A2),
        new Recipe("Salt",-7,10,11,52,0,0x778C95,0x898E8A),
        new Recipe("Cove",15,-6,3,92,18,0x498978,0x828795),
        new Recipe("Pacific",9,-2,6,123,13,0x5567A6,0x8496AB),
        new Recipe("Drift",0,2,9,82,-10,0x6E7F8A,0xA48E7F),
        new Recipe("Reef",12,1,2,141,-18,0x608A80,0x95948C),
        // Night
        new Recipe("Neon",17,-6,-2,150,-12,0x5354B2,0xC467AB),
        new Recipe("Violet",11,-4,5,99,8,0x8B61A7,0xB974AF),
        new Recipe("Aurora",5,-3,2,127,23,0x39916B,0x799DC3),
        new Recipe("Cobalt",23,-8,2,103,2,0x4358BA,0x697ECD),
        new Recipe("Alley",25,-9,5,74,-5,0x488476,0xC49055),
        new Recipe("Laser",31,-3,-5,133,19,0x5862AA,0xB56191),
        new Recipe("Rose Bar",8,-7,8,116,-18,0x9C597E,0xD07684),
        new Recipe("Afterglow",-3,-2,4,96,13,0x716398,0xB28569),
        new Recipe("City",12,-6,-1,69,0,0x67798D,0xB69877),
        new Recipe("Midnight",30,-15,2,71,7,0x536999,0x7D7F98),
        // Pastel
        new Recipe("Lilac",-13,9,9,78,-8,0x9878A3,0x9683AC),
        new Recipe("Sorbet",-19,13,4,106,6,0x9F8382,0xAF8B79),
        new Recipe("Cloud",-22,8,14,48,0,0x77869A,0x8C8B96),
        new Recipe("Peach",-8,8,11,89,-4,0x978578,0xB78A75),
        new Recipe("Petal",-12,6,7,95,-15,0xA4768F,0xB27796),
        new Recipe("Powder",-17,10,7,62,-6,0x708FA3,0x708EC0),
        new Recipe("Pistachio",-14,9,8,86,13,0x789C77,0x8F9E78),
        new Recipe("Silk",-9,5,10,57,4,0x8D8082,0x988B87),
        new Recipe("Candy",-6,9,6,123,-12,0x75769D,0xB47C9E),
        new Recipe("Haze",-26,3,13,75,11,0x7E87AA,0x94828B),
        // Bold
        new Recipe("Pop",19,3,-3,147,0,0x797D86,0x858881),
        new Recipe("Electric",25,1,-1,139,-22,0x6551B3,0x71A2B2),
        new Recipe("Cherry",21,0,1,125,-14,0xA95578,0xB77876),
        new Recipe("Fire",20,3,0,143,9,0x967469,0xC08A49),
        new Recipe("Acid",12,1,3,131,35,0x589E76,0xA2AE5B),
        new Recipe("Crush",35,-5,-8,118,-5,0x795B79,0x977D76),
        new Recipe("Royal",28,0,3,110,22,0x7464B2,0xB9719A),
        new Recipe("Jungle",13,-3,2,137,18,0x409959,0x90985F),
        new Recipe("Cross",17,4,4,136,-27,0x974CA0,0x64AE80),
        new Recipe("Punch",31,4,-4,121,7,0x6D7F86,0x98837D),
        // Mono
        new Recipe("Graphite",11,1,1,0,0,0x808080,0x808080),
        new Recipe("Charcoal",33,-5,-6,0,0,0x808080,0x808080),
        new Recipe("Newsprint",20,2,10,0,0,0x7D8080,0x898982),
        new Recipe("Platinum",-7,7,3,0,0,0x75808D,0x82828C),
        new Recipe("Sepia",8,1,4,0,0,0x977C62,0xAB895D),
        new Recipe("Cyanotype",24,-1,1,0,0,0x4159A2,0x5A9DCA),
        new Recipe("Selenium",15,0,4,0,0,0x886D95,0x957F8E),
        new Recipe("Infrared",27,6,-3,0,0,0x797B88,0x81848B),
        new Recipe("Carbon",43,-3,-8,0,0,0x747582,0x84888C),
        new Recipe("Fog",-18,6,14,0,0,0x808080,0x808080),
    };
}
