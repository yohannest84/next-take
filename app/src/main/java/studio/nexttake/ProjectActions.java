package studio.nexttake;

import android.content.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import static studio.nexttake.Widgets.*;

/** Common confirmation for Scripts and Review. The default only changes Next Take's records. */
final class ProjectActions {
    static final int WARNING=0xffff9891;
    static void confirm(Widgets app,SharedPreferences db,String id,boolean delete,Runnable done){
        if(Projects.text(db,id)==null)return;
        Projects.Reset reset=new Projects.Reset(db,id,delete);
        String link=db.getString("source."+id,null);
        Script script=new Script(reset.raw);
        String action=delete?"Delete project":"Clear all takes";
        Widgets.Sheet sheet=app.new Sheet(action+"?");
        int n=reset.clips.size(),scenes=script.scenes.size();
        TextView title=app.text(script.title,18,WHITE,true);
        app.single(title);app.add(sheet.box,title,FULL,32,0);
        sheet.label(scenes+(scenes==1?" scene":" scenes")+"   ·   "+n+(n==1?" take":" takes"));
        String message=delete?"Remove this script, all its takes and drafts from Next Take. Your source file and exported videos stay on your phone."
            :"Remove all takes, edits and skips. Keep the script and exports. Start at scene 1 with zero takes.";
        TextView detail=app.text(message,15,WHITE,false);
        detail.setLineSpacing(app.dp(2),1);sheet.box.addView(detail);app.gap(sheet.box,12);
        CheckBox erase=new CheckBox(app);
        erase.setText("Also delete original videos from phone");
        erase.setTextColor(WHITE);erase.setButtonTintList(ColorStateList.valueOf(ZINC));
        erase.setMinHeight(app.dp(48));
        if(n>0)sheet.box.addView(erase);
        TextView note=app.text(n==0?"This can’t be undone.":"Originals stay in Gallery. This reset can’t be undone.",13,MUTED,false);
        erase.setOnCheckedChangeListener((v,on)->{
            note.setTextColor(on?WARNING:MUTED);
            note.setText(on?"Permanently deletes the original takes. Shared files and exports are kept.":"Originals stay in Gallery. This reset can’t be undone.");
        });
        sheet.box.addView(note);app.gap(sheet.box,18);
        LinearLayout buttons=app.row();
        TextView cancel=app.button("Cancel",sheet::close);
        app.add(buttons,cancel,0,50,1);app.gap(buttons,8);
        TextView confirm=app.button(action,()->{});
        confirm.setTextColor(INK);app.surface(confirm,WARNING,10);
        app.add(buttons,confirm,0,50,1.6f);sheet.box.addView(buttons);
        confirm.setOnClickListener(v->{
            confirm.setEnabled(false);
            cancel.setEnabled(false);
            erase.setEnabled(false);
            sheet.dialog.setCancelable(false);
            sheet.dismiss.setVisibility(View.INVISIBLE);
            Set<String> failed=new HashSet<>();
            Runnable finish=()->{
                boolean ok=reset.finish(db,failed);
                if(ok && delete)releaseUnusedLink(app,db,link);
                if(app.isDestroyed())return;
                sheet.close();
                app.toast(ok?(delete?"Project deleted":"All takes cleared"):"Some videos couldn’t be removed. The project was kept. Check Gallery and try again.");
                done.run();
            };
            if(!erase.isChecked()){finish.run();return;}
            confirm.setText("Deleting…");
            new Thread(()->{
                reset.eraseVideos(app.getContentResolver(),failed);
                app.runOnUiThread(finish);
            },"Remove project videos").start();
        });
        sheet.show();
    }
    private static void releaseUnusedLink(Widgets app,SharedPreferences db,String link){
        if(link==null)return;
        for(var entry:db.getAll().entrySet())
            if(entry.getKey().startsWith("source.") && link.equals(entry.getValue()))return;
        try{app.getContentResolver().releasePersistableUriPermission(Uri.parse(link),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException ignored){ /* Permission already expired. */ }
    }
}
