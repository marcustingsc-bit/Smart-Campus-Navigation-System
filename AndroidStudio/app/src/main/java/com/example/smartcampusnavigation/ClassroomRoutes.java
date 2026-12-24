package com.example.smartcampusnavigation;

import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import com.google.firebase.firestore.*;
import com.google.firebase.auth.FirebaseAuth;
import java.util.*;

/** Reuses existing navigation activities. Does not create or guess route coordinates. */
final class ClassroomRoutes {
    private static boolean alive(AppCompatActivity a){return !a.isFinishing()&&!a.isDestroyed();}
    static String slug(String s){return s.toLowerCase(Locale.US).trim().replaceAll("[^a-z0-9]+","_").replaceAll("^_+|_+$","");}
    static String id(String campus,int floor,String start,String dest){return ("Tropic City".equals(campus)?"tropic_city":"stampin")+"_l"+floor+"_"+slug(start)+"_to_"+slug(dest);}
    private interface Result {void done(boolean exists,boolean error);}
    private static void check(AppCompatActivity a,String route,Result result){
        DocumentReference doc=FirebaseFirestore.getInstance().collection("routes").document(route);
        doc.get(Source.SERVER).addOnCompleteListener(a,t->{if(!alive(a))return;if(!t.isSuccessful()){result.done(false,true);return;}if(Boolean.FALSE.equals(t.getResult().get("active"))){result.done(false,false);return;}
            doc.collection("routePoints").orderBy("order").get(Source.SERVER).addOnCompleteListener(a,p->{if(!alive(a))return;if(!p.isSuccessful()){result.done(false,true);return;}int n=0;for(DocumentSnapshot d:p.getResult()){Object x=d.get("x"),y=d.get("y"),o=d.get("order");if(x instanceof Number&&y instanceof Number&&o instanceof Number){double xx=((Number)x).doubleValue(),yy=((Number)y).doubleValue();if(xx>=0&&xx<=1&&yy>=0&&yy<=1)n++;}}result.done(n>=2,false);});});
    }
    private static void checkBoth(AppCompatActivity a,String forward,String reverse,Result r){check(a,forward,(ok,err)->{if(ok||err){r.done(ok,err);return;}check(a,reverse,r);});}
    static void map(AppCompatActivity a,String campus,int floor){a.startActivity(new Intent(a,CampusMapBrowserActivity.class).putExtra("campus",campus).putExtra("floor",floor));}
    private static void unavailable(AppCompatActivity a,String campus,int floor,String message){if(!alive(a))return;new AlertDialog.Builder(a).setTitle(AppLanguage.t(a, "Route not ready")).setMessage(AppLanguage.t(a, message)).setPositiveButton(AppLanguage.t(a, "View floor map"),(d,w)->map(a,campus,floor)).setNegativeButton(AppLanguage.t(a, "Close"),null).show();}
    private static void generic(AppCompatActivity a,String campus,int floor,String start,String dest){a.startActivity(new Intent(a,CampusRouteActivity.class).putExtra("campus",campus).putExtra("level","Level "+floor).putExtra("start",start).putExtra("destination",dest));}
    static void openMappedLeg(AppCompatActivity a,String campus,int floor,String start,String dest,Runnable after){
        if(start.equals(dest)){unavailable(a,campus,floor,"You selected the starting point itself.");return;}
        android.widget.Toast.makeText(a,AppLanguage.t(a, "Checking saved route…"),android.widget.Toast.LENGTH_SHORT).show();
        checkBoth(a,id(campus,floor,start,dest),id(campus,floor,dest,start),(ok,err)->{
            if(!ok){unavailable(a,campus,floor,err?"Could not check Firebase. Check the internet and permissions.":"No mapped route from "+start+" to "+dest+" yet. Ask the administrator to add the route.");return;}generic(a,campus,floor,start,dest);if(after!=null)after.run();
        });
    }
    /** Level 1 has no BLE beacons. The manually confirmed lift transfer opens the
     *  EXISTING Level 3/4 BLE + Camera + destination-QR Activity. */
    private static void level1(AppCompatActivity a, int floor, String dest) {
        if (floor != 3 && floor != 4) return;
        String room = floor == 4 ? Level4LocalRoutes.canonicalName(dest) : dest;
        Intent go = new Intent(a, Level1NavigationActivity.class)
                .putExtra("start", "Main Entrance")
                .putExtra("finalDestination", room)
                .putExtra("classroomTargetFloor", floor);
        a.startActivity(go);
        RecentRouteStore.save(a, "Stampin", "Level 1", "Main Entrance",
                "Level " + floor, room, go);
    }
    static void start(AppCompatActivity a,ClassroomStore.Room room){
        if(FirebaseAuth.getInstance().getCurrentUser()==null){android.widget.Toast.makeText(a,AppLanguage.t(a, "Please sign in first."),0).show();return;}
        if(!room.isOpen()){unavailable(a,room.campus,room.floor,"This facility is currently marked "+room.status+".");return;}
        if ("Stampin".equals(room.campus)) {
            if (room.floor == 1) {
                if ("Main Entrance".equals(room.name)) { map(a, room.campus, room.floor); return; }
                // Preserve the original Level 1 classroom routes.
                openMappedLeg(a, room.campus, 1, "Main Entrance", room.name, null);
                return;
            }
            if (room.floor == 3 && Level3LocalRoutes.supports(room.name)) {
                level1(a, 3, room.name);
                return;
            }
            if (room.floor == 4 && Level4LocalRoutes.supports(room.name)) {
                level1(a, 4, room.name);
                return;
            }
            unavailable(a, room.campus, room.floor,
                    "Only Level 3 and Level 4 currently have BLE + Camera + QR indoor guidance. " +
                            "Level 1 can still be viewed on the floor map; Level 2 routes are not configured for this transfer.");
            return;
        }
        if("Tropic City".equals(room.campus)&&room.floor==6){
            new AlertDialog.Builder(a).setTitle(AppLanguage.t(a, "Tropic City • Level 6")).setMessage("The ground-floor entrance route is not mapped. Continue only after you physically reach the selected Level 6 lift.").setItems(new String[]{"I am at Lift 1","I am at Lift 2","View floor map"},(d,w)->{if(w==2)map(a,room.campus,6);else openMappedLeg(a,room.campus,6,w==0?"Lift 1":"Lift 2",room.name,null);}).setNegativeButton(AppLanguage.t(a, "Cancel"),null).show();return;
        }
        unavailable(a,room.campus,room.floor,"This campus or floor does not have a supported navigation route yet.");
    }
}
