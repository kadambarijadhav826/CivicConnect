package com.example.civicconnect.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.example.civicconnect.R;
import com.example.civicconnect.data.MaintenanceRepository;
import com.example.civicconnect.data.MaintenanceTask;
import com.example.civicconnect.data.RoleSession;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.google.firebase.storage.FirebaseStorage;
import java.text.DateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/** Full maintenance schedule and progress view; publication and writes remain Firestore-rule gated. */
public final class MaintenanceDetailsActivity extends AppCompatActivity {
    public static final String EXTRA_ID="civicconnect.maintenance.ID",EXTRA_ADMIN="civicconnect.maintenance.ADMIN";
    private String taskId;private boolean admin;private MaintenanceTask task;
    private TextView title,category,status,progressLabel,description,area,department,dates,visibility;
    private ProgressBar progress;private ImageView beforeImage,afterImage;
    private final ActivityResultLauncher<String> photoPicker=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{if(uri!=null)uploadCompletionPhoto(uri);});
    @Override protected void onCreate(Bundle state){super.onCreate(state);setContentView(R.layout.activity_maintenance_details);taskId=getIntent().getStringExtra(EXTRA_ID);admin=getIntent().getBooleanExtra(EXTRA_ADMIN,false)&&"admin".equals(RoleSession.roleFor(this,FirebaseAuth.getInstance().getCurrentUser()==null?"":FirebaseAuth.getInstance().getCurrentUser().getUid()));
        if(taskId==null||taskId.trim().isEmpty()){finish();return;}bind();findViewById(R.id.maintenanceDetailBack).setOnClickListener(v->finish());findViewById(R.id.maintenanceAdvance).setVisibility(admin?View.VISIBLE:View.GONE);findViewById(R.id.maintenancePublish).setVisibility(admin?View.VISIBLE:View.GONE);findViewById(R.id.maintenanceAddAfter).setVisibility(admin?View.VISIBLE:View.GONE);findViewById(R.id.maintenanceAddAfter).setOnClickListener(v->photoPicker.launch("image/*"));findViewById(R.id.maintenanceAdvance).setOnClickListener(v->advance());findViewById(R.id.maintenancePublish).setOnClickListener(v->togglePublication());load();}
    private void bind(){title=findViewById(R.id.maintenanceDetailTitle);category=findViewById(R.id.maintenanceDetailCategory);status=findViewById(R.id.maintenanceDetailStatus);progressLabel=findViewById(R.id.maintenanceDetailProgressLabel);progress=findViewById(R.id.maintenanceDetailProgress);description=findViewById(R.id.maintenanceDetailDescription);area=findViewById(R.id.maintenanceDetailArea);department=findViewById(R.id.maintenanceDetailDepartment);dates=findViewById(R.id.maintenanceDetailDates);visibility=findViewById(R.id.maintenanceDetailVisibility);beforeImage=findViewById(R.id.maintenanceBeforeImage);afterImage=findViewById(R.id.maintenanceAfterImage);}
    private void load(){FirebaseFirestore.getInstance().collection("PreventiveMaintenanceTasks").document(taskId).get(Source.SERVER).addOnSuccessListener(doc->{if(isFinishing())return;if(!doc.exists()||doc.getData()==null){Toast.makeText(this,"This maintenance update is unavailable.",Toast.LENGTH_LONG).show();finish();return;}task=MaintenanceTask.from(doc.getId(),doc.getData());if(!admin&&!task.published){Toast.makeText(this,"This maintenance update is not published.",Toast.LENGTH_LONG).show();finish();return;}render();}).addOnFailureListener(e->{Toast.makeText(this,"Could not load this maintenance update. Check connection and access.",Toast.LENGTH_LONG).show();finish();});}
    private void render(){title.setText(task.title);category.setText("CATEGORY  ·  "+task.category.toUpperCase(java.util.Locale.ROOT));status.setText(task.status.toUpperCase(java.util.Locale.ROOT));int level=MaintenanceTask.COMPLETED.equals(task.status)?3:MaintenanceTask.IN_PROGRESS.equals(task.status)?2:1;progress.setProgress(level);progressLabel.setText(level==3?"Planned  ·  In progress  ·  Completed":""+(level==2?"Planned  ·  In progress  ·  Next: Completed":"Planned  ·  Next: In progress  ·  Completed"));description.setText(task.description);area.setText("Affected area  ·  "+task.area);department.setText("Responsible department  ·  "+task.department);dates.setText("Scheduled  ·  "+date(task.scheduledDate)+"\nExpected completion  ·  "+date(task.expectedCompletionDate));visibility.setText(task.published?"Published for citizens":"Draft · visible to administrators only");findViewById(R.id.maintenanceAdvance).setEnabled(!MaintenanceTask.COMPLETED.equals(task.status));((com.google.android.material.button.MaterialButton)findViewById(R.id.maintenanceAdvance)).setText(MaintenanceTask.PLANNED.equals(task.status)?"Mark work in progress":MaintenanceTask.IN_PROGRESS.equals(task.status)?"Mark completed":"Work completed");((com.google.android.material.button.MaterialButton)findViewById(R.id.maintenancePublish)).setText(task.published?"Unpublish citizen update":"Publish update to citizens");loadPhoto(task.beforePhotoPath,beforeImage);loadPhoto(task.afterPhotoPath,afterImage);}
    private String date(long millis){return millis<=0?"Not scheduled":DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(millis));}
    private void loadPhoto(String path,ImageView image){if(path==null||path.isEmpty()){image.setImageResource(android.R.color.transparent);return;}try{FirebaseStorage.getInstance().getReference().child(path).getBytes(8L*1024L*1024L).addOnSuccessListener(bytes->{if(!isFinishing())image.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length));}).addOnFailureListener(e->image.setImageResource(android.R.color.transparent));}catch(Exception ignored){image.setImageResource(android.R.color.transparent);}}
    private void advance(){if(!admin||task==null)return;String next=MaintenanceTask.nextStatus(task.status);if(next.isEmpty())return;if(MaintenanceTask.COMPLETED.equals(next)&&task.afterPhotoPath.isEmpty()){Toast.makeText(this,"Add an after-work photo before marking the task completed.",Toast.LENGTH_LONG).show();return;}Map<String,Object> update=new HashMap<>();update.put("status",next);update.put("updatedBy",FirebaseAuth.getInstance().getCurrentUser().getUid());MaintenanceRepository.update(task.id,update,(ok,msg)->runOnUiThread(()->{Toast.makeText(this,msg,Toast.LENGTH_LONG).show();if(ok)load();}));}
    private void togglePublication(){if(!admin||task==null)return;boolean publish=!task.published;Map<String,Object> update=new HashMap<>();update.put("isPublished",publish);update.put("updatedBy",FirebaseAuth.getInstance().getCurrentUser().getUid());if(publish){update.put("publishedBy",FirebaseAuth.getInstance().getCurrentUser().getUid());update.put("publishedAt",System.currentTimeMillis());}MaintenanceRepository.update(task.id,update,(ok,msg)->runOnUiThread(()->{Toast.makeText(this,msg,Toast.LENGTH_LONG).show();if(ok)load();}));}
    private void uploadCompletionPhoto(Uri uri){if(!admin||task==null)return;findViewById(R.id.maintenanceAddAfter).setEnabled(false);MaintenanceRepository.uploadAfterPhoto(this,task.id,uri,(ok,msg)->runOnUiThread(()->{findViewById(R.id.maintenanceAddAfter).setEnabled(true);Toast.makeText(this,msg,Toast.LENGTH_LONG).show();if(ok)load();}));}
}
