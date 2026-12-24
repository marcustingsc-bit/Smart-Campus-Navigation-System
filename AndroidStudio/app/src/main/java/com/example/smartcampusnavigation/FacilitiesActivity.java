package com.example.smartcampusnavigation;

import android.os.Bundle;
import androidx.appcompat.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.firestore.*;
import java.util.*;

/** Classroom directory: save a regular class and launch entrance-based navigation. */
public class FacilitiesActivity extends LanguageActivity {
    private final Map<String,ClassroomStore.Room> rooms=ClassroomStore.catalog();
    private final Set<String> saved=new HashSet<>();
    private LinearLayout content,results;
    private EditText search;
    private Spinner campuses;
    private TextView hint;
    private int generation;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);content=ClassroomUi.page(this,"Facilities","Find your classrooms and save regular class locations");
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(16);search.setHint(AppLanguage.t(this, "Search classroom or lab"));search.setPadding(ClassroomUi.dp(this,12),0,ClassroomUi.dp(this,12),0);search.setBackground(ClassroomUi.bg(this,0xffffffff,12));content.addView(search,new LinearLayout.LayoutParams(-1,ClassroomUi.dp(this,52)));
        campuses=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,new String[]{"All campuses","Stampin","Tropic City"}){
            @Override public View getView(int pos, View recycled, android.view.ViewGroup parent){
                View v=super.getView(pos,recycled,parent);
                if(v instanceof TextView)((TextView)v).setText(AppLanguage.t(FacilitiesActivity.this,getItem(pos)));
                return v;
            }
            @Override public View getDropDownView(int pos, View recycled, android.view.ViewGroup parent){
                View v=super.getDropDownView(pos,recycled,parent);
                if(v instanceof TextView)((TextView)v).setText(AppLanguage.t(FacilitiesActivity.this,getItem(pos)));
                return v;
            }
        };a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);campuses.setAdapter(a);content.addView(campuses,new LinearLayout.LayoutParams(-1,ClassroomUi.dp(this,48)));
        // Follow the campus selected on the Explore Campus map.
        String selectedCampus = getIntent().getStringExtra("campus");
        if ("Stampin".equalsIgnoreCase(selectedCampus)) campuses.setSelection(1);
        else if ("Tropic City".equalsIgnoreCase(selectedCampus)) campuses.setSelection(2);
        hint=ClassroomUi.text(this,"",13,ClassroomUi.MUTED,false);content.addView(hint);
        // One entry point for the manually confirmed Level 1 -> Level 3/4 transfer.
        // No Level 1 BLE is claimed or required.
        Button transfer = ClassroomUi.button(this,
                "FROM LEVEL 1  →  LEVEL 3 / 4 (BLE + QR)", true);
        ClassroomUi.addButton(this, content, transfer);
        transfer.setOnClickListener(v -> chooseTransferFloor());
        content.addView(ClassroomUi.text(this,
                "Level 1: static map route + camera, without BLE or step tracking. Level 3 has all 9 mapped destinations. Confirm your floor after reaching it to start BLE, Camera and QR navigation.",
                12, ClassroomUi.MUTED, false));
        results=ClassroomUi.vertical(this);content.addView(results);search.clearFocus();
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){render();}public void afterTextChanged(Editable e){}});
        campuses.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int position,long id){render();}public void onNothingSelected(AdapterView<?> p){}});
    }
    @Override protected void onResume(){super.onResume();reload();}
    private boolean valid(int g){return g==generation&&!isFinishing()&&!isDestroyed();}
    private void reload(){final int g=++generation;rooms.clear();rooms.putAll(ClassroomStore.catalog());saved.clear();render();hint.setText(AppLanguage.t(this, "Loading campus updates…"));
        FirebaseFirestore.getInstance().collection("facilities").whereEqualTo("published",true).limit(200).get(Source.SERVER).addOnCompleteListener(this,t->{if(!valid(g))return;if(t.isSuccessful()){for(DocumentSnapshot d:t.getResult()){
            ClassroomStore.Room r=ClassroomStore.parse(d);
            if(r!=null){
                // Legacy hall record is displayed with the current campus name,
                // without adding a duplicate "Azman" entry next to TSA.
                if("Stampin".equals(r.campus) && r.floor==3
                        && Level3LocalRoutes.HALL.equals(Level3LocalRoutes.canonicalName(r.name))){
                    r=new ClassroomStore.Room(r.campus,r.floor,Level3LocalRoutes.HALL,r.description,r.status);
                }
                rooms.put(r.key(),r);
            }
        }hint.setText(AppLanguage.t(this, ClassroomStore.uid()==null ? "Guest mode: browse classrooms and floor maps. Sign in to save or navigate." : "Select a classroom, then Save or Navigate."));}else hint.setText(AppLanguage.t(this, ClassroomStore.uid()==null ? "Guest mode: showing built-in rooms. Sign in to save or navigate." : "Showing built-in rooms. Campus updates could not be loaded."));render();});
        String uid=ClassroomStore.uid();if(uid!=null)ClassroomStore.favourites(uid).get().addOnCompleteListener(this,t->{if(!valid(g)||!uid.equals(ClassroomStore.uid()))return;if(t.isSuccessful()){for(DocumentSnapshot d:t.getResult()){ClassroomStore.Room r=ClassroomStore.parse(d);if(r!=null)saved.add(r.key());}render();}});
    }
    private void render(){if(results==null)return;results.removeAllViews();String q=search.getText().toString().trim().toLowerCase(Locale.US);String campus=String.valueOf(campuses.getSelectedItem());int n=0;
        List<ClassroomStore.Room> list=new ArrayList<>(rooms.values());list.sort(Comparator.comparing((ClassroomStore.Room r)->r.campus).thenComparingInt(r->r.floor).thenComparing(r->r.name));
        String section="";for(ClassroomStore.Room r:list){if(!"All campuses".equals(campus)&&!r.campus.equals(campus))continue;if(!(r.name+" "+r.location()).toLowerCase(Locale.US).contains(q))continue;n++;
            if(!section.equals(r.location())){section=r.location();TextView label=ClassroomUi.text(this,section,15,ClassroomUi.PURPLE,true);label.setPadding(0,ClassroomUi.dp(this,12),0,ClassroomUi.dp(this,8));results.addView(label);}
            LinearLayout c=ClassroomUi.card(this,results);c.addView(ClassroomUi.text(this,r.name,19,ClassroomUi.INK,true));c.addView(ClassroomUi.text(this,r.location(),13,ClassroomUi.MUTED,false));if(!r.description.isEmpty())c.addView(ClassroomUi.text(this,r.description,14,ClassroomUi.MUTED,false));if(!r.status.isEmpty())c.addView(ClassroomUi.text(this,"Status: "+r.status,13,r.isOpen()?ClassroomUi.MUTED:0xffb3261e,true));
            if (ClassroomStore.uid() == null) {
                // Guest: read-only directory; no account and no Firestore favourite write.
                Button map = ClassroomUi.button(this, "View floor map", false);
                ClassroomUi.addButton(this, c, map);
                map.setOnClickListener(v -> ClassroomRoutes.map(this, r.campus, r.floor));
            } else {
                // Signed-in student: preserve the existing Save → Favourites → Navigation flow.
                boolean already=saved.contains(r.key());Button save=ClassroomUi.button(this,already?"✓ Saved in Favourites":"♡ Save classroom",false);save.setEnabled(!already);ClassroomUi.addButton(this,c,save);save.setOnClickListener(v->save(r,save));
                String navLabel = !"Stampin".equals(r.campus) ? "Navigate (Level 6)" :
                        (r.floor == 3 || r.floor == 4)
                        ? "Level 1 → Level " + r.floor + " • BLE + Camera + QR"
                        : r.floor == 1 ? "Navigate on Level 1" : "View / navigate";
                Button nav=ClassroomUi.button(this,navLabel,true);nav.setEnabled(r.isOpen());ClassroomUi.addButton(this,c,nav);nav.setOnClickListener(v->ClassroomRoutes.start(this,r));
            }
        }if(n==0)results.addView(ClassroomUi.text(this,"No classrooms match your search.",16,ClassroomUi.MUTED,false));
    }
    private void chooseTransferFloor() {
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "Start from Level 1"))
                .setMessage(AppLanguage.t(this, "Choose the target floor. Walk along the Level 1 route to the lift, " +
                        "then confirm manually once you physically arrive. No BLE is installed on Level 1."))
                .setItems(AppLanguage.options(this, new String[]{"Level 3", "Level 4"}),
                        (dialog, which) -> chooseTransferRoom(which == 0 ? 3 : 4))
                .setNegativeButton(AppLanguage.t(this, "Cancel"), null)
                .show();
    }

    private void chooseTransferRoom(int floor) {
        List<String> destinations = floor == 3
                ? Level3LocalRoutes.destinations() : Level4LocalRoutes.destinations();
        String[] options = destinations.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(AppLanguage.t(this, "Level " + floor + " • Choose a destination"))
                .setItems(AppLanguage.options(this, options), (dialog, which) -> {
                    String roomName = options[which];
                    ClassroomStore.Room candidate = new ClassroomStore.Room(
                            "Stampin", floor, roomName, "", "");
                    ClassroomStore.Room published = rooms.get(candidate.key());
                    ClassroomRoutes.start(this, published == null ? candidate : published);
                })
                .setNegativeButton(AppLanguage.t(this, "Back"), (dialog, which) -> chooseTransferFloor())
                .show();
    }

    private void save(ClassroomStore.Room r,Button b){String uid=ClassroomStore.uid();if(uid==null){Toast.makeText(this,AppLanguage.t(this, "Please sign in first."),0).show();return;}b.setEnabled(false);b.setText(AppLanguage.t(this, "Saving…"));ClassroomStore.favourites(uid).document(r.key()).set(r.data()).addOnCompleteListener(this,t->{if(!uid.equals(ClassroomStore.uid())||isFinishing())return;if(t.isSuccessful()){saved.add(r.key());Toast.makeText(this,AppLanguage.t(this, r.name+" saved to Favourites"),0).show();render();}else{b.setEnabled(true);b.setText(AppLanguage.t(this, "♡ Save classroom"));Toast.makeText(this,AppLanguage.t(this, "Could not save: "+(t.getException()==null?"Unknown error":t.getException().getMessage())),1).show();}});}
}
