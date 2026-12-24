package com.example.smartcampusnavigation;

import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import java.util.*;

/** The existing per-user Firestore favourites path is kept. */
final class ClassroomStore {
    static String uid(){FirebaseUser u=FirebaseAuth.getInstance().getCurrentUser();return u==null?null:u.getUid();}
    static CollectionReference favourites(String uid){return FirebaseFirestore.getInstance().collection("users").document(uid).collection("favourites");}
    static final class Room {
        final String campus,name,description,status;final int floor;
        Room(String c,int f,String n,String d,String s){campus=c;floor=f;name=n;description=d;status=s;}
        String key(){return ClassroomRoutes.slug(campus)+"_l"+floor+"_"+ClassroomRoutes.slug(name);}
        boolean isOpen(){String s=status.toLowerCase(Locale.US);return !(s.contains("closed")||s.contains("maintenance")||s.contains("unavailable"));}
        String location(){return campus+" • Level "+floor;}
        Map<String,Object> data(){Map<String,Object> m=new HashMap<>();m.put("roomId",key());m.put("name",name);m.put("campus",campus);m.put("floor","Level "+floor);m.put("floorNumber",floor);m.put("description",description);m.put("type","room");m.put("savedAt",FieldValue.serverTimestamp());return m;}
    }
    static Room parse(DocumentSnapshot d){String name=str(d,"name");Object n=d.get("floorNumber");if(n==null)n=d.get("floor");int floor=0;if(n instanceof Number)floor=((Number)n).intValue();else if(n!=null)try{floor=Integer.parseInt(n.toString().replaceAll("[^0-9]",""));}catch(Exception ignored){}
        String campus=str(d,"campus");if(campus.isEmpty())campus=floor==6?"Tropic City":"Stampin";if(campus.equalsIgnoreCase("Stampin"))campus="Stampin";if(campus.equalsIgnoreCase("Tropic City"))campus="Tropic City";
        if(name.isEmpty()||!("Stampin".equals(campus)&&floor>=1&&floor<=4||"Tropic City".equals(campus)&&floor==6))return null;
        return new Room(campus,floor,name,str(d,"description"),str(d,"status"));}
    static String str(DocumentSnapshot d,String field){Object v=d.get(field);return v==null?"":String.valueOf(v).trim();}
    static Map<String,Room> catalog(){Map<String,Room> m=new LinkedHashMap<>();add(m,"Stampin",1,"LT 1","LT 2","Restaurant Lab");add(m,"Stampin",2,"A201","A202","A203","A204","A205","A206","A207","A208","Open Computer Lab");add(m,"Stampin",3,Level3LocalRoutes.destinations().toArray(new String[0]));add(m,"Stampin",4,"Android Lab","I.T Lecture Room","Software Engineering Lab 2","Information Technology Lab 2","Software Engineering Lab 1","Information Technology Lab 1","I.T Lecture Room (A3A01)");add(m,"Tropic City",6,"Computer Lab 1","Computer Lab 2","Computer Lab 3","Computer Lab 4","Computer Lab 5","Computer Lab 6","Classroom 12","Classroom 13","Classroom 14","Classroom 15","Classroom 16","Classroom 18");return m;}
    private static void add(Map<String,Room> m,String c,int f,String... names){for(String n:names){Room r=new Room(c,f,n,"","");m.put(r.key(),r);}}
}
