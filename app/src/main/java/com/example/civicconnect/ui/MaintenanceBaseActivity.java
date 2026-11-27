package com.example.civicconnect.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.AccountProfileValidator;
import com.example.civicconnect.data.AdminClaimPolicy;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.MaintenanceRepository;
import com.example.civicconnect.data.MaintenanceTask;
import com.example.civicconnect.data.RoleSession;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Separate citizen/admin maintenance panel backed by the existing Firestore collection. */
public abstract class MaintenanceBaseActivity extends AppCompatActivity {
    private static final String[] CATEGORIES={"All categories","Roads","Garbage","Water","Streetlight","Drainage","Other"};
    private static final String[] DEPARTMENTS={"Roads Department","Sanitation Department","Water Supply Department","Electricity Department","Drainage Department","Municipal Services"};
    private static final long MAX_PHOTO_BYTES=8L*1024L*1024L;
    protected abstract boolean isAdminPanel();
    private boolean admin,loading,authorized;
    private FirebaseUser user;
    private ArrayList<MaintenanceTask> all=new ArrayList<>();
    private final ArrayList<MaintenanceTask> filtered=new ArrayList<>();
    private MaintenanceAdapter adapter;
    private TextView count,empty;
    private View progress;
    private AutoCompleteTextView categoryFilter;
    private TextInputEditText areaFilter;
    private Uri beforeUri,afterUri;
    private int photoTarget;
    private TextView photoNames;
    private long scheduledDate,expectedDate;
    private android.widget.Button scheduledButton,expectedButton;
    private final ActivityResultLauncher<String> imagePicker=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{if(uri==null)return;String type=getContentResolver().getType(uri);if(!isImage(type)||fileSize(uri)>=MAX_PHOTO_BYTES){Toast.makeText(this,"Choose a JPEG, PNG or WebP image smaller than 8 MiB.",Toast.LENGTH_LONG).show();return;}if(photoTarget==0)beforeUri=uri;else afterUri=uri;updatePhotoLabel();});

    @Override protected void onCreate(@Nullable Bundle savedInstanceState){super.onCreate(savedInstanceState);admin=isAdminPanel();if(FirebaseApp.getApps(this).isEmpty()){deny("Firebase is unavailable. Connect and sign in again.");return;}user=FirebaseAuth.getInstance().getCurrentUser();if(user==null){deny("Sign in to CivicConnect to access maintenance updates.");return;}setContentView(R.layout.activity_maintenance);
        findViewById(R.id.maintenanceBack).setOnClickListener(v->finish());findViewById(R.id.maintenanceAdd).setVisibility(admin?View.VISIBLE:View.GONE);findViewById(R.id.maintenanceAdd).setOnClickListener(v->showCreateForm(null));
        ((TextView)findViewById(R.id.maintenanceHeading)).setText(admin?"Maintenance command":"Maintenance updates");((TextView)findViewById(R.id.maintenanceIntro)).setText(admin?"Schedule, publish and track public works across the city.":"See verified public works, timelines and completion evidence in your area.");
        count=findViewById(R.id.maintenanceResultCount);empty=findViewById(R.id.maintenanceEmpty);progress=findViewById(R.id.maintenanceLoading);areaFilter=findViewById(R.id.maintenanceAreaFilter);categoryFilter=findViewById(R.id.maintenanceCategoryFilter);
        categoryFilter.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,CATEGORIES));categoryFilter.setText(CATEGORIES[0],false);categoryFilter.setOnItemClickListener((p,v,pos,id)->applyFilters());areaFilter.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){applyFilters();}public void afterTextChanged(Editable e){}});
        adapter=new MaintenanceAdapter(this::openDetails);RecyclerView list=findViewById(R.id.maintenanceList);list.setLayoutManager(new LinearLayoutManager(this));list.setAdapter(adapter);
        if(admin)verifyAdmin();else verifyCitizen();
    }

    private void verifyAdmin(){user.reload().addOnSuccessListener(v->{if(!user.isEmailVerified()){deny("Verify your email to use administrator maintenance tools.");return;}user.getIdToken(true).addOnSuccessListener(token->FirebaseFirestore.getInstance().collection("Users").document(user.getUid()).get(Source.SERVER).addOnSuccessListener(profile->{String role=profile.getString("role");if(!profile.exists()||!AccountProfileValidator.isValid(role,profile.getString("email"),user.getEmail())||!AdminClaimPolicy.isAdminAuthorized(role,user.isEmailVerified(),token.getClaims())){deny("Administrator maintenance access requires a trusted Firebase admin claim.");return;}RoleSession.save(this,user.getUid(),role);authorized=true;loadTasks();if(getIntent().hasExtra("prefillHotspotId"))showCreateForm(null);}).addOnFailureListener(e->deny("Could not verify administrator role. Check your connection."))).addOnFailureListener(e->deny("Could not refresh admin authorization."));}).addOnFailureListener(e->deny("Could not refresh account verification."));}
    private void verifyCitizen(){user.getIdToken(true).addOnSuccessListener(token->FirebaseFirestore.getInstance().collection("Users").document(user.getUid()).get(Source.SERVER).addOnSuccessListener(profile->{String role=profile.getString("role");if(!profile.exists()||!AccountProfileValidator.isValid(role,profile.getString("email"),user.getEmail())||!AdminClaimPolicy.isAuthorizedRole(role,token.getClaims())||!ComplaintWorkflow.CITIZEN.equals(role)){deny("Only authorized citizen accounts can view published maintenance.");return;}RoleSession.save(this,user.getUid(),role);authorized=true;loadTasks();}).addOnFailureListener(e->deny("Could not verify citizen role. Check your connection."))).addOnFailureListener(e->deny("Could not refresh your Firebase session."));}
    private void loadTasks(){if(loading)return;loading=true;progress.setVisibility(View.VISIBLE);MaintenanceRepository.read(admin,data->{loading=false;all=new ArrayList<>(data);progress.setVisibility(View.GONE);applyFilters();},message->{loading=false;progress.setVisibility(View.GONE);count.setText(message);empty.setText(message);empty.setVisibility(View.VISIBLE);});}
    private void applyFilters(){if(adapter==null)return;String area=areaFilter.getText()==null?"":areaFilter.getText().toString().trim().toLowerCase(Locale.ROOT);String category=categoryFilter.getText()==null?"All categories":categoryFilter.getText().toString();filtered.clear();for(MaintenanceTask task:all){if(!area.isEmpty()&&!task.area.toLowerCase(Locale.ROOT).contains(area))continue;if(!"All categories".equals(category)&&!category.equalsIgnoreCase(task.category))continue;filtered.add(task);}adapter.replace(filtered);count.setText(filtered.size()+" maintenance update"+(filtered.size()==1?"":"s")+(admin?" · all visibility states":" · published"));empty.setVisibility(filtered.isEmpty()?View.VISIBLE:View.GONE);}
    private void openDetails(MaintenanceTask task){Intent i=new Intent(this,MaintenanceDetailsActivity.class);i.putExtra(MaintenanceDetailsActivity.EXTRA_ID,task.id);i.putExtra(MaintenanceDetailsActivity.EXTRA_ADMIN,admin);startActivity(i);}
    private void deny(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();startActivity(new Intent(this,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NEW_TASK));finish();}

    private void showCreateForm(@Nullable MaintenanceTask hotspot){
        if(!admin)return;View form=getLayoutInflater().inflate(R.layout.dialog_maintenance_create,null,false);TextInputEditText title=form.findViewById(R.id.taskTitle),description=form.findViewById(R.id.taskDescription),area=form.findViewById(R.id.taskArea);AutoCompleteTextView category=form.findViewById(R.id.taskCategory),department=form.findViewById(R.id.taskDepartment);category.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new String[]{"Roads","Garbage","Water","Streetlight","Drainage","Other"}));department.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,DEPARTMENTS));
        scheduledDate=0;expectedDate=0;beforeUri=null;afterUri=null;photoNames=form.findViewById(R.id.taskPhotoNames);scheduledButton=form.findViewById(R.id.taskScheduledDate);expectedButton=form.findViewById(R.id.taskExpectedDate);scheduledButton.setOnClickListener(v->pickDate(false));expectedButton.setOnClickListener(v->pickDate(true));form.findViewById(R.id.taskBeforePhoto).setOnClickListener(v->{photoTarget=0;imagePicker.launch("image/*");});form.findViewById(R.id.taskAfterPhoto).setOnClickListener(v->{photoTarget=1;imagePicker.launch("image/*");});
        String preTitle=getIntent().getStringExtra("prefillTitle"),preArea=getIntent().getStringExtra("prefillArea"),preCategory=getIntent().getStringExtra("prefillCategory");if(preTitle!=null)title.setText(preTitle);if(preArea!=null)area.setText(preArea);if(preCategory!=null)category.setText(preCategory,false);if(hotspot!=null){area.setText(hotspot.area);category.setText(hotspot.category,false);}
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("New preventive task").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Save draft",null).create();dialog.setOnShowListener(v->dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{MaintenanceTask task=new MaintenanceTask();task.id=UUID.randomUUID().toString();task.title=text(title);task.description=text(description);task.area=text(area);task.category=category.getText().toString().trim();task.department=department.getText().toString().trim();task.status=MaintenanceTask.PLANNED;task.published=false;task.createdBy=user.getUid();task.scheduledDate=scheduledDate;task.expectedCompletionDate=expectedDate;if(hotspot!=null){task.latitude=hotspot.latitude;task.longitude=hotspot.longitude;task.hotspotId=hotspot.id;}else{task.latitude=getIntent().getDoubleExtra("prefillLatitude",0);task.longitude=getIntent().getDoubleExtra("prefillLongitude",0);task.hotspotId=getIntent().getStringExtra("prefillHotspotId");if(task.hotspotId==null)task.hotspotId="";}if(!task.isValid()){Toast.makeText(this,"Complete each field and choose valid schedule dates.",Toast.LENGTH_LONG).show();return;}dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.setTitle("Uploading task and evidence…");MaintenanceRepository.create(this,task,beforeUri,afterUri,(ok,message)->runOnUiThread(()->{if(isFinishing())return;Toast.makeText(this,message,Toast.LENGTH_LONG).show();if(ok){dialog.dismiss();loadTasks();openDetails(task);}else{dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setEnabled(true);dialog.setTitle("New preventive task");}}));}));dialog.show();}
    private String text(TextInputEditText v){return v.getText()==null?"":v.getText().toString().trim();}
    private void pickDate(boolean due){Calendar c=Calendar.getInstance();long current=due&&scheduledDate>0?scheduledDate:System.currentTimeMillis();c.setTimeInMillis(current);DatePickerDialog picker=new DatePickerDialog(this,(view,y,m,d)->{Calendar chosen=Calendar.getInstance();chosen.set(y,m,d,12,0,0);chosen.set(Calendar.MILLISECOND,0);long stamp=chosen.getTimeInMillis();if(due){expectedDate=stamp;expectedButton.setText("Target · "+DateFormat.getDateInstance(DateFormat.MEDIUM).format(chosen.getTime()));}else{scheduledDate=stamp;scheduledButton.setText("Start · "+DateFormat.getDateInstance(DateFormat.MEDIUM).format(chosen.getTime()));if(expectedDate>0&&expectedDate<scheduledDate){expectedDate=0;expectedButton.setText("Expected completion");}}},c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH));picker.getDatePicker().setMinDate(due&&scheduledDate>0?scheduledDate:System.currentTimeMillis());picker.show();}
    private void updatePhotoLabel(){String a=beforeUri==null?"Before photo not selected":"Before photo ready";String b=afterUri==null?"After photo not selected":"After photo ready";if(photoNames!=null)photoNames.setText(a+"  ·  "+b);}
    private boolean isImage(String mime){return "image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime);}
    private long fileSize(Uri uri){try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){if(cursor!=null&&cursor.moveToFirst()){int i=cursor.getColumnIndex(OpenableColumns.SIZE);if(i>=0)return cursor.getLong(i);}}catch(Exception ignored){}return 0;}
    @Override protected void onResume(){super.onResume();if(authorized&&adapter!=null&&user!=null)loadTasks();}
}
