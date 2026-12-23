package studio.nexttake;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import static studio.nexttake.Widgets.*;

/** Category strip and sample portraits for the built-in SDR tables. */
final class LookBrowser {
    private final Widgets host;
    private final SharedPreferences db;
    private final LinearLayout tabs,grid;
    private final HorizontalScrollView scroll;
    private final Set<String> favorites;
    private final Bitmap atlas;
    private final String active;
    private final java.util.function.IntConsumer choose;
    private static final int SAVED=-1;

    LookBrowser(Widgets host,LinearLayout box,SharedPreferences db,String active,java.util.function.IntConsumer choose){
        this.host=host;this.db=db;this.active=active;this.choose=choose;
        favorites=new HashSet<>(db.getStringSet("favoriteLooks",Collections.emptySet()));
        atlas=BitmapFactory.decodeResource(host.getResources(),R.drawable.look_grid);
        tabs=host.row();grid=host.column();
        scroll=new HorizontalScrollView(host);scroll.setHorizontalScrollBarEnabled(false);scroll.addView(tabs);
        host.add(box,scroll,FULL,46,0);host.gap(box,8);
        for(int group=SAVED;group<GradeBook.GROUPS.length;group++){
            int pos=group;
            TextView b=host.button(group==SAVED?"Favorites":GradeBook.GROUPS[group],()->show(pos));
            b.setSingleLine(false);b.setMaxLines(1);host.pad(b,12,0);b.setTextSize(13);host.add(tabs,b,FIT,40,0);
        }
        host.add(box,grid,FULL,FIT,0);
        int index=Arrays.asList(Look.NAMES).indexOf(active);
        show(GradeBook.group(Math.max(0,index)));
    }
    private void show(int group){
        for(int i=0;i<tabs.getChildCount();i++){
            TextView b=(TextView)tabs.getChildAt(i);
            boolean selected=group==i-1;
            b.setSelected(selected);
            b.setTextColor(selected?INK:MUTED);
            host.surface(b,selected?ZINC:0,10);
            if(selected)scroll.post(()->scroll.scrollTo(Math.max(0,b.getLeft()-scroll.getWidth()/2+b.getWidth()/2),0));
        }
        grid.removeAllViews();
        LinearLayout row=null;int count=0;
        for(int i=0;i<Look.NAMES.length;i++){
            String name=Look.NAMES[i];
            if(group==SAVED?!favorites.contains(name):GradeBook.group(i)!=group)continue;
            if(count%5==0){
                row=host.row();grid.addView(row);
            }
            int index=i;
            LinearLayout tile=host.column();tile.setGravity(CENTER);host.pad(tile,2,4);
            FrameLayout art=new FrameLayout(host);
            int size=atlas.getWidth()/5;
            ImageView pic=new ImageView(host);
            pic.setImageBitmap(Bitmap.createBitmap(atlas,(i%5)*size,(i/5)*size,size,size));
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            art.addView(pic,new FrameLayout.LayoutParams(FULL,FULL));
            boolean selected=name.equals(active);
            GradientDrawable border=host.shape(0,8);
            if(selected)border.setStroke(host.dp(3),ZINC);
            art.setBackground(host.shape(DIM,8));art.setClipToOutline(true);art.setForeground(border);
            TextView star=host.text("★",14,WHITE,true);
            star.setGravity(CENTER);star.setBackground(host.shape(0xb20f1115,10));
            art.addView(star,new FrameLayout.LayoutParams(host.dp(20),host.dp(20),Gravity.TOP|Gravity.END));
            star.setVisibility(favorites.contains(name)?View.VISIBLE:View.GONE);
            host.add(tile,art,FULL,68,0);
            TextView caption=host.text(name,11,selected?ZINC:WHITE,true);
            caption.setMaxLines(1);caption.setGravity(CENTER);
            caption.setAutoSizeTextTypeUniformWithConfiguration(8,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            host.add(tile,caption,FULL,26,0);
            tile.setSelected(selected);tile.setContentDescription(name);
            tile.setOnClickListener(v->choose.accept(index));
            tile.setOnLongClickListener(v->{
                boolean added=favorites.add(name);
                if(!added)favorites.remove(name);
                db.edit().putStringSet("favoriteLooks",new HashSet<>(favorites)).apply();
                star.setVisibility(added?View.VISIBLE:View.GONE);
                host.toast(added?name+" added to favorites":name+" removed from favorites");
                if(group==SAVED)show(group);
                return true;
            });
            host.add(row,tile,0,FIT,1);count++;
        }
        if(count==0){
            TextView empty=host.text("Hold a look in any category to save it here.",14,MUTED,false);
            empty.setGravity(CENTER);host.add(grid,empty,FULL,100,0);
        }else while(count++%5!=0)host.add(row,new Space(host),0,1,1);
    }
}
