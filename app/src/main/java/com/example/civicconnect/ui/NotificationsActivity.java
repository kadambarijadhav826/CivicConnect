package com.example.civicconnect.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.CivicNotification;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.NotificationRepository;
import com.example.civicconnect.data.RoleSession;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;
import java.util.List;

/** Citizen-only Firestore notifications inbox. */
public final class NotificationsActivity extends AppCompatActivity {
    private NotificationRepository repository;
    private ListenerRegistration registration;
    private NotificationAdapter adapter;
    private TextView error,unreadSummary;
    private ProgressBar loading;
    private String uid;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(FirebaseApp.getApps(this).isEmpty()){deny("Firebase is unavailable. Connect to the internet and sign in again.");return;}
        FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!RoleSession.hasRole(this,user.getUid(),ComplaintWorkflow.CITIZEN)){
            deny("Only an authenticated citizen can view notifications.");return;
        }
        uid=user.getUid();setContentView(R.layout.activity_notifications);
        error=findViewById(R.id.notificationsError);unreadSummary=findViewById(R.id.notificationUnreadSummary);loading=findViewById(R.id.notificationsLoading);
        findViewById(R.id.notificationsBack).setOnClickListener(v->finish());
        adapter=new NotificationAdapter(this::openNotification);
        RecyclerView list=findViewById(R.id.notificationsList);list.setLayoutManager(new LinearLayoutManager(this));list.setAdapter(adapter);
        repository=new NotificationRepository();loading.setVisibility(View.VISIBLE);
    }

    @Override protected void onStart(){
        super.onStart();if(repository==null||uid==null)return;
        registration=repository.observe(uid,this::renderNotifications);
    }
    @Override protected void onStop(){if(registration!=null){registration.remove();registration=null;}super.onStop();}

    private void renderNotifications(List<CivicNotification> items,Exception failure){
        loading.setVisibility(View.GONE);
        if(failure!=null){error.setText("Notifications could not be loaded. Check your connection and try again.");error.setVisibility(View.VISIBLE);return;}
        error.setVisibility(View.GONE);adapter.setItems(items);
        int unread=0;for(CivicNotification item:items)if(!item.read)unread++;
        unreadSummary.setText(unread+" unread");
        if(items.isEmpty()){error.setText("You’re all caught up. Complaint updates will appear here when an administrator changes a report.");error.setVisibility(View.VISIBLE);}
    }

    private void openNotification(CivicNotification item){
        if(item==null||!uid.equals(item.userId)||item.complaintId.trim().isEmpty()){
            Toast.makeText(this,"This update has no valid linked report.",Toast.LENGTH_LONG).show();return;
        }
        if(item.read){openComplaint(item.complaintId);return;}
        repository.markRead(item.id,uid,(success,failure)->runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            if(!success){Toast.makeText(this,"Could not mark this update as read. Check your connection and try again.",Toast.LENGTH_LONG).show();return;}
            openComplaint(item.complaintId);
        }));
    }

    private void openComplaint(String complaintId){
        startActivity(new Intent(this,ComplaintDetailsActivity.class).putExtra(ComplaintDetailsActivity.EXTRA_COMPLAINT_ID,complaintId));
    }

    private void deny(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();finish();}
}
