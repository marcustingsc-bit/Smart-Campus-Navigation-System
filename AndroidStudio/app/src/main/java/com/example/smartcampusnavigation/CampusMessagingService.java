package com.example.smartcampusnavigation;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;

/** Shows FCM announcements while the app is foregrounded. Background notification
 * payloads are displayed by Android automatically. No server key in this app. */
public class CampusMessagingService extends FirebaseMessagingService {
    public static final String CHANNEL_ID="campus_announcements_v2";
    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT>=26) {
            NotificationChannel channel=new NotificationChannel(CHANNEL_ID,
                    "Campus Announcements (alerts)",NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Published TAHOTECH campus announcements");
            channel.setShowBadge(true);
            channel.enableVibration(true);
            NotificationManager nm=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            if(nm!=null)nm.createNotificationChannel(channel);
        }
    }
    @Override public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message);
        Map<String,String> data=message.getData();
        RemoteMessage.Notification push=message.getNotification();
        String title=push!=null?push.getTitle():data.get("title");
        String body=push!=null?push.getBody():data.get("message");
        if(title==null||title.trim().isEmpty())title="Campus announcement";
        if(body==null)body="Open Notifications for the latest campus update.";
        ensureChannel(this);
        if(Build.VERSION.SDK_INT>=33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        Intent open=new Intent(this,PublicCampusActivity.class);
        open.putExtra("type","notifications");
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        String id=data.get("announcementId");
        int notificationId=id==null?Math.abs((int)System.currentTimeMillis()):id.hashCode();
        PendingIntent pi=PendingIntent.getActivity(this,notificationId,open,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder=new NotificationCompat.Builder(this,CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true).setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE);
        try {NotificationManagerCompat.from(this).notify(notificationId,builder.build());}
        catch(SecurityException e){Log.w("SCNS_PUSH","Notification permission missing",e);}
    }
}
