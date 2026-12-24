package com.example.smartcampusnavigation;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.util.TypedValue;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import android.view.View;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import java.io.*;
import java.util.*;

/** Admin tools. Every database write is independently authorized by Firestore Rules. */
public class AdminActivity extends LanguageActivity {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private LinearLayout content;
    private int generation;
    private boolean authorized;
    private String mapKey;
    private static final int PICK_MAP=701;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state); setContentView(R.layout.activity_admin);
        content=findViewById(R.id.adminContent);
        // Keep the purple header below the camera cutout and system status bar.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        WindowInsetsControllerCompat bars=WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(true);
        View root=findViewById(R.id.adminRoot);
        View header=findViewById(R.id.adminHeader);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            Insets safe=insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime=insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(safe.left,0,safe.right,Math.max(safe.bottom,ime.bottom));
            header.setPadding(0,safe.top,0,0);
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(root);
        if(state!=null) mapKey=state.getString("mapKey");
    }
    @Override protected void onResume(){
        super.onResume();
        verify(() -> { if(generation==0) dashboard(); });
    }
    @Override protected void onSaveInstanceState(Bundle b){ super.onSaveInstanceState(b); b.putString("mapKey",mapKey); }
    private void verify(Runnable action){
        FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();
        if(u==null){logout();return;}
        db.collection("admins").document(u.getUid()).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(isFinishing()||isDestroyed())return;
            FirebaseUser now=FirebaseAuth.getInstance().getCurrentUser();
            if(now==null||!now.getUid().equals(u.getUid())||!t.isSuccessful()||!t.getResult().exists()||!"admin".equals(t.getResult().getString("role"))){
                authorized=false; toast("Admin permission could not be verified."); logout();return;
            }
            authorized=true; action.run();
        });
    }
    private void toast(String msg){Toast.makeText(this,AppLanguage.t(this, msg),Toast.LENGTH_LONG).show();}
    private boolean valid(int g){return !isFinishing()&&!isDestroyed()&&generation==g;}
    private void screen(String title){
        generation++; content.removeAllViews();
        ((TextView)findViewById(R.id.adminTitle)).setText(AppLanguage.t(this, title));
        boolean home="Admin Dashboard".equals(title);
        findViewById(R.id.adminSubtitle).setVisibility(home?View.VISIBLE:View.GONE);
        findViewById(R.id.adminHeaderArt).setVisibility(home?View.VISIBLE:View.GONE);
        findViewById(R.id.adminHeaderIcon).setVisibility(home?View.VISIBLE:View.GONE);
        ((ScrollView)findViewById(R.id.adminScroll)).scrollTo(0,0);
    }
    // Modern admin UI components, created in Java so no new layout dependencies are needed.
    private static final int PURPLE = 0xff6d4bd2;
    private static final int DEEP = 0xff241c45;
    private static final int MUTED = 0xff78728b;
    private static final int LAVENDER = 0xfff1ecff;
    private static final int OUTLINE = 0xffe8e2f2;
    private static final int DANGER = 0xffbf3156;

    private int dp(float n){ return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable shape(int bg, float radius, int stroke){
        GradientDrawable d=new GradientDrawable();
        d.setColor(bg); d.setCornerRadius(dp(radius));
        if(stroke!=0) d.setStroke(dp(1),stroke);
        return d;
    }
    private LinearLayout column(){
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }
    private TextView textView(String text, float size, int color, boolean bold){
        TextView v=new TextView(this); v.setText(AppLanguage.t(this, text)); v.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);
        v.setTextColor(color); if(bold) v.setTypeface(null,Typeface.BOLD);
        return v;
    }
    private LinearLayout.LayoutParams block(int bottom){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(bottom); return lp;
    }
    private void pageIntro(String eyebrow,String heading,String description){
        LinearLayout intro=column(); intro.setPadding(dp(4),dp(2),dp(4),dp(12));
        TextView tag=textView(eyebrow.toUpperCase(Locale.ROOT),11,PURPLE,true);
        intro.addView(tag,block(7));
        intro.addView(textView(heading,22,DEEP,true),block(5));
        intro.addView(textView(description,13.5f,MUTED,false));
        content.addView(intro,block(10));
    }
    private void section(String title){
        TextView t=textView(title,14,DEEP,true);
        t.setPadding(dp(3),dp(12),0,dp(10));content.addView(t);
    }
    private LinearLayout panel(){
        LinearLayout c=column(); c.setPadding(dp(16),dp(15),dp(16),dp(15));
        c.setBackground(shape(Color.WHITE,18,OUTLINE));
        c.setElevation(dp(1.5f)); content.addView(c,block(12));
        return c;
    }
    private void info(String message){
        TextView t=textView(message,13.5f,0xff625a7a,false);
        t.setPadding(dp(14),dp(12),dp(14),dp(12));
        t.setBackground(shape(LAVENDER,13,0));
        content.addView(t,block(14));
    }
    private void label(String s){ info(s); }
    private TextView action(String title, boolean filled, Runnable handler){
        TextView b=textView(title,14,filled?Color.WHITE:PURPLE,true);
        b.setGravity(Gravity.CENTER); b.setPadding(dp(15),dp(13),dp(15),dp(13));
        b.setBackground(shape(filled?PURPLE:Color.WHITE,13,filled?0:OUTLINE));
        b.setOnClickListener(v->handler.run());
        b.setClickable(true); b.setFocusable(true);return b;
    }
    private void button(String s,Runnable a){
        TextView v=action(s,true,a); content.addView(v,block(12));
    }
    private void actionRow(String left,Runnable onLeft,String right,Runnable onRight){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        TextView a=action(left,false,onLeft),b=action(right,false,onRight);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,-2,1);
        ap.rightMargin=dp(8);row.addView(a,ap);
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(row,block(16));
    }
    private void addTwoButtons(LinearLayout box,String a,Runnable ra,String b,Runnable rb){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        TextView first=action(a,false,ra);TextView second=action(b,false,rb);
        if("Delete".equals(b)||b.contains("Restore")){
            second.setTextColor(DANGER);
            second.setBackground(shape(0xfffff6f9,13,0xfff7dce6));
        }
        LinearLayout.LayoutParams l1=new LinearLayout.LayoutParams(0,-2,1);
        l1.rightMargin=dp(9);
        row.addView(first,l1);row.addView(second,new LinearLayout.LayoutParams(0,-2,1));
        box.addView(row);
    }
    private void emptyState(String emoji,String title,String subtitle){
        LinearLayout p=panel();p.setGravity(Gravity.CENTER);
        TextView e=textView(emoji,30,PURPLE,false);e.setGravity(Gravity.CENTER);
        p.addView(e,block(7));
        TextView h=textView(title,17,DEEP,true);h.setGravity(Gravity.CENTER);
        p.addView(h,block(5));
        TextView d=textView(subtitle,13,MUTED,false);d.setGravity(Gravity.CENTER);
        p.addView(d);
    }
    private void openCard(String icon,String headline,String sub,Runnable open){
        LinearLayout p=panel();
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark=textView(icon,21,PURPLE,false);mark.setGravity(Gravity.CENTER);
        mark.setBackground(shape(LAVENDER,12,0));
        r.addView(mark,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout detail=column();detail.setPadding(dp(12),0,0,0);
        detail.addView(textView(headline,15,DEEP,true),block(4));
        if(sub!=null&&!sub.isEmpty())detail.addView(textView(sub,12.5f,MUTED,false));
        r.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
        r.addView(textView("›",26,PURPLE,true));p.addView(r);
        p.setOnClickListener(v->open.run());
        p.setClickable(true);p.setFocusable(true);
    }
    private void recordCard(String collection, DocumentSnapshot d){
        String headline=str(d,collection.equals("announcements")?"title":"name");
        if(headline.isEmpty())headline="Untitled record";
        String description=collection.equals("announcements")?str(d,"message"):
                collection.equals("facilities")?(str(d,"campus")+"  •  Level "+str(d,"floor")):
                (str(d,"campus")+"  •  "+str(d,"location"));
        LinearLayout card=panel();
        card.addView(textView(headline,16,DEEP,true),block(5));
        TextView subtitle=textView(description,13,MUTED,false);
        subtitle.setMaxLines(3);card.addView(subtitle,block(10));
        String state=collection.equals("beacons")?"Configured only • not live":
                (Boolean.TRUE.equals(d.get("published"))?"Published":"Draft / Not published");
        TextView badge=textView(state,11,PURPLE,true);
        badge.setPadding(dp(10),dp(5),dp(10),dp(5));badge.setBackground(shape(LAVENDER,10,0));
        LinearLayout badgeRow=new LinearLayout(this);badgeRow.addView(badge);
        card.addView(badgeRow,block(12));
        addTwoButtons(card,"Edit",()->editRecord(collection,d),"Delete",()->confirmDelete(d.getReference(),()->records(collection)));
    }

    private void logout(){FirebaseAuth.getInstance().signOut();startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();}
    private void dashboard(){
        screen("Admin Dashboard");
        View cards=getLayoutInflater().inflate(R.layout.admin_dashboard_cards,content,false);
        content.addView(cards);
        cards.findViewById(R.id.adminUsers).setOnClickListener(v->users());
        cards.findViewById(R.id.adminAnnouncements).setOnClickListener(v->records("announcements"));
        cards.findViewById(R.id.adminFacilities).setOnClickListener(v->records("facilities"));
        cards.findViewById(R.id.adminRoutes).setOnClickListener(v->routes());
        cards.findViewById(R.id.adminBeacons).setOnClickListener(v->records("beacons"));
        cards.findViewById(R.id.adminMaps).setOnClickListener(v->maps());
        // Hide the two duplicated student-facing shortcuts from admin dashboard.
        // The parent row is hidden only if it contains exactly these two views.
        View nav=cards.findViewById(R.id.adminNavigation);
        View browser=cards.findViewById(R.id.adminBrowser);
        if(nav!=null&&browser!=null){
            ViewGroup np=nav.getParent() instanceof ViewGroup?(ViewGroup)nav.getParent():null;
            ViewGroup bp=browser.getParent() instanceof ViewGroup?(ViewGroup)browser.getParent():null;
            if(np!=null&&np==bp&&np.getChildCount()==2&&np!=cards){
                np.setVisibility(View.GONE);
            }else{
                nav.setVisibility(View.GONE);browser.setVisibility(View.GONE);
            }
        }
        cards.findViewById(R.id.adminBleTest).setOnClickListener(v->verify(()->startActivity(new Intent(this,BeaconTestActivity.class))));
        cards.findViewById(R.id.adminLogout).setOnClickListener(v->logout());
        section("HELP & SUPPORT");
        openCard("🐞", "Bug Reports", "Review problems sent by signed-in users", this::bugReports);
    }
    private void base(String title,Runnable refresh){
        screen(title);
        actionRow("‹ Dashboard",this::dashboard,"↻ Refresh",refresh);
    }

    private String str(DocumentSnapshot d,String key){Object v=d==null?null:d.get(key);return v==null?"":String.valueOf(v);}
    private void error(Exception e){toast(e==null?"Operation failed":e.getLocalizedMessage());}
    // Manage Users: original card layout + live filtering of loaded profiles
    // and exact server-side search across all users by email or studentId.
    private void users(){
        base("Manage Users",this::users);
        pageIntro("ACCOUNTS", "Registered Users",
                "Find a student and open their profile, emergency contacts and consented BLE history.");
        info("The last detected beacon is not a live or exact location. Users must opt in to tracking first.");
        EditText search = input("Search Gmail or Student ID", "");
        search.setSingleLine(true);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        TextView count = textView("Loading profiles…", 13, PURPLE, true);
        LinearLayout results = column();
        final List<DocumentSnapshot> firstPage = new ArrayList<>();
        final int g = generation;

        TextView find = action("Search all users (full email / student ID)", true,
                () -> searchUserProfiles(search, count, results, g));
        content.addView(find, block(11));
        search.setOnEditorActionListener((v,actionId,event)->{
            searchUserProfiles(search,count,results,g);
            return true;
        });
        content.addView(count,block(12));
        content.addView(results,block(12));

        search.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int c,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int countChanged){
                if(valid(g)) showUserSearchResults(results,count,firstPage,s.toString(),false);
            }
            @Override public void afterTextChanged(android.text.Editable s){}
        });
        db.collection("users").limit(100).get(Source.SERVER)
                .addOnCompleteListener(this,t->{
                    if(!valid(g))return;
                    if(!t.isSuccessful()){
                        count.setText(AppLanguage.t(this, "Could not load profiles. Check admin Firestore permissions."));
                        error(t.getException());return;
                    }
                    firstPage.clear();
                    firstPage.addAll(t.getResult().getDocuments());
                    showUserSearchResults(results,count,firstPage,text(search),false);
                });
    }

    private void searchUserProfiles(EditText search, TextView count,
                                    LinearLayout results, int g){
        if(!valid(g) || !authorized)return;
        String term=text(search);
        if(term.isEmpty()){
            toast("Enter a full Gmail or Student ID to search all profiles.");return;
        }
        final String field=term.contains("@") ? "email" : "studentId";
        count.setText(AppLanguage.t(this, "Searching Firestore…"));
        db.collection("users").whereEqualTo(field,term).limit(30).get(Source.SERVER)
                .addOnCompleteListener(this,t->{
                    if(!valid(g) || !term.equals(text(search)))return;
                    if(!t.isSuccessful()){
                        count.setText(AppLanguage.t(this, "Search failed. Check Firestore permissions and connection."));
                        error(t.getException());return;
                    }
                    List<DocumentSnapshot> docs=t.getResult().getDocuments();
                    if(docs.isEmpty() && field.equals("studentId") && term.matches("[0-9]{1,18}")){
                        // Some older profiles may store Student ID as a number.
                        long numericId;
                        try {numericId=Long.parseLong(term);}catch(NumberFormatException e){
                            showUserSearchResults(results,count,docs,term,true);return;
                        }
                        db.collection("users").whereEqualTo("studentId",numericId)
                                .limit(30).get(Source.SERVER).addOnCompleteListener(this,numTask->{
                                    if(!valid(g)||!term.equals(text(search)))return;
                                    if(!numTask.isSuccessful()){
                                        count.setText(AppLanguage.t(this, "Search failed: "+numTask.getException().getMessage()));return;
                                    }
                                    showUserSearchResults(results,count,numTask.getResult().getDocuments(),term,true);
                                });
                    } else {
                        showUserSearchResults(results,count,docs,term,true);
                    }
                });
    }

    private void showUserSearchResults(LinearLayout results, TextView count,
                                       List<DocumentSnapshot> profiles,
                                       String keyword, boolean exactServerSearch){
        results.removeAllViews();
        String q=keyword.trim().toLowerCase(Locale.ROOT);
        int matches=0;
        for(DocumentSnapshot d:profiles){
            String name=str(d,"fullName");
            if (name.isEmpty()) name=str(d,"username");
            String email=str(d,"email");
            String studentId=str(d,"studentId");
            if(!exactServerSearch && !q.isEmpty() &&
                    !email.toLowerCase(Locale.ROOT).contains(q) &&
                    !studentId.toLowerCase(Locale.ROOT).contains(q) &&
                    !name.toLowerCase(Locale.ROOT).contains(q))continue;
            matches++;
            LinearLayout card=column();
            card.setPadding(dp(17),dp(16),dp(17),dp(16));
            card.setBackground(shape(Color.WHITE,18,OUTLINE));
            card.setElevation(dp(1.5f));
            results.addView(card,block(12));
            card.addView(textView(name.isEmpty()?"Unnamed student":name,17,DEEP,true),block(5));
            card.addView(textView(email.isEmpty()?"No Gmail saved":email,13,MUTED,false),block(7));
            if(!studentId.isEmpty())
                card.addView(textView("Student ID  •  "+studentId,13,DEEP,false),block(6));
            TextView uid=textView("UID  •  "+d.getId(),11,MUTED,false);
            uid.setTextIsSelectable(true);card.addView(uid,block(9));
            card.addView(textView("View profile, emergency contact & BLE history  ›",13,PURPLE,true));
            card.setClickable(true);card.setFocusable(true);
            card.setOnClickListener(v->verify(()->{
                Intent intent=new Intent(this,AdminUserHistoryActivity.class);
                // Current registered user documents are keyed by Firebase Auth UID.
                intent.putExtra(AdminUserHistoryActivity.EXTRA_UID,d.getId());
                startActivity(intent);
            }));
        }
        if(exactServerSearch){
            count.setText(AppLanguage.t(this, matches+" exact database match"+(matches==1?"":"es")
                    +" · email queries are case-sensitive"));
        } else {
            count.setText(AppLanguage.t(this, matches+" profile"+(matches==1?"":"s")
                    +" shown · filtering first 100 loaded profiles"));
        }
        if(matches==0){
            TextView empty=textView(exactServerSearch?
                            "No matching account. Check the complete Gmail or Student ID.":
                            "No matching loaded profile. Try Search all users with a complete Gmail or Student ID.",
                    13,MUTED,false);
            empty.setPadding(dp(12),dp(15),dp(12),dp(15));
            results.addView(empty,block(12));
        }
    }

    private String[] fields(String c){if(c.equals("announcements"))return new String[]{"title","message","published"};if(c.equals("facilities"))return new String[]{"name","campus","floor","description","hours","status","published"};return new String[]{"name","mac","campus","floor","location","threshold","enabled"};}
    private String title(String c){return c.equals("announcements")?"Announcements":c.equals("facilities")?"Manage Facilities":"Manage Beacons";}
    private void records(String c){
        base(title(c),()->records(c));
        String heading=c.equals("announcements")?"Campus announcements":
                c.equals("facilities")?"Facilities directory":"Beacon registry";
        String description=c.equals("announcements")?"Publish updates and information for students and visitors.":
                c.equals("facilities")?"Maintain the names, floors and details of campus facilities.":
                "Store beacon configuration records. Live scanning still uses Java scanner settings.";
        pageIntro("CAMPUS DATA",heading,description);
        if(c.equals("beacons")){
            info("Configuration records only. Editing a record here does not change the physical beacon or the active BLE positioning code.");
            openCard("⌁","Open BLE Test","Check real BLE signals on a device",()->verify(()->startActivity(new Intent(this,BeaconTestActivity.class))));
        }
        button("＋  Add new "+(c.equals("announcements")?"announcement":c.equals("facilities")?"facility":"beacon record"),()->editRecord(c,null));
        section("ALL RECORDS");int g=generation;
        db.collection(c).limit(100).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(!valid(g))return;
            if(!t.isSuccessful()){error(t.getException());return;}
            if(t.getResult().isEmpty()){
                emptyState("✦","No records yet","Select Add new to create your first record.");return;
            }
            for(DocumentSnapshot d:t.getResult())recordCard(c,d);
        });
    }

    private void confirmDelete(DocumentReference ref,Runnable done){new AlertDialog.Builder(this).setTitle(AppLanguage.t(this, "Delete record?")).setMessage(AppLanguage.t(this, ref.getId())).setNegativeButton(AppLanguage.t(this, "Cancel"),null).setPositiveButton(AppLanguage.t(this, "Delete"),(a,b)->ref.delete().addOnSuccessListener(this,v->done.run()).addOnFailureListener(this,this::error)).show();}
    private EditText input(String hint,String value){
        TextView label=textView(hint.replaceAll("([A-Z])"," $1").trim(),13,DEEP,true);
        label.setPadding(dp(2),dp(4),0,dp(7));content.addView(label);
        EditText e=new EditText(this);
        e.setText(value);e.setHint(AppLanguage.t(this, hint));e.setTextSize(15);
        e.setTextColor(DEEP);e.setHintTextColor(MUTED);
        e.setPadding(dp(14),dp(13),dp(14),dp(13));
        e.setBackground(shape(Color.WHITE,13,OUTLINE));
        if("description".equals(hint)||"message".equals(hint)){
            e.setSingleLine(false);e.setMinLines(3);
        }else e.setSingleLine(true);
        content.addView(e,block(13));
        return e;
    }

    private String text(EditText e){return e.getText().toString().trim();}
    private void editRecord(String c,DocumentSnapshot d){screen(d==null?"Add record":"Edit record");button("Cancel",()->records(c));String[] keys=fields(c);Map<String,EditText> edits=new LinkedHashMap<>();
        for(String k:keys){String v=str(d,k);if(d==null&&(k.equals("enabled")||k.equals("published")))v="true";if(d==null&&k.equals("threshold"))v="-60";edits.put(k,input(k,v));}
        button("Save",()->{Map<String,Object> data=new HashMap<>();try{for(String k:keys){String v=text(edits.get(k));if(k.equals("floor")){int f=Integer.parseInt(v);if(f<1||f>100)throw new IllegalArgumentException("Invalid floor");data.put(k,f);}else if(k.equals("threshold")){int r=Integer.parseInt(v);if(r>0||r< -127)throw new IllegalArgumentException("RSSI threshold must be -127 to 0");data.put(k,r);}else if(k.equals("published")||k.equals("enabled")){if(!v.equalsIgnoreCase("true")&&!v.equalsIgnoreCase("false"))throw new IllegalArgumentException("Enter true or false");data.put(k,Boolean.parseBoolean(v));}else if(k.equals("mac")){v=v.toUpperCase(Locale.ROOT);if(!v.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}"))throw new IllegalArgumentException("Enter a valid MAC address");data.put(k,v);}else{if((k.equals("name")||k.equals("title")||k.equals("message")||k.equals("campus")||k.equals("location"))&&v.isEmpty())throw new IllegalArgumentException(k+" is required");if(k.equals("campus")&&!v.equals("Stampin")&&!v.equals("Tropic City"))throw new IllegalArgumentException("Campus must be Stampin or Tropic City");data.put(k,v);}}}catch(Exception e){toast(e.getMessage());return;}
            data.put("updatedAt",FieldValue.serverTimestamp());DocumentReference ref=d==null?db.collection(c).document():d.getReference();ref.set(data,SetOptions.merge()).addOnSuccessListener(this,v->{toast("Saved");records(c);}).addOnFailureListener(this,this::error);});}
    /** Admin-only inbox for the Help & Support in-app Report a Bug form. */
    private void bugReports() {
        base("Bug Reports", this::bugReports);
        pageIntro("USER FEEDBACK", "Reported app issues",
                "Review reported problems. User emails are shown only to authorized admins.");
        info("Open reports to investigate. Do not share student emails or report details publicly.");
        section("RECENT REPORTS");
        int g = generation;
        db.collection("bugReports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .get(Source.SERVER)
                .addOnCompleteListener(this, task -> {
                    if (!valid(g)) return;
                    if (!task.isSuccessful()) { error(task.getException()); return; }
                    if (task.getResult().isEmpty()) {
                        emptyState("✓", "No bug reports", "Reports submitted through Help & Support appear here.");
                        return;
                    }
                    for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                        LinearLayout card = panel();
                        card.addView(textView(str(doc, "category"), 16, DEEP, true), block(5));
                        card.addView(textView("From: " + str(doc, "email") +
                                "  •  " + str(doc, "status"), 12, MUTED, false), block(9));
                        TextView body = textView(str(doc, "details"), 14, DEEP, false);
                        body.setLineSpacing(dp(3), 1f);
                        card.addView(body, block(10));
                        com.google.firebase.Timestamp stamp = doc.getTimestamp("createdAt");
                        if (stamp != null) {
                            card.addView(textView(new java.text.SimpleDateFormat(
                                    "dd MMM yyyy HH:mm", Locale.getDefault())
                                    .format(stamp.toDate()), 11, MUTED, false), block(9));
                        }
                        if (!"resolved".equals(str(doc, "status"))) {
                            TextView done = action("Mark as resolved", false, () ->
                                    doc.getReference().update("status", "resolved")
                                            .addOnSuccessListener(this, ignored -> bugReports())
                                            .addOnFailureListener(this, this::error));
                            card.addView(done);
                        }
                    }
                });
    }

    private void routes(){
        base("Manage Routes",this::routes);
        pageIntro("WAYPOINTS","Navigation routes","Review saved routes and carefully edit coordinates. Keep calibrated waypoint order and names unchanged.");
        info("Changes to saved coordinates can affect live navigation. Back up the existing route and test on campus before deployment.");
        // Upload the nine verified Stampin Level 3 Lift routes without
        // overwriting any existing Firestore document or routePoints.
        button("Upload Level 3 Lift routes (9) to Firestore", () -> {
            if (!authorized) { toast("Admin verification required"); return; }
            FirestoreSync.publishLevel3(this, this::routes);
        });
        // One-time Level 4 Firestore importer. The publisher checks the
        // current user's admin role and refuses to overwrite existing paths.
        button("Upload Level 4 Lift routes (10) to Firestore", () -> {
            if (!authorized) { toast("Admin verification required"); return; }
            FirestoreSync.publishLevel4(this, this::routes);
        });
        // Apply only the confirmed Office B3 -> UP -> RIGHT route to Firestore.
        // This does NOT touch the other nine Level 4 routes.
        button("Update Office route in Firestore (only Office)", () -> {
            if (!authorized) { toast("Admin verification required"); return; }
            FirestoreSync.updateLevel4Office(this, this::routes);
        });
        EditText id=input("Route document ID","android_lab_to_lift");
        button("Open route by ID",()->{
            String s=text(id);if(s.isEmpty()||s.contains("/")){toast("Invalid ID");return;}points(s);
        });
        section("SAVED ROUTES");int g=generation;
        db.collection("routes").limit(100).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(!valid(g))return;if(!t.isSuccessful()){error(t.getException());return;}
            if(t.getResult().isEmpty())emptyState("⌁","No saved routes","Enter a valid document ID above, or add routes in Firestore.");
            for(DocumentSnapshot d:t.getResult())openCard("↗",d.getId(),"View and edit ordered waypoints",()->points(d.getId()));
        });
    }
    private void points(String id){
        screen("Route: "+id);
        actionRow("‹ Routes",this::routes,"↻ Refresh",()->points(id));
        pageIntro("ROUTE EDITOR",id,"Waypoint coordinates are normalized between 0 and 1. Field-test any edits before using live navigation.");
        int g=generation;
        db.collection("routes").document(id).collection("routePoints").orderBy("order").limit(200).get(Source.SERVER).addOnCompleteListener(this,t->{
            if(!valid(g))return;if(!t.isSuccessful()){error(t.getException());return;}
            if(t.getResult().isEmpty())emptyState("◎","No waypoints","Check the route document ID or add its routePoints in Firestore.");
            for(DocumentSnapshot d:t.getResult()){
                String headline="Point "+str(d,"order")+"  •  "+str(d,"name");
                String detail="x: "+str(d,"x")+"     y: "+str(d,"y");
                openCard("•",headline,detail,()->point(id,d));
            }
        });
    }

    private void point(String id,DocumentSnapshot d){screen("Edit waypoint");button("Cancel",()->points(id));label(str(d,"order")+" • "+str(d,"name"));EditText x=input("x (0–1)",str(d,"x")), y=input("y (0–1)",str(d,"y"));button("Save coordinate",()->{double a,b;try{a=Double.parseDouble(text(x));b=Double.parseDouble(text(y));if(!(a>=0&&a<=1&&b>=0&&b<=1))throw new Exception();}catch(Exception e){toast("Both coordinates must be between 0 and 1");return;}new AlertDialog.Builder(this).setTitle(AppLanguage.t(this, "Update live route point?")).setMessage(AppLanguage.t(this, "This can affect existing navigation. Field-test afterwards.")).setNegativeButton(AppLanguage.t(this, "Cancel"),null).setPositiveButton(AppLanguage.t(this, "Save"),(v,w)->d.getReference().update("x",a,"y",b).addOnSuccessListener(this,r->points(id)).addOnFailureListener(this,this::error)).show();});}
    private void maps(){
        base("Manage Campus Maps",this::maps);
        pageIntro("FLOORPLANS","Campus map library","Upload public browsing maps without overwriting the bundled navigation floorplans.");
        info("PNG or JPG • Maximum 700 KB • Up to 2400 × 2400 pixels. Uploaded maps are used for browsing only.");
        section("STAMPIN CAMPUS");
        for(String k:new String[]{"stampin_l1","stampin_l2","stampin_l3","stampin_l4"})mapCard(k);
        section("TROPIC CITY");mapCard("tropic_l6");
    }
    private void mapCard(String key){
        String floor=key.substring(key.lastIndexOf('_')+1).toUpperCase(Locale.ROOT);
        String campus=key.startsWith("stampin")?"Stampin":"Tropic City";
        LinearLayout p=panel();
        p.addView(textView(campus+" • "+floor,16,DEEP,true),block(5));
        p.addView(textView("Browsing map ID: "+key,12,MUTED,false),block(12));
        addTwoButtons(p,"↑ Upload",()->{
            mapKey=key;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,PICK_MAP);
        },"↶ Restore",()->confirmDelete(db.collection("campusMaps").document(key),this::maps));
    }

    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=PICK_MAP||result!=Activity.RESULT_OK||data==null||data.getData()==null||mapKey==null)return;final Uri uri=data.getData();final String key=mapKey;verify(()->upload(uri,key));}
    private void upload(Uri uri,String key){try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
        if(in==null)throw new IOException("Cannot open image");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>700000)throw new IOException("Image exceeds 700 KB");}byte[] bytes=out.toByteArray();BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(o.outWidth<1||o.outHeight<1||o.outWidth>2400||o.outHeight>2400||!("image/png".equals(o.outMimeType)||"image/jpeg".equals(o.outMimeType)))throw new IOException("Choose PNG/JPG up to 2400 pixels each side");Map<String,Object> m=new HashMap<>();m.put("image",Blob.fromBytes(bytes));m.put("updatedAt",FieldValue.serverTimestamp());db.collection("campusMaps").document(key).set(m).addOnSuccessListener(this,v->{toast("Public map saved");maps();}).addOnFailureListener(this,this::error);
    }catch(Exception e){error(e);}}
}
