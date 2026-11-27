package com.example.civicconnect.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import com.example.civicconnect.data.ComplaintRepository;
import com.example.civicconnect.data.LocalStore;
import com.example.civicconnect.data.ReportSubmissionState;
import com.example.civicconnect.data.SyncState;
import com.example.civicconnect.ui.ReportSubmittedActivity;
import com.google.android.material.button.MaterialButton;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Review, enqueue and wait for the real outbox confirmation before showing success. */
public final class ReportReviewActivity extends AppCompatActivity {
    public static final String EXTRA_ID="report.review.id", EXTRA_USER_ID="report.review.user";
    public static final String EXTRA_TITLE="report.review.title", EXTRA_DESCRIPTION="report.review.description";
    public static final String EXTRA_CATEGORY="report.review.category", EXTRA_SEVERITY="report.review.severity";
    public static final String EXTRA_LATITUDE="report.review.latitude", EXTRA_LONGITUDE="report.review.longitude";
    public static final String EXTRA_HAS_LOCATION="report.review.has_location", EXTRA_ADDRESS="report.review.address";
    public static final String EXTRA_WARD_ID="report.review.ward_id", EXTRA_WARD_NAME="report.review.ward_name";
    public static final String EXTRA_IMAGE_PATHS="report.review.image_paths", EXTRA_IMAGE_MIMES="report.review.image_mimes";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private Complaint complaint;
    private ComplaintRepository repository;
    private TextView stateView,idView;
    private MaterialButton confirm,retry,leave;
    private boolean queued,checking,screenActive=true;
    private final Runnable poll=()->checkSync();

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);setContentView(R.layout.activity_report_review);
        complaint=fromIntent(getIntent());
        if(complaint.id.isEmpty()||complaint.userId.isEmpty()){Toast.makeText(this,"The report details could not be loaded. Please try again.",Toast.LENGTH_LONG).show();finish();return;}
        repository=new ComplaintRepository(this);stateView=findViewById(R.id.reviewState);idView=findViewById(R.id.reviewComplaintId);confirm=findViewById(R.id.confirmReport);retry=findViewById(R.id.retrySync);leave=findViewById(R.id.leaveSyncRunning);
        render();
        findViewById(R.id.reviewBack).setOnClickListener(v->finish());findViewById(R.id.editReport).setOnClickListener(v->finish());
        confirm.setOnClickListener(v->enqueueReport());retry.setOnClickListener(v->retrySync());leave.setOnClickListener(v->{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();});
        checkSync();
    }

    private Complaint fromIntent(Intent intent){
        Complaint c=new Complaint();c.id=value(intent,EXTRA_ID);c.userId=value(intent,EXTRA_USER_ID);c.title=value(intent,EXTRA_TITLE);c.description=value(intent,EXTRA_DESCRIPTION);c.category=value(intent,EXTRA_CATEGORY);c.severity=value(intent,EXTRA_SEVERITY);c.latitude=intent.getDoubleExtra(EXTRA_LATITUDE,0);c.longitude=intent.getDoubleExtra(EXTRA_LONGITUDE,0);c.address=value(intent,EXTRA_ADDRESS);c.wardId=value(intent,EXTRA_WARD_ID);c.wardName=value(intent,EXTRA_WARD_NAME);c.status="Submitted";c.localImagePaths.addAll(list(intent,EXTRA_IMAGE_PATHS));c.localImageMimeTypes.addAll(list(intent,EXTRA_IMAGE_MIMES));ComplaintPriorityEngine.Assessment assessment=ComplaintPriorityEngine.assess(c);c.priority=assessment.priority;c.priorityReason=assessment.reason;c.prioritySource=assessment.source;c.priorityUpdatedBy="system";c.priorityUpdatedAt=System.currentTimeMillis();return c;
    }
    private String value(Intent i,String key){String s=i.getStringExtra(key);return s==null?"":s.trim();}
    private ArrayList<String> list(Intent i,String key){ArrayList<String> v=i.getStringArrayListExtra(key);return v==null?new ArrayList<>():v;}
    private void render(){
        ((TextView)findViewById(R.id.reviewCategory)).setText(complaint.category);
        ((TextView)findViewById(R.id.reviewTitle)).setText(complaint.title);
        ((TextView)findViewById(R.id.reviewDescription)).setText(complaint.description);
        ((TextView)findViewById(R.id.reviewPriority)).setText(complaint.priority+" PRIORITY");
        ((TextView)findViewById(R.id.reviewLocation)).setText(complaint.address.isEmpty()?"Location not added":complaint.address);
        ((TextView)findViewById(R.id.reviewWard)).setText(complaint.wardName.isEmpty()?"No ward selected":"Ward · "+complaint.wardName);
        int icon=iconFor(complaint.category);((ImageView)findViewById(R.id.reviewCategoryIcon)).setImageResource(icon);
        LinearLayout photos=findViewById(R.id.reviewPhotos);photos.removeAllViews();
        for(String path:complaint.localImagePaths){ImageView image=new ImageView(this);image.setImageURI(android.net.Uri.fromFile(new File(path)));image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackgroundResource(R.drawable.bg_report_card);image.setClipToOutline(true);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(82),dp(82));p.setMarginEnd(dp(8));photos.addView(image,p);}
        ((TextView)findViewById(R.id.reviewPhotoCount)).setText(complaint.localImagePaths.size()+" photo"+(complaint.localImagePaths.size()==1?"":"s")+" attached");
    }
    private int iconFor(String category){switch(category){case "Roads":return R.drawable.ic_report_roads;case "Garbage":return R.drawable.ic_report_garbage;case "Water":return R.drawable.ic_report_water;case "Streetlight":return R.drawable.ic_report_light;case "Drainage":return R.drawable.ic_report_drainage;default:return R.drawable.ic_report_other;}}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}

    private void enqueueReport(){
        if(queued)return;queued=true;setBusy(true);stateView.setVisibility(View.VISIBLE);stateView.setText("Saving your report securely, then waiting for Firebase confirmation…");
        repository.submit(complaint,(ok,message)->runOnUiThread(()->{
            LocalStore local=new LocalStore(this);Complaint stored=local.getById(complaint.id,complaint.userId);
            if(stored==null){queued=false;setBusy(false);stateView.setText(message==null?"The report could not be saved.":message);Toast.makeText(this,stateView.getText(),Toast.LENGTH_LONG).show();return;}
            complaint=stored;idView.setText("REPORT ID  ·  "+complaint.id);idView.setVisibility(View.VISIBLE);
            if(ReportSubmissionState.isCloudConfirmed(stored.syncState)){openConfirmed();return;}
            setBusy(false);confirm.setVisibility(View.GONE);findViewById(R.id.editReport).setVisibility(View.GONE);leave.setVisibility(View.VISIBLE);retry.setVisibility(SyncState.FAILED.equals(stored.syncState)||SyncState.PENDING.equals(stored.syncState)?View.VISIBLE:View.GONE);
            stateView.setText(SyncState.FAILED.equals(stored.syncState)?"Saved on this device. Firebase sync needs attention; retry when connected.":"Saved on this device. Firebase upload is pending; this is not yet a cloud submission.");
            repository.schedulePendingSync();checkSync();
        }));
    }
    private void retrySync(){setBusy(true);repository.retry(complaint,(ok,message)->runOnUiThread(()->{setBusy(false);if(!ok)Toast.makeText(this,message,Toast.LENGTH_LONG).show();retry.setVisibility(View.GONE);stateView.setText(ok?"Retry queued. Waiting for Firebase confirmation…":message);checkSync();}));}
    private void checkSync(){
        if(checking||!screenActive||complaint==null)return;checking=true;
        io.execute(()->{Complaint local=new LocalStore(getApplicationContext()).getById(complaint.id,complaint.userId);runOnUiThread(()->{checking=false;if(local!=null){complaint=local;if(ReportSubmissionState.isCloudConfirmed(local.syncState)){openConfirmed();return;}if(queued&&SyncState.FAILED.equals(local.syncState)){setBusy(false);confirm.setVisibility(View.GONE);findViewById(R.id.editReport).setVisibility(View.GONE);retry.setVisibility(View.VISIBLE);leave.setVisibility(View.VISIBLE);stateView.setVisibility(View.VISIBLE);stateView.setText("Firebase could not complete this upload. Your saved report and photos are safe on this device.");}else if(queued){retry.setVisibility(View.VISIBLE);handler.postDelayed(poll,1400);}}});});
    }
    private void openConfirmed(){handler.removeCallbacks(poll);Intent done=new Intent(this,ReportSubmittedActivity.class);done.putExtra(ReportSubmittedActivity.EXTRA_COMPLAINT_ID,complaint.id);done.putExtra(ReportSubmittedActivity.EXTRA_CLOUD_CONFIRMED,true);done.putExtra(ReportSubmittedActivity.EXTRA_SYNC_MESSAGE,"Firebase confirmed your report and photo uploads. Track progress in My Reports.");startActivity(done);setResult(RESULT_OK);finish();}
    private void setBusy(boolean busy){confirm.setEnabled(!busy);findViewById(R.id.reviewProgress).setVisibility(busy?View.VISIBLE:View.GONE);}
    @Override protected void onResume(){super.onResume();screenActive=true;checkSync();}
    @Override protected void onPause(){screenActive=false;handler.removeCallbacks(poll);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(poll);io.shutdownNow();super.onDestroy();}
}
