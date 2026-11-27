package com.example.civicconnect.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.example.civicconnect.R;

/** Confirmation shown only after Firestore and Storage have confirmed the report. */
public final class ReportSubmittedActivity extends AppCompatActivity {
    public static final String EXTRA_COMPLAINT_ID="com.example.civicconnect.extra.SUBMITTED_COMPLAINT_ID";
    public static final String EXTRA_SYNC_MESSAGE="com.example.civicconnect.extra.SUBMITTED_SYNC_MESSAGE";
    public static final String EXTRA_CLOUD_CONFIRMED="com.example.civicconnect.extra.CLOUD_CONFIRMED";
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);setContentView(R.layout.activity_report_submitted);
        if(!getIntent().getBooleanExtra(EXTRA_CLOUD_CONFIRMED,false)){finish();return;}
        String complaintId=getIntent().getStringExtra(EXTRA_COMPLAINT_ID);
        if(complaintId==null||complaintId.trim().isEmpty()){finish();return;}
        ((TextView)findViewById(R.id.confirmationComplaintId)).setText("COMPLAINT ID  ·  "+complaintId);
        String message=getIntent().getStringExtra(EXTRA_SYNC_MESSAGE);((TextView)findViewById(R.id.confirmationSyncState)).setText(message==null?"Sync status is available in My Reports.":message);
        findViewById(R.id.viewSubmittedReport).setOnClickListener(v->{Intent details=new Intent(this,ComplaintDetailsActivity.class);details.putExtra(ComplaintDetailsActivity.EXTRA_COMPLAINT_ID,complaintId);startActivity(details);finish();});
        findViewById(R.id.returnToDashboard).setOnClickListener(v->{Intent home=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);startActivity(home);finish();});
    }
}
