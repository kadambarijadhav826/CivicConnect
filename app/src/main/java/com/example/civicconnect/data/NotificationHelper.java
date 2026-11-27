package com.example.civicconnect.data;

import android.app.*;import android.content.Context;import android.os.Build;
public final class NotificationHelper {private static final String CHANNEL="civic_updates";private NotificationHelper(){}public static void show(Context c,String title,String body){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Civic updates",NotificationManager.IMPORTANCE_DEFAULT));Notification n=new Notification.Builder(c,Build.VERSION.SDK_INT>=26?CHANNEL:"").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body).setAutoCancel(true).build();nm.notify((int)System.currentTimeMillis(),n);}}
