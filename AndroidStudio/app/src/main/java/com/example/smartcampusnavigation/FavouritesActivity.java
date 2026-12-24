package com.example.smartcampusnavigation;

import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.google.firebase.firestore.*;
import java.util.*;

/** Per-account saved classes. Clicking a card opens the corresponding navigation flow. */
public class FavouritesActivity extends LanguageActivity {
    private LinearLayout content,results;
    private TextView hint;
    private int generation;
    @Override protected void onCreate(Bundle b){super.onCreate(b);content=ClassroomUi.page(this,"Favourites","My saved classrooms • tap a room to navigate");Button browse=ClassroomUi.button(this,"＋ Find classrooms",false);ClassroomUi.addButton(this,content,browse);browse.setOnClickListener(v->startActivity(new Intent(this,FacilitiesActivity.class)));hint=ClassroomUi.text(this,"",14,ClassroomUi.MUTED,false);hint.setPadding(0,ClassroomUi.dp(this,12),0,ClassroomUi.dp(this,12));content.addView(hint);results=ClassroomUi.vertical(this);content.addView(results);}
    @Override protected void onResume(){super.onResume();load();}
    private boolean valid(int g,String uid){return g==generation&&!isFinishing()&&!isDestroyed()&&uid.equals(ClassroomStore.uid());}
    private void load(){final int g=++generation;results.removeAllViews();String uid=ClassroomStore.uid();if(uid==null){hint.setText(AppLanguage.t(this, "Please sign in to see your saved classrooms."));return;}hint.setText(AppLanguage.t(this, "Loading saved classrooms…"));
        ClassroomStore.favourites(uid).get().addOnCompleteListener(this,t->{if(!valid(g,uid))return;if(!t.isSuccessful()){hint.setText(AppLanguage.t(this, "Unable to load favourites. Reopen or retry."));return;}
            Map<String,ClassroomStore.Room> rooms=new LinkedHashMap<>();Map<String,List<DocumentReference>> docs=new LinkedHashMap<>();List<DocumentSnapshot> legacy=new ArrayList<>();
            for(DocumentSnapshot d:t.getResult()){ClassroomStore.Room r=ClassroomStore.parse(d);if(r==null){legacy.add(d);continue;}rooms.put(r.key(),r);docs.computeIfAbsent(r.key(),k->new ArrayList<>()).add(d.getReference());}
            // Published facility info can override the saved copy's name/location description/status.
            FirebaseFirestore.getInstance().collection("facilities").whereEqualTo("published",true).limit(200).get(Source.SERVER).addOnCompleteListener(this,p->{if(!valid(g,uid))return;if(p.isSuccessful()){for(DocumentSnapshot d:p.getResult()){ClassroomStore.Room r=ClassroomStore.parse(d);if(r!=null&&rooms.containsKey(r.key()))rooms.put(r.key(),r);}}render(uid,rooms,docs,legacy,p.isSuccessful());});
        });
    }
    private void render(String uid,Map<String,ClassroomStore.Room> rooms,Map<String,List<DocumentReference>> docs,List<DocumentSnapshot> legacy,boolean refreshed){results.removeAllViews();hint.setText(AppLanguage.t(this, rooms.isEmpty()&&legacy.isEmpty()?"No saved classrooms yet. Save your regular classrooms in Facilities.":rooms.size()+" saved classroom(s)"+(refreshed?"":" • campus updates unavailable")));
        for(ClassroomStore.Room r:rooms.values()){
            LinearLayout c=ClassroomUi.card(this,results);TextView title=ClassroomUi.text(this,"♡  "+(r.floor==3 && "Stampin".equals(r.campus) ? Level3LocalRoutes.canonicalName(r.name) : r.name),20,ClassroomUi.INK,true);c.addView(title);c.addView(ClassroomUi.text(this,r.location(),14,ClassroomUi.MUTED,false));c.addView(ClassroomUi.text(this,"Stampin".equals(r.campus)?"Start: Main Entrance":"Start: confirmed Level 6 lift",13,ClassroomUi.PURPLE,false));if(!r.isOpen())c.addView(ClassroomUi.text(this,"Status: "+r.status,13,0xffb3261e,true));
            c.setClickable(true);c.setFocusable(true);c.setOnClickListener(v->ClassroomRoutes.start(this,r));Button nav=ClassroomUi.button(this,"Navigate",true);nav.setEnabled(r.isOpen());ClassroomUi.addButton(this,c,nav);nav.setOnClickListener(v->ClassroomRoutes.start(this,r));Button remove=ClassroomUi.button(this,"Remove",false);ClassroomUi.addButton(this,c,remove);remove.setOnClickListener(v->confirmRemove(uid,r.floor==3 && "Stampin".equals(r.campus) ? Level3LocalRoutes.canonicalName(r.name) : r.name,docs.get(r.key())));
        }
        for(DocumentSnapshot d:legacy){LinearLayout c=ClassroomUi.card(this,results);String name=ClassroomStore.str(d,"name");if(name.isEmpty())name=d.getId();final String label=name;c.addView(ClassroomUi.text(this,label,18,ClassroomUi.INK,true));c.addView(ClassroomUi.text(this,"Old favourite: floor information missing. Save this room again from Facilities to enable navigation.",14,ClassroomUi.MUTED,false));Button remove=ClassroomUi.button(this,"Remove",false);ClassroomUi.addButton(this,c,remove);remove.setOnClickListener(v->confirmRemove(uid,label,Collections.singletonList(d.getReference())));}
    }
    private void confirmRemove(String uid,String name,List<DocumentReference> refs){new AlertDialog.Builder(this).setTitle(AppLanguage.t(this, "Remove classroom?")).setMessage(AppLanguage.t(this, "Remove "+name+" from Favourites?")).setNegativeButton(AppLanguage.t(this, "Cancel"),null).setPositiveButton(AppLanguage.t(this, "Remove"),(d,w)->{if(!uid.equals(ClassroomStore.uid()))return;
        WriteBatch batch=FirebaseFirestore.getInstance().batch();for(DocumentReference ref:refs)batch.delete(ref);batch.commit().addOnCompleteListener(this,t->{if(isFinishing()||!uid.equals(ClassroomStore.uid()))return;if(t.isSuccessful()){Toast.makeText(this,AppLanguage.t(this, "Removed from Favourites"),0).show();load();}else Toast.makeText(this,AppLanguage.t(this, "Could not remove favourite"),1).show();});}).show();}
}
