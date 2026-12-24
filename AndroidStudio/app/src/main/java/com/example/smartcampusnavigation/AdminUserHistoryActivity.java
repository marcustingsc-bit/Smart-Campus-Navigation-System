package com.example.smartcampusnavigation;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;

import java.text.DateFormat;

/**
 * Read-only admin view for the user's profile and emergency contact,
 * plus BLE movement history only if the user opted in to tracking.
 * IMPORTANT: Firestore security rules must enforce administrator access to users/.
 */
public final class AdminUserHistoryActivity extends LanguageActivity {
    public static final String EXTRA_UID = "trackingUserUid";
    private static final int PURPLE = 0xff6d4bd2;
    private static final int INK = 0xff241c45;
    private static final int MUTED = 0xff78728b;
    private static final int OUTLINE = 0xffe8e2f2;
    private static final int BG = 0xfff8f6ff;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private LinearLayout root;
    private String targetUid;
    private String confirmedAdminUid;
    private LinearLayout details;
    private LinearLayout emergency;
    private LinearLayout events;

    @Override protected void onCreate(Bundle savedState){
        super.onCreate(savedState);
        targetUid=getIntent().getStringExtra(EXTRA_UID);
        renderShell();
        if(targetUid==null || !targetUid.matches("[A-Za-z0-9_-]{5,128}")){
            message(details,"Missing or invalid user UID.",true);return;
        }
        verifyAdministrator();
    }

    private void renderShell(){
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(25),dp(18),dp(30));
        scroll.addView(root);
        setContentView(scroll);

        TextView back=text("‹  Manage Users",14,PURPLE,true);
        back.setPadding(dp(8),dp(12),dp(8),dp(15));
        back.setOnClickListener(v->finish());
        root.addView(back,margin(10));
        root.addView(text("Student Profile & Safety",24,INK,true),margin(9));
        message(root,"Authorized administrators only. Use emergency contacts only for genuine student assistance. BLE checkpoints are not a live or exact position.",false);
        details=box(root);
        message(details,"Verifying administrator permission…",false);
        emergency=box(root);
        events=box(root);
    }

    private void verifyAdministrator(){
        FirebaseUser admin=FirebaseAuth.getInstance().getCurrentUser();
        if(admin==null){message(details,"Please sign in as an administrator.",true);return;}
        confirmedAdminUid=admin.getUid();
        db.collection("admins").document(confirmedAdminUid).get(Source.SERVER)
                .addOnSuccessListener(this,doc->{
                    if(!stillAuthorizedSession())return;
                    if(!doc.exists() || !"admin".equals(doc.getString("role"))){
                        details.removeAllViews();message(details,"Access denied: admin role is required.",true);return;
                    }
                    loadProfile();
                })
                .addOnFailureListener(this,e->{
                    details.removeAllViews();message(details,"Admin verification failed: "+e.getMessage(),true);
                });
    }

    private boolean stillAuthorizedSession(){
        FirebaseUser current=FirebaseAuth.getInstance().getCurrentUser();
        return !isFinishing() && !isDestroyed() && current!=null
                && current.getUid().equals(confirmedAdminUid);
    }

    private void loadProfile(){
        db.collection("users").document(targetUid).get(Source.SERVER)
                .addOnSuccessListener(this,profile->{
                    if(!stillAuthorizedSession())return;
                    details.removeAllViews();
                    emergency.removeAllViews();
                    if(!profile.exists()){
                        message(details,"User profile not found.",true);
                        message(emergency,"No emergency contact has been saved.",false);
                        events.removeAllViews();
                        return;
                    }
                    section(details,"STUDENT PROFILE");
                    String name=value(profile,"fullName");
                    if(name.isEmpty()) name=value(profile,"username");
                    message(details,name.isEmpty()?"Unnamed student":name,true);
                    labeled(details,"Student ID",value(profile,"studentId"));
                    labeled(details,"Email",value(profile,"email"));
                    labeled(details,"Date of Birth",value(profile,"dateOfBirth"));
                    labeled(details,"Gender",value(profile,"gender"));
                    section(details,"HOME ADDRESS");
                    labeled(details,"Address",value(profile,"address"));
                    labeled(details,"Postcode",value(profile,"postcode"));
                    labeled(details,"City",value(profile,"city"));
                    labeled(details,"State",value(profile,"state"));
                    labeled(details,"Country",value(profile,"country"));
                    // No password, authentication secrets or non-profile data shown.
                    displayEmergencyContact(profile);
                    loadLatest();
                })
                .addOnFailureListener(this,e->{
                    details.removeAllViews();
                    message(details,"Could not load user profile: "+e.getMessage(),true);
                });
    }

    private void labeled(LinearLayout into, String label, String value) {
        message(into,label+": "+(value.isEmpty()?"Not provided":value),false);
    }

    private void displayEmergencyContact(DocumentSnapshot profile) {
        emergency.removeAllViews();
        section(emergency,"EMERGENCY CONTACT");
        message(emergency,"Available to authorized administrators for genuine student safety needs.",false);
        TextView reveal=text("View Emergency Contact  ›",16,PURPLE,true);
        reveal.setPadding(dp(10),dp(15),dp(10),dp(15));
        reveal.setOnClickListener(v -> {
            if(!stillAuthorizedSession()) return;
            // A fresh server read also checks that the role was not revoked
            // after the profile page was opened.
            db.collection("admins").document(confirmedAdminUid).get(Source.SERVER)
                    .addOnCompleteListener(this, task -> {
                        if (!stillAuthorizedSession()) return;
                        if (!task.isSuccessful() || task.getResult() == null ||
                                !task.getResult().exists() ||
                                !"admin".equals(task.getResult().getString("role"))) {
                            Toast.makeText(this,AppLanguage.t(this, "Administrator access could not be verified."),
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        new AlertDialog.Builder(this)
                                .setTitle(AppLanguage.t(this, "Access emergency contact?"))
                                .setMessage(AppLanguage.t(this, "View this student's emergency contact only when needed for campus safety or to assist the student. Keep these details confidential."))
                                .setNegativeButton(AppLanguage.t(this, "CANCEL"),null)
                                .setPositiveButton(AppLanguage.t(this, "VIEW CONTACT"),(dialog,which)->{
                                    if(stillAuthorizedSession()) revealEmergencyContact(profile);
                                }).show();
                    });
        });
        emergency.addView(reveal,margin(6));
    }

    private void revealEmergencyContact(DocumentSnapshot profile) {
        emergency.removeAllViews();
        section(emergency,"EMERGENCY CONTACT · PRIVATE");
        String name=value(profile,"emergencyContactName");
        String relation=value(profile,"emergencyContactRelationship");
        String phone=value(profile,"emergencyContactPhone");
        labeled(emergency,"Contact Name",name);
        labeled(emergency,"Relationship",relation);
        TextView number=text("Phone Number: "+(phone.isEmpty()?"Not provided":phone),16,INK,true);
        number.setTextIsSelectable(true);
        emergency.addView(number,margin(10));
        if(name.isEmpty() || relation.isEmpty() || phone.isEmpty()) {
            message(emergency,"⚠ Contact information is incomplete. Verify it before relying on it.",true);
        }
        message(emergency,"Confidential: do not disclose or use outside a legitimate safety need.",false);

        // ACTION_DIAL does not require CALL_PHONE permission and does NOT
        // automatically place a call. The administrator confirms the call.
        String dialable=phone.replaceAll("[^0-9+]", "");
        if(dialable.matches("\\+?[0-9]{7,18}")) {
            TextView dial=text("☎  Open Phone Dialer",16,Color.WHITE,true);
            dial.setGravity(Gravity.CENTER);
            dial.setPadding(dp(14),dp(14),dp(14),dp(14));
            GradientDrawable bg=new GradientDrawable();
            bg.setColor(PURPLE);
            bg.setCornerRadius(dp(12));
            dial.setBackground(bg);
            dial.setOnClickListener(v->{
                if(!stillAuthorizedSession())return;
                try {
                    Intent i=new Intent(Intent.ACTION_DIAL,
                            Uri.fromParts("tel",dialable,null));
                    startActivity(i);
                } catch(ActivityNotFoundException ex) {
                    Toast.makeText(this,AppLanguage.t(this, "No phone dialer is installed on this device."),
                            Toast.LENGTH_LONG).show();
                }
            });
            emergency.addView(dial,margin(8));
        }
    }

    private void loadLatest(){
        db.collection("beaconTracking").document(targetUid).get(Source.SERVER)
                .addOnSuccessListener(this,snapshot->{
                    if(!stillAuthorizedSession())return;
                    if(!snapshot.exists()){
                        message(details,"No tracking history uploaded for this user.",false);
                        events.removeAllViews();
                        message(events,"No BLE events to display. The user may not have opted in or may have deleted their history.",false);
                        return;
                    }
                    section(details,"Last Known Location");
                    String place=value(snapshot,"lastPlace");
                    String beacon=value(snapshot,"lastBeaconId");
                    String campus=value(snapshot,"lastCampus");
                    Object floor=snapshot.get("lastFloor");
                    if(beacon.isEmpty()){
                        message(details,"No beacon checkpoint has been confirmed yet.",false);
                    } else {
                        message(details,beacon+" — "+place,true);
                        message(details,campus+" · Level "+(floor==null?"?":floor),false);
                        message(details,"Detected by phone: "+format(snapshot.getTimestamp("lastClientDetectedAt")),false);
                        message(details,"Uploaded to server: "+format(snapshot.getTimestamp("lastUploadedAt")),false);
                    }
                    // This is the last recorded preference, not proof a scan is currently running.
                    message(details,"Last tracking setting: "+
                            (Boolean.TRUE.equals(snapshot.getBoolean("trackingEnabled"))?"ON (unverified)":"OFF / unknown"),false);
                    loadEvents();
                })
                .addOnFailureListener(this,e->{
                    message(details,"Location history unavailable: "+e.getMessage(),true);
                    events.removeAllViews();
                });
    }

    private void loadEvents(){
        events.removeAllViews();
        section(events,"Movement History");
        message(events,"Latest 100 confirmed BLE detections; device clocks may be inaccurate.",false);
        db.collection("beaconTracking").document(targetUid).collection("events")
                .orderBy("detectedAtClient",Query.Direction.DESCENDING)
                .limit(100).get(Source.SERVER)
                .addOnSuccessListener(this,docs->{
                    if(!stillAuthorizedSession())return;
                    if(docs.isEmpty())message(events,"No movement events have been uploaded.",false);
                    for(DocumentSnapshot d:docs.getDocuments()){
                        LinearLayout eventBox=box(events);
                        message(eventBox,value(d,"beaconId")+" · "+value(d,"place"),true);
                        Object floor=d.get("floor");
                        message(eventBox,value(d,"campus")+" · Level "+(floor==null?"?":floor),false);
                        message(eventBox,"Phone detected: "+format(d.getTimestamp("detectedAtClient")),false);
                        message(eventBox,"Server received: "+format(d.getTimestamp("uploadedAt")),false);
                        Object rssi=d.get("rssiDbm");
                        if(rssi!=null)message(eventBox,"Signal (RSSI): "+rssi+" dBm",false);
                    }
                })
                .addOnFailureListener(this,e->message(events,
                        "Unable to read event history: "+e.getMessage(),true));
    }

    private String value(DocumentSnapshot d,String field){
        Object v=d.get(field);return v==null?"":String.valueOf(v);
    }
    private String format(Timestamp ts){
        return ts==null?"Unknown":DateFormat.getDateTimeInstance().format(ts.toDate());
    }
    private void section(LinearLayout container,String s){
        message(container,s,true);
    }
    private LinearLayout box(LinearLayout parent){
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16),dp(14),dp(16),dp(14));
        GradientDrawable background=new GradientDrawable();
        background.setColor(Color.WHITE);background.setCornerRadius(dp(16));
        background.setStroke(dp(1),OUTLINE);
        col.setBackground(background);parent.addView(col,margin(13));return col;
    }
    private void message(LinearLayout parent,String label,boolean emphasis){
        TextView v=text(label,emphasis?16:13,emphasis?INK:MUTED,emphasis);
        v.setGravity(Gravity.START);parent.addView(v,margin(6));
    }
    private TextView text(String label,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(AppLanguage.t(this, label));v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(null,Typeface.BOLD);return v;
    }
    private LinearLayout.LayoutParams margin(int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(bottom);return p;
    }
    private int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+0.5f);}
}
