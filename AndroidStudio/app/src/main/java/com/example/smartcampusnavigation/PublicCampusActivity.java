package com.example.smartcampusnavigation;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import com.google.firebase.firestore.Blob;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import android.text.InputType;
import androidx.appcompat.app.AlertDialog;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.auth.FirebaseUser;
import java.util.Map;
import java.util.HashMap;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.google.firebase.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Published campus information; no additional XML or new Activity required. */
public class PublicCampusActivity extends LanguageActivity {
    private static final int DEEP=0xff241D43, PURPLE=0xff704ACF, MUTED=0xff77748A;
    private static final String PREFS="scns_notification_read_v1";
    private LinearLayout content, cards;
    private final List<DocumentSnapshot> notifications=new ArrayList<>();
    private boolean facilities, helpMode;
    private int generation;
    private static final int BUG_PHOTO_PICKER = 4822;
    private static final int MAX_BUG_PHOTO_BYTES = 240000;
    private byte[] bugPhotoBytes;
    private ImageView bugPhotoPreview;
    private TextView bugPhotoState;
    private AlertDialog bugPhotoDialog;
    private boolean bugPhotoProcessing;
    private int bugPhotoGeneration;

    private String bugLabel(String en, String zh, String ms) {
        String language = AppLanguage.get(this);
        return AppLanguage.ZH.equals(language) ? zh : AppLanguage.MS.equals(language) ? ms : en;
    }


    public static void open(Activity from, String type) {
        from.startActivity(new Intent(from, PublicCampusActivity.class).putExtra("type", type));
    }

    private static String currentReadKey() {
        com.google.firebase.auth.FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        return user==null ? "guest" : user.getUid();
    }
    public static Set<String> readAnnouncementIds(Context c) {
        Set<String> saved=c.getSharedPreferences(PREFS,MODE_PRIVATE)
                .getStringSet(currentReadKey(),java.util.Collections.emptySet());
        return new HashSet<>(saved); // Never mutate a SharedPreferences-owned StringSet.
    }
    private void markRead(String id) {
        Set<String> updated=readAnnouncementIds(this);
        if (updated.add(id)) getSharedPreferences(PREFS,MODE_PRIVATE).edit()
                .putStringSet(currentReadKey(),updated).apply();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        facilities="facilities".equals(getIntent().getStringExtra("type"));
        helpMode="help".equals(getIntent().getStringExtra("type")) || "report_bug".equals(getIntent().getStringExtra("type"));
        String screenType = getIntent().getStringExtra("type");
        if ("help".equals(screenType) || "report_bug".equals(screenType)) {
            buildHelpCenter();
            if ("report_bug".equals(screenType)) {
                // Open the shared report form after Help & Support has been laid out.
                getWindow().getDecorView().post(this::openBugReport);
            }
        } else if (facilities) {
            setContentView(R.layout.activity_admin);
            TextView t=findViewById(R.id.adminTitle);
            if (t!=null) t.setText(AppLanguage.t(this, "Campus Facilities"));
            content=findViewById(R.id.adminContent);
            loadFacilities();
        } else buildInbox();
    }

    private int dp(float x) {return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius) {
        GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;
    }
    private TextView text(String s,int sp,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(helpMode ? HelpI18n.t(this, s) : AppLanguage.t(this, s));t.setTextSize(sp);t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private LinearLayout.LayoutParams space(int bottom) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(bottom);return p;
    }
    private String field(DocumentSnapshot d,String name) {
        Object value=d.get(name); return value==null?"":String.valueOf(value).trim();
    }
    private String clean(String raw) {
        return raw.replace("**", "").replace("__", "").trim();
    }

    private void buildInbox() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(0xffF8F7FC);
        WindowInsetsControllerCompat c=WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
        if(c!=null){c.setAppearanceLightStatusBars(true);c.setAppearanceLightNavigationBars(true);}
        LinearLayout outer=new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(0xffF8F7FC);
        ViewCompat.setOnApplyWindowInsetsListener(outer,(v,insets)->{
            Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0,i.top,0,i.bottom);return insets;
        });
        setContentView(outer);

        LinearLayout head=new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(18),dp(13),dp(18),dp(13));
        head.setBackgroundColor(Color.WHITE);
        outer.addView(head,new LinearLayout.LayoutParams(-1,dp(65)));
        TextView back=text("‹",36,DEEP,false);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription(AppLanguage.t(this, "Back"));
        head.addView(back,new LinearLayout.LayoutParams(dp(52),-1));
        back.setOnClickListener(v->finish());
        TextView title=text("Announcements",23,DEEP,true);
        title.setGravity(Gravity.CENTER);
        head.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        TextView refresh=text("↻",27,PURPLE,true);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription(AppLanguage.t(this, "Refresh announcements"));
        head.addView(refresh,new LinearLayout.LayoutParams(dp(52),-1));
        refresh.setOnClickListener(v->loadNotifications());

        ScrollView scroller=new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setClipToPadding(false);
        outer.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout main=new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(20),dp(20),dp(20),dp(24));
        scroller.addView(main);

        TextView section=text("Campus Announcements",20,DEEP,true);
        main.addView(section,space(7));
        TextView description=text("Updates from TAHOTECH • Smart Campus Navigation",12,MUTED,false);
        main.addView(description,space(22));

        cards=new LinearLayout(this);cards.setOrientation(LinearLayout.VERTICAL);
        main.addView(cards,space(0));
        loadNotifications();
    }

    private void loadNotifications() {
        if(cards==null)return;
        final int token=++generation;
        cards.removeAllViews();cards.addView(text("Loading notifications…",15,MUTED,false));
        FirebaseFirestore.getInstance().collection("announcements")
                .whereEqualTo("published",true).limit(100).get(Source.DEFAULT)
                .addOnCompleteListener(this,task->{
                    if(token!=generation||isFinishing()||isDestroyed())return;
                    if(!task.isSuccessful()){
                        cards.removeAllViews(); cards.addView(text("Unable to load. Check your internet connection and tap refresh.",14,MUTED,false));
                        return;
                    }
                    notifications.clear();notifications.addAll(task.getResult().getDocuments());
                    notifications.sort((a,b)->Long.compare(time(b),time(a)));
                    renderCards();
                });
    }
    private long time(DocumentSnapshot d) {
        Timestamp stamp=d.getTimestamp("updatedAt");
        if(stamp==null)stamp=d.getTimestamp("createdAt");
        return stamp==null?0:stamp.toDate().getTime();
    }
    private void renderCards() {
        if(cards==null)return;
        cards.removeAllViews();
        Set<String> read=readAnnouncementIds(this);
        int count=0;
        for(DocumentSnapshot doc:notifications) {
            count++;addCard(doc,read.contains(doc.getId()));
        }
        if(count==0) {
            TextView empty=text("No announcements have been published yet.",16,MUTED,false);
            empty.setGravity(Gravity.CENTER);empty.setPadding(dp(8),dp(60),dp(8),dp(30));
            cards.addView(empty);
        }
    }
    private void addCard(DocumentSnapshot d,boolean read) {
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18),dp(17),dp(18),dp(16));
        card.setBackground(bg(Color.WHITE,18));
        card.setElevation(dp(2));
        cards.addView(card,space(14));

        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP|Gravity.CENTER_VERTICAL);
        card.addView(row,space(10));
        TextView dot=text("●",17,read?0xffDDD9E6:0xffF28920,true);
        row.addView(dot,new LinearLayout.LayoutParams(dp(26),-2));
        String rawTitle=clean(field(d,"title"));
        TextView title=text(rawTitle.isEmpty()?"Campus update":rawTitle,16,DEEP,true);
        row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView date=text(time(d)==0?"New":new SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(new Date(time(d))),11,MUTED,false);
        date.setPadding(dp(6),dp(3),0,0);
        row.addView(date);

        String rawMessage=clean(field(d,"message"));
        TextView preview=text(rawMessage.length()>150?rawMessage.substring(0,150)+"…":rawMessage,14,MUTED,false);
        preview.setMaxLines(3);
        card.addView(preview,space(8));
        TextView full=text(rawMessage,15,DEEP,false);
        full.setLineSpacing(dp(5),1f);
        full.setVisibility(View.GONE);
        card.addView(full,space(7));
        TextView hint=text("Tap to read  ›",12,PURPLE,true);
        card.addView(hint);
        card.setOnClickListener(v->{
            boolean opened=full.getVisibility()!=View.VISIBLE;
            full.setVisibility(opened?View.VISIBLE:View.GONE);
            preview.setVisibility(opened?View.GONE:View.VISIBLE);
            hint.setText(AppLanguage.t(this, opened?"Show less  ⌃":"Tap to read  ›"));
            if(opened){markRead(d.getId());dot.setTextColor(0xffDDD9E6);}
        });
    }

    // Keep the existing Facilities tab and map links unchanged.
    private void label(String s,int size) {
        TextView v=new TextView(this);v.setText(AppLanguage.t(this, s));v.setTextSize(size);v.setTextColor(DEEP);
        v.setPadding(8,12,8,12);content.addView(v);
    }
    private void button(String s,Runnable r){
        Button b=new Button(this);b.setText(AppLanguage.t(this, s));b.setAllCaps(false);content.addView(b);b.setOnClickListener(v->r.run());
    }
    private void loadFacilities(){
        final int token=++generation;
        content.removeAllViews();button("Back",this::finish);button("Refresh",this::loadFacilities);
        if(FirebaseAuth.getInstance().getCurrentUser()!=null)
            button("Original facilities / navigation",()->startActivity(new Intent(this,FacilitiesActivity.class)));
        label("Loading published facilities…",14);
        final int count=content.getChildCount();
        FirebaseFirestore.getInstance().collection("facilities").whereEqualTo("published",true)
                .limit(100).get(Source.SERVER).addOnCompleteListener(this,t->{
                    if(isFinishing()||isDestroyed()||token!=generation)return;
                    if(!t.isSuccessful()){content.removeAllViews();label("Unable to load facilities. Check internet and refresh.",14);button("Retry",this::loadFacilities);return;}
                    if(content.getChildCount()!=count)return;
                    content.removeViewAt(count-1);
                    if(t.getResult().isEmpty())label("No published facilities yet.",16);
                    for(DocumentSnapshot d:t.getResult().getDocuments()){
                        label(field(d,"name")+" • "+field(d,"campus")+" / Level "+d.get("floor")+"\n"+
                                field(d,"description")+"\nHours: "+field(d,"hours")+"\n"+field(d,"status"),16);
                        button("View floor map",()->{
                            Long f=d.getLong("floor");startActivity(new Intent(this,CampusMapBrowserActivity.class)
                                    .putExtra("campus",field(d,"campus")).putExtra("floor",f==null?1:f.intValue()));
                        });
                    }
                });
    }

    // ================================================================
    // HELP & SUPPORT: user guide, expandable FAQs, and bug reports.
    // This reuses PublicCampusActivity; no new Java class, XML or Manifest entry.
    // ================================================================
    private void buildHelpCenter() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(0xffF8F7FC);
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(true);
            controller.setAppearanceLightNavigationBars(true);
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(0xffF8F7FC);
        ViewCompat.setOnApplyWindowInsetsListener(outer, (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, i.top, 0, i.bottom);
            return insets;
        });
        setContentView(outer);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(14), dp(8), dp(18), dp(8));
        toolbar.setBackgroundColor(Color.WHITE);
        outer.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(66)));
        TextView back = text("‹", 35, DEEP, false);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription(AppLanguage.t(this, "Back"));
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(52), -1));
        back.setOnClickListener(v -> finish());
        TextView heading = text("Help & Support", 22, DEEP, true);
        heading.setGravity(Gravity.CENTER);
        toolbar.addView(heading, new LinearLayout.LayoutParams(0, -1, 1));
        // Balance the back control so title remains centered.
        View spacer = new View(this);
        toolbar.addView(spacer, new LinearLayout.LayoutParams(dp(52), -1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        outer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(dp(20), dp(20), dp(20), dp(32));
        scroll.addView(main);

        TextView intro = text("New here? We'll guide you step by step.", 20, DEEP, true);
        main.addView(intro, space(7));
        TextView sub = text("Learn indoor navigation, solve common issues, or send a bug report.",
                14, MUTED, false);
        main.addView(sub, space(18));
        addHelpAction(main, "▶  START STEP-BY-STEP GUIDE",
                "A short interactive walkthrough for first-time users", this::showGuideStart);

        addHelpSectionTitle(main, "USER GUIDE");
        addHelpGuideStep(main, "01", "Sign in or explore",
                "Sign in for personal features. Guests can browse available campus information and maps.");
        addHelpGuideStep(main, "02", "Choose your route",
                "Tap Start Navigation, then choose the campus, floor, starting point and destination. On Level 3/4, routes run between Lift and the selected room.");
        addHelpGuideStep(main, "03", "Follow the floor map",
                "Follow the RED route. The BLUE marker shows the selected starting point or last confirmed BLE checkpoint, not an exact live GPS location.");
        addHelpGuideStep(main, "04", "Use BLE and Camera",
                "Keep Bluetooth and Location on. BLE checkpoints may update your direction. Tap Hide camera to expand the map, or use + / − / Reset to zoom.");
        addHelpGuideStep(main, "05", "Scan QR to finish",
                "At the destination, tap Scan QR to Confirm and scan the correct classroom or Lift QR for your floor. The code must match your chosen destination.");
        addHelpGuideStep(main, "06", "Check updates and profile",
                "Open Home → All Services → Announcements for campus updates. Complete missing profile information when the red ! appears on your avatar.");

        addHelpSectionTitle(main, "FREQUENTLY ASKED QUESTIONS");
        addHelpFaq(main, "Why is the blue marker not moving?",
                "The system uses BLE checkpoints indoors, not continuous room-level GPS. Check Bluetooth and Location permissions and move closer to the next beacon.");
        addHelpFaq(main, "Why can't my phone detect a beacon?",
                "Turn on Bluetooth and Location, grant Nearby Devices permission, and move near the beacon. Some routes or areas may not have a beacon installed.");
        addHelpFaq(main, "Why does the Camera arrow point the wrong way?",
                "Indoor magnetic interference and floor-map calibration can affect direction. Use the red map route as the primary guide and report repeated arrow errors.");
        addHelpFaq(main, "Why is my QR code rejected?",
                "Check that you scanned the QR on the correct floor and at the destination you selected. A classroom QR cannot replace a Lift QR.");
        addHelpFaq(main, "Can I navigate from one classroom to another?",
                "On the supported Level 3 and Level 4 routes, navigate from a room to Lift first, then choose Lift to the next room. Direct room-to-room routes have not been verified.");
        addHelpFaq(main, "Why didn't I receive a phone notification?",
                "Open Home → All Services → Announcements to read published campus news. Phone push notifications also require Android permission, internet and an active FCM backend.");
        addHelpFaq(main, "How do I reset my password?",
                "On the sign-in page, tap Forgot Password. If already signed in, open Profile and choose Reset password.");

        addHelpSectionTitle(main, "NEED MORE HELP?");
        addHelpAction(main, "🐞  REPORT A BUG",
                "Describe the problem and send it securely to the project team", this::openBugReport);
        TextView note = text("Please do not include passwords or private emergency-contact details in a bug report. "
                + "This app is not an emergency response service.", 12, MUTED, false);
        note.setPadding(dp(2), dp(12), dp(2), 0);
        main.addView(note);
    }

    private void addHelpSectionTitle(LinearLayout parent, String title) {
        TextView label = text(title, 12, PURPLE, true);
        label.setLetterSpacing(0.09f);
        label.setPadding(dp(2), dp(24), 0, dp(10));
        parent.addView(label);
    }

    private void addHelpGuideStep(LinearLayout parent, String number, String heading, String body) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(14), dp(17), dp(15));
        card.setBackground(bg(Color.WHITE, 17));
        parent.addView(card, space(10));
        TextView title = text(number + "  " + heading, 16, DEEP, true);
        card.addView(title, space(7));
        TextView detail = text(body, 14, MUTED, false);
        detail.setLineSpacing(dp(3), 1f);
        card.addView(detail);
    }

    private void addHelpFaq(LinearLayout parent, String question, String answer) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(15), dp(17), dp(15));
        card.setBackground(bg(Color.WHITE, 16));
        parent.addView(card, space(9));
        TextView q = text("＋  " + question, 15, DEEP, true);
        card.addView(q);
        TextView a = text(answer, 14, MUTED, false);
        a.setPadding(dp(22), dp(9), 0, 0);
        a.setVisibility(View.GONE);
        card.addView(a);
        card.setOnClickListener(v -> {
            boolean expand = a.getVisibility() == View.GONE;
            a.setVisibility(expand ? View.VISIBLE : View.GONE);
            q.setText((expand ? "−  " : "＋  ") + HelpI18n.t(this, question));
        });
    }

    private void addHelpAction(LinearLayout parent, String title, String description, Runnable callback) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(17), dp(18), dp(17));
        card.setBackground(bg(0xffEBE4FB, 17));
        parent.addView(card, space(10));
        TextView t = text(title, 15, PURPLE, true);
        card.addView(t, space(6));
        TextView d = text(description, 13, DEEP, false);
        card.addView(d);
        card.setOnClickListener(v -> callback.run());
    }

    private static final String[] GUIDE_TITLES = {
            "Welcome", "Choose a route", "Read the map", "Use BLE checkpoints",
            "Use Camera and zoom", "Confirm with QR", "Stay updated"
    };
    private static final String[] GUIDE_TEXTS = {
            "Welcome to Smart Campus Navigation! Sign in for personal features, "
                    + "or explore available maps as a guest.",
            "Tap START NAVIGATION. Choose Stampin campus and your floor. "
                    + "Select Lift as the starting point to go to a classroom, or choose a room to return to Lift.",
            "Follow the RED route on your floor map. The BLUE marker means your chosen start "
                    + "or last BLE checkpoint, not continuous real-time positioning.",
            "Keep Bluetooth and Location enabled and allow Nearby Devices access. "
                    + "As you reach a beacon, read the updated purple direction card.",
            "You may show the camera view for approximate turn guidance. "
                    + "Hide camera for a larger map. Use +, − and Reset to control zoom.",
            "At your selected destination, scan the correct room or Lift QR code. "
                    + "Confirm with the code for the SAME floor.",
            "Find campus announcements under Home → All Services → Announcements. Update your Profile when it has "
                    + "a red exclamation mark. Use Report a Bug here if anything is wrong."
    };

    // The screenshots are local res/drawable-nodpi assets; no online image access is needed.
    private static final int[] GUIDE_IMAGES = {
            R.drawable.guide_step_1_home,
            R.drawable.guide_step_2_route,
            R.drawable.guide_step_3_map,
            R.drawable.guide_step_4_ble,
            R.drawable.guide_step_5_camera,
            R.drawable.guide_step_6_qr,
            R.drawable.guide_step_7_announcements
    };

    private void showGuideStart() { showGuideStep(0); }

    private void showGuideStep(int step) {
        if (isFinishing() || isDestroyed() || step < 0 || step >= GUIDE_TITLES.length) return;
        final String heading = HelpI18n.stepTitle(this, step + 1, GUIDE_TITLES.length, GUIDE_TITLES[step]);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(8), dp(18), dp(8));

        ImageView picture = new ImageView(this);
        picture.setImageResource(GUIDE_IMAGES[step]);
        picture.setAdjustViewBounds(true);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        picture.setContentDescription(heading);
        panel.addView(picture, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(245)));
        picture.setOnClickListener(v -> showGuideFullImage(step));

        TextView tip = text(bugLabel("Tap image to enlarge", "点击图片查看大图",
                "Ketik gambar untuk besarkan"), 12, PURPLE, false);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(2), 0, dp(12));
        panel.addView(tip);

        TextView description = text(GUIDE_TEXTS[step], 15, DEEP, false);
        description.setLineSpacing(dp(3), 1.05f);
        panel.addView(description);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(panel);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(heading)
                .setView(scroll)
                .setPositiveButton((step == GUIDE_TITLES.length - 1
                        ? bugLabel("DONE", "完成", "SELESAI")
                        : bugLabel("NEXT", "下一步", "SETERUSNYA")),
                        (d, which) -> { if (step < GUIDE_TITLES.length - 1) showGuideStep(step + 1); })
                .setNegativeButton(bugLabel("CLOSE", "关闭", "TUTUP"), null);
        if (step > 0) dialog.setNeutralButton(bugLabel("PREVIOUS", "上一步", "SEBELUMNYA"),
                (d, which) -> showGuideStep(step - 1));
        dialog.show();
    }

    private void showGuideFullImage(int step) {
        if (isFinishing() || isDestroyed() || step < 0 || step >= GUIDE_IMAGES.length) return;
        ImageView expanded = new ImageView(this);
        // Step 5 thumbnail highlights zoom controls; enlarge opens the complete annotated screenshot.
        expanded.setImageResource(step == 4
                ? R.drawable.guide_step_5_camera_full
                : GUIDE_IMAGES[step]);
        expanded.setAdjustViewBounds(true);
        expanded.setScaleType(ImageView.ScaleType.FIT_CENTER);
        expanded.setPadding(dp(8), dp(8), dp(8), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(expanded, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle(HelpI18n.stepTitle(this, step + 1, GUIDE_TITLES.length, GUIDE_TITLES[step]))
                .setView(scroll)
                .setPositiveButton(bugLabel("CLOSE", "关闭", "TUTUP"), null)
                .show();
    }

    private void openBugReport() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            new AlertDialog.Builder(this)
                    .setTitle(bugLabel("Sign in to report a bug", "请先登录后反馈", "Log masuk untuk melapor pepijat"))
                    .setMessage(bugLabel("Please sign in before sending a report so the team can follow up securely.",
                            "请先登录，再提交问题报告，以便项目团队安全地跟进。",
                            "Sila log masuk sebelum menghantar laporan supaya pasukan dapat membuat susulan dengan selamat."))
                    .setNegativeButton(bugLabel("Close", "关闭", "Tutup"), null)
                    .setPositiveButton(bugLabel("Sign in", "前往登录", "Log masuk"), (d, which) ->
                            startActivity(new Intent(this, MainActivity.class)))
                    .show();
            return;
        }

        bugPhotoGeneration++;
        bugPhotoBytes = null;
        bugPhotoProcessing = false;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(6), dp(18), dp(6));

        form.addView(text(bugLabel("Where did the issue happen?", "问题发生在哪里？",
                "Di manakah masalah berlaku?"), 14, DEEP, true), space(6));
        final String[] categories = {"Navigation / Map", "BLE Location", "QR Scanner",
                "Camera / Direction", "Account / Profile", "Notifications", "Other"};
        final String[] categoriesLocalized = {
                bugLabel("Navigation / Map", "导航／地图", "Navigasi / Peta"),
                bugLabel("BLE Location", "BLE 定位", "Lokasi BLE"),
                bugLabel("QR Scanner", "二维码扫描", "Pengimbas QR"),
                bugLabel("Camera / Direction", "相机／方向", "Kamera / Arah"),
                bugLabel("Account / Profile", "账户／个人资料", "Akaun / Profil"),
                bugLabel("Notifications", "通知", "Pemberitahuan"),
                bugLabel("Other", "其他", "Lain-lain")
        };
        Spinner category = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, categoriesLocalized);
        category.setAdapter(adapter);
        form.addView(category, space(15));

        form.addView(text(bugLabel("Describe what happened", "描述发生的情况",
                "Terangkan masalah yang berlaku"), 14, DEEP, true), space(6));
        EditText details = new EditText(this);
        details.setHint(bugLabel("Where were you? What did you expect? What actually happened?",
                "你当时在哪里？预期结果是什么？实际发生了什么？",
                "Di manakah anda? Apakah yang anda jangka dan apakah yang sebenarnya berlaku?"));
        details.setMinLines(4);
        details.setMaxLines(7);
        details.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        details.setGravity(Gravity.TOP | Gravity.START);
        details.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
        details.setTextSize(14);
        form.addView(details, space(12));

        form.addView(text(bugLabel("Screenshot (optional)", "问题截图（可选）",
                "Tangkapan skrin (pilihan)"), 14, DEEP, true), space(5));
        TextView galleryNote = text(bugLabel(
                "Choose a photo from your gallery, including one you have already edited. You can also submit without a photo.",
                "可从相册选择图片，包括已经编辑并保存的截图；不上传图片也可以提交。",
                "Pilih gambar daripada galeri, termasuk gambar yang telah diedit dan disimpan. Gambar tidak diwajibkan."),
                12, MUTED, false);
        form.addView(galleryNote, space(9));
        Button choose = new Button(this);
        choose.setText(bugLabel("Choose from gallery", "从相册选择图片", "Pilih dari galeri"));
        form.addView(choose, space(5));
        choose.setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(Intent.createChooser(pick,
                    bugLabel("Choose a screenshot", "选择截图", "Pilih tangkapan skrin")), BUG_PHOTO_PICKER); }
            catch (Exception error) { Toast.makeText(this,
                    bugLabel("Unable to open gallery", "无法打开相册", "Tidak dapat membuka galeri"), Toast.LENGTH_LONG).show(); }
        });
        bugPhotoState = text(bugLabel("No image selected", "尚未选择图片", "Tiada gambar dipilih"),
                12, MUTED, false);
        form.addView(bugPhotoState, space(8));
        bugPhotoPreview = new ImageView(this);
        bugPhotoPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bugPhotoPreview.setAdjustViewBounds(true);
        bugPhotoPreview.setVisibility(View.GONE);
        form.addView(bugPhotoPreview, new LinearLayout.LayoutParams(-1, dp(155)));
        Button remove = new Button(this);
        remove.setText(bugLabel("Remove photo", "移除图片", "Buang gambar"));
        remove.setVisibility(View.GONE);
        form.addView(remove, space(9));
        remove.setOnClickListener(v -> {
            bugPhotoGeneration++;
            bugPhotoProcessing = false;
            bugPhotoBytes = null;
            bugPhotoPreview.setImageDrawable(null);
            bugPhotoPreview.setVisibility(View.GONE);
            remove.setVisibility(View.GONE);
            bugPhotoState.setText(bugLabel("No image selected", "尚未选择图片", "Tiada gambar dipilih"));
        });
        bugPhotoPreview.setTag(remove);
        TextView privacy = text(bugLabel("Do not include passwords, student IDs or emergency contact numbers in the text or screenshot.",
                "文字和截图中请勿包含密码、学号或紧急联系人电话号码。",
                "Jangan sertakan kata laluan, ID pelajar atau nombor telefon kecemasan dalam teks atau gambar."),
                12, MUTED, false);
        form.addView(privacy);
        ScrollView scroller = new ScrollView(this);
        scroller.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(bugLabel("Report a Bug", "报告错误", "Laporkan Pepijat"))
                .setView(scroller)
                .setNegativeButton(bugLabel("Cancel", "取消", "Batal"), null)
                .setPositiveButton(bugLabel("Submit", "提交", "Hantar"), null)
                .create();
        bugPhotoDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (bugPhotoDialog == dialog) {
                bugPhotoGeneration++;
                bugPhotoDialog = null;
                bugPhotoBytes = null;
                bugPhotoPreview = null;
                bugPhotoState = null;
            }
        });
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (bugPhotoProcessing) {
                        Toast.makeText(this, bugLabel("Image is being prepared", "图片正在处理", "Gambar sedang diproses"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String message = details.getText().toString().trim();
                    if (message.length() < 10) {
                        details.setError(bugLabel("At least 10 characters are required", "请至少输入 10 个字",
                                "Sekurang-kurangnya 10 aksara diperlukan"));
                        return;
                    }
                    FirebaseUser active = FirebaseAuth.getInstance().getCurrentUser();
                    if (active == null || !active.getUid().equals(user.getUid())) {
                        Toast.makeText(this,bugLabel("Session expired. Please sign in again.",
                                "登录已失效，请重新登录。", "Sesi telah tamat. Sila log masuk semula."),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    Map<String, Object> report = new HashMap<>();
                    report.put("uid", active.getUid());
                    report.put("email", active.getEmail() == null ? "" : active.getEmail());
                    report.put("category", categories[category.getSelectedItemPosition()]);
                    report.put("details", message);
                    report.put("source", "android");
                    report.put("status", "new");
                    report.put("createdAt", FieldValue.serverTimestamp());
                    if (bugPhotoBytes != null) {
                        report.put("image", Blob.fromBytes(bugPhotoBytes));
                        report.put("imageContentType", "image/jpeg");
                        report.put("imageSizeBytes", bugPhotoBytes.length);
                    }
                    FirebaseFirestore.getInstance().collection("bugReports").add(report)
                            .addOnSuccessListener(ref -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    dialog.dismiss();
                                    Toast.makeText(this,bugLabel("Bug report submitted. Thank you!",
                                            "问题报告提交成功，谢谢！", "Laporan pepijat berjaya dihantar. Terima kasih!"),
                                            Toast.LENGTH_LONG).show();
                                }
                            })
                            .addOnFailureListener(error -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                    // Show a stable dialog with the Firestore error CODE so users can
                                    // distinguish Rules denial from network/quota errors. Do not show
                                    // exception text or personal report contents in this dialog.
                                    new AlertDialog.Builder(this)
                                            .setTitle(bugLabel("Report not submitted", "问题报告未提交", "Laporan tidak dihantar"))
                                            .setMessage(bugReportFailureDescription(error))
                                            .setPositiveButton(bugLabel("OK", "确定", "OK"), null)
                                            .show();
                                }
                            });
                }));
        dialog.show();
    }

    /** Human-readable error diagnostics; safe to screenshot, without exposing report contents. */
    private String bugReportFailureDescription(Exception error) {
        String code = "UNKNOWN";
        if (error instanceof FirebaseFirestoreException) {
            code = ((FirebaseFirestoreException) error).getCode().name();
        }
        String explanation;
        switch (code) {
            case "PERMISSION_DENIED":
                explanation = bugLabel(
                        "Firebase rejected this write. An administrator must check the published Firestore Rules for bugReports create; the old rules may not permit screenshots.",
                        "Firebase 拒绝写入。请管理员检查已发布的 Firestore Rules 是否允许用户在 bugReports 新建报告，以及是否允许图片字段。",
                        "Firebase menolak penulisan ini. Pentadbir perlu menyemak Firestore Rules yang diterbitkan untuk mencipta bugReports dan medan gambar.");
                break;
            case "UNAUTHENTICATED":
                explanation = bugLabel("Your Firebase session is invalid. Sign in again, then retry.",
                        "Firebase 登录状态已失效，请重新登录后再试。",
                        "Sesi Firebase tidak sah. Log masuk semula sebelum mencuba lagi.");
                break;
            case "UNAVAILABLE":
            case "DEADLINE_EXCEEDED":
                explanation = bugLabel("Firebase is unavailable or the connection timed out. Check network and try again.",
                        "无法连接 Firebase 或连接超时，请检查网络后重试。",
                        "Firebase tidak tersedia atau sambungan tamat masa. Semak rangkaian dan cuba lagi.");
                break;
            case "RESOURCE_EXHAUSTED":
                explanation = bugLabel("The Firebase project may have reached a quota. Ask an administrator to check usage.",
                        "Firebase 项目可能达到配额限制，请管理员检查用量。",
                        "Projek Firebase mungkin mencapai kuota. Minta pentadbir menyemak penggunaan.");
                break;
            case "INVALID_ARGUMENT":
                explanation = bugLabel("Firebase rejected a report field. Try a text-only report and check the Rules schema.",
                        "Firebase 不接受报告中的某个字段。可尝试移除图片后提交，并检查 Rules 字段限制。",
                        "Firebase menolak medan laporan. Cuba tanpa gambar dan semak skema Rules.");
                break;
            default:
                explanation = bugLabel("Please retry. If it fails again, share this error code with your administrator.",
                        "请重试。如果仍然失败，请将这个错误代码交给管理员检查。",
                        "Sila cuba lagi. Jika gagal, berikan kod ralat ini kepada pentadbir.");
                break;
        }
        return bugLabel("Error code: ", "错误代码：", "Kod ralat: ") + code + "\n\n" + explanation;
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != BUG_PHOTO_PICKER || resultCode != RESULT_OK || data == null
                || data.getData() == null || bugPhotoDialog == null || !bugPhotoDialog.isShowing()) return;
        Uri chosen = data.getData();
        final int requestGeneration = ++bugPhotoGeneration;
        bugPhotoProcessing = true;
        if (bugPhotoState != null) bugPhotoState.setText(bugLabel("Preparing image…", "正在处理图片…", "Sedang menyediakan gambar…"));
        new Thread(() -> {
            byte[] compressed = null;
            try { compressed = compressBugPhoto(chosen); } catch (Exception ignored) { }
            final byte[] ready = compressed;
            runOnUiThread(() -> {
                if (requestGeneration != bugPhotoGeneration || bugPhotoDialog == null
                        || !bugPhotoDialog.isShowing() || bugPhotoState == null) return;
                bugPhotoProcessing = false;
                if (ready == null) {
                    bugPhotoState.setText(bugLabel("Could not read/compress that photo. Choose another image.",
                            "图片读取或压缩失败，请选择其他图片。",
                            "Gagal membaca atau memampat gambar. Pilih gambar lain."));
                    return;
                }
                bugPhotoBytes = ready;
                bugPhotoState.setText(bugLabel("Screenshot ready", "截图已准备好", "Tangkapan skrin sedia")
                        + " · " + (ready.length / 1024) + " KB");
                if (bugPhotoPreview != null) {
                    bugPhotoPreview.setImageBitmap(BitmapFactory.decodeByteArray(ready, 0, ready.length));
                    bugPhotoPreview.setVisibility(View.VISIBLE);
                    View remove = (View)bugPhotoPreview.getTag();
                    if (remove != null) remove.setVisibility(View.VISIBLE);
                }
            });
        }).start();
    }

    private byte[] compressBugPhoto(Uri uri) throws Exception {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) return null;
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        int sample = 1;
        while (Math.max(options.outWidth, options.outHeight) / sample > 1600) sample *= 2;
        options.inJustDecodeBounds = false;
        options.inSampleSize = sample;
        Bitmap bitmap;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) return null;
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (bitmap == null) return null;
        int maxSide = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (maxSide > 1280) {
            float ratio = 1280f / maxSide;
            Bitmap smaller = Bitmap.createScaledBitmap(bitmap, Math.max(1,Math.round(bitmap.getWidth()*ratio)),
                    Math.max(1,Math.round(bitmap.getHeight()*ratio)), true);
            if (smaller != bitmap) bitmap.recycle();
            bitmap = smaller;
        }
        byte[] output = null;
        for (int scale = 0; scale < 4; scale++) {
            for (int quality = 84; quality >= 42; quality -= 14) {
                ByteArrayOutputStream stream = new ByteArrayOutputStream();
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)) continue;
                output = stream.toByteArray();
                if (output.length <= MAX_BUG_PHOTO_BYTES) { bitmap.recycle(); return output; }
            }
            if (scale < 3) {
                Bitmap smaller = Bitmap.createScaledBitmap(bitmap,
                        Math.max(1, Math.round(bitmap.getWidth() * .78f)),
                        Math.max(1, Math.round(bitmap.getHeight() * .78f)), true);
                bitmap.recycle();
                bitmap = smaller;
            }
        }
        bitmap.recycle();
        return null; // Never exceed Firestore document size limit.
    }
}
