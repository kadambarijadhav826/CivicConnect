package com.example.civicconnect.ui;

import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintDepartments;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import com.example.civicconnect.data.ComplaintEscalationPolicy;
import com.example.civicconnect.data.LocalStore;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.RoleRouter;
import com.example.civicconnect.data.RoleSession;
import com.example.civicconnect.data.AccountProfileValidator;
import com.example.civicconnect.data.AdminClaimPolicy;
import com.example.civicconnect.data.CitizenFeedback;
import com.example.civicconnect.data.FeedbackPolicy;
import com.example.civicconnect.data.FeedbackRepository;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Displays the locally persisted version of a complaint, including unsynced reports. */
public class ComplaintDetailsActivity extends AppCompatActivity {
    public static final String EXTRA_COMPLAINT_ID = "com.example.civicconnect.extra.COMPLAINT_ID";
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout photoGallery, history;
    private android.view.View feedbackCard;
    private TextView feedbackSummary;
    private com.google.android.material.button.MaterialButton feedbackButton;
    private TextView title, complaintId, status, category, description, severity, priorityReason,
            department, departmentAudit, address, coordinates, created, syncStatus, rejectionReason,
            resolutionRemarks;
    private Complaint complaint;
    private String viewerRole="",viewerUid="";
    private boolean statusUpdateInProgress;

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_complaint_details);
        setTitle("Complaint details");
        bindViews();
        findViewById(R.id.detailBack).setOnClickListener(v -> finish());
        String id = getIntent().getStringExtra(EXTRA_COMPLAINT_ID);
        if (id == null || id.trim().isEmpty()) {
            showMissingComplaint();
            return;
        }
        if(FirebaseApp.getApps(this).isEmpty()){
            requireAuthentication("Firebase is unavailable. Connect to the internet and sign in to view reports.");return;
        }
        com.google.firebase.auth.FirebaseUser firebaseUser;
        try{firebaseUser=FirebaseAuth.getInstance().getCurrentUser();}catch(IllegalStateException ignored){firebaseUser=null;}
        if(firebaseUser==null){requireAuthentication("Connect to the internet and sign in before viewing reports.");return;}
        final com.google.firebase.auth.FirebaseUser activeUser=firebaseUser;
        String uid=activeUser.getUid();
        String authEmail=activeUser.getEmail();
        String role=RoleSession.roleFor(this,uid);
        viewerRole=role;viewerUid=uid;
        if(!RoleRouter.canUseOperations(role)&&!ComplaintWorkflow.CITIZEN.equals(role)){showUnauthorized();return;}
        if(ComplaintWorkflow.CITIZEN.equals(role)){
            FirebaseFirestore.getInstance().collection("Complaints").document(id).get(Source.SERVER)
                    .addOnSuccessListener(doc->{
                        if(doc.exists()&&uid.equals(doc.getString("userId"))){
                            Complaint fresh=Complaint.fromMap(doc.getData());fresh.id=doc.getId();persistAndRender(fresh,id,role,uid);
                        }else loadLocal(id,uid,role);
                    }).addOnFailureListener(error->loadLocal(id,uid,role));
            return;
        }
        if(ComplaintWorkflow.ADMIN.equals(role)){
            activeUser.reload().addOnSuccessListener(unused->{
                if(!activeUser.isEmailVerified()){showUnauthorized();return;}
                activeUser.getIdToken(true).addOnSuccessListener(token->{
                    if(!AdminClaimPolicy.isAdminAuthorized(role,activeUser.isEmailVerified(),token.getClaims())){showUnauthorized();return;}
                    loadOperationsComplaint(id,uid,role,authEmail);
                }).addOnFailureListener(error->showUnauthorized());
            }).addOnFailureListener(error->showUnauthorized());
            return;
        }
        loadOperationsComplaint(id,uid,role,authEmail);
    }

    private void loadOperationsComplaint(String id,String uid,String role,String authEmail){
        FirebaseFirestore.getInstance().collection("Users").document(uid).get(Source.SERVER)
                .addOnSuccessListener(profile->{
                    String actualRole=profile.getString("role");
                    if(!profile.exists()||!AccountProfileValidator.isValid(actualRole,profile.getString("email"),authEmail)||!role.equals(actualRole)||!RoleRouter.canUseOperations(actualRole)){showUnauthorized();return;}
                    FirebaseFirestore.getInstance().collection("Complaints").document(id).get(Source.SERVER)
                            .addOnSuccessListener(doc->{
                                if(!doc.exists()){showMissingComplaint();return;}
                                Complaint fresh=Complaint.fromMap(doc.getData());fresh.id=doc.getId();
                                if(ComplaintWorkflow.FIELD_OFFICER.equals(actualRole)&&!uid.equals(fresh.assignedOfficerUid)){showUnauthorized();return;}
                                persistAndRender(fresh,id,role,uid);
                            }).addOnFailureListener(error->showUnauthorized());
                }).addOnFailureListener(error->showUnauthorized());
    }

    private void loadLocal(String id,String uid,String role){
        io.execute(()->{
            LocalStore store=new LocalStore(getApplicationContext());
            Complaint found=ComplaintWorkflow.CITIZEN.equals(role)?store.getById(id,uid):store.getById(id);
            if(found!=null&&ComplaintWorkflow.FIELD_OFFICER.equals(role)&&!uid.equals(found.assignedOfficerUid))found=null;
            final Complaint loaded=found;
            main.post(()->{if(isFinishing()||isDestroyed())return;if(loaded==null)showMissingComplaint();else showComplaint(loaded,id,role,uid);});
        });
    }

    private void persistAndRender(Complaint value,String id,String role,String uid){
        io.execute(()->{new LocalStore(getApplicationContext()).saveSynced(value);main.post(()->{if(!isFinishing()&&!isDestroyed())showComplaint(value,id,role,uid);});});
    }

    private void showComplaint(Complaint value,String id,String role,String uid){viewerRole=role;viewerUid=uid;render(value);loadHistory(id,role,uid,value);}

    private void bindViews() {
        photoGallery = findViewById(R.id.complaintPhotoGallery);
        title = findViewById(R.id.detailTitle);
        complaintId = findViewById(R.id.detailComplaintId);
        status = findViewById(R.id.detailStatus);
        category = findViewById(R.id.detailCategory);
        description = findViewById(R.id.detailDescription);
        severity = findViewById(R.id.detailSeverity);
        priorityReason = findViewById(R.id.detailPriorityReason);
        department = findViewById(R.id.detailDepartment);
        departmentAudit = findViewById(R.id.detailDepartmentAudit);
        address = findViewById(R.id.detailAddress);
        coordinates = findViewById(R.id.detailCoordinates);
        created = findViewById(R.id.detailCreated);
        syncStatus = findViewById(R.id.detailSyncStatus);
        rejectionReason = findViewById(R.id.detailRejectionReason);
        resolutionRemarks = findViewById(R.id.detailResolutionRemarks);
        history = findViewById(R.id.detailHistory);
        feedbackCard=findViewById(R.id.citizenFeedbackCard);
        feedbackSummary=findViewById(R.id.detailFeedbackSummary);
        feedbackButton=findViewById(R.id.detailFeedbackButton);
    }

    private void render(Complaint value) {
        complaint = value;
        title.setText(value.title.isEmpty() ? "Civic complaint" : value.title);
        complaintId.setText("Complaint ID · " + value.id);
        status.setText("●  " + ComplaintWorkflow.displayStatus(display(value.status, "Submitted")));
        category.setText(display(value.category, "Other"));
        ((ImageView)findViewById(R.id.detailCategoryIcon)).setImageResource(categoryIcon(value.category));
        ((ImageView)findViewById(R.id.detailCategoryIcon)).setColorFilter(android.graphics.Color.rgb(23,42,70));
        description.setText(display(value.description, "No description provided."));
        ComplaintPriorityEngine.Assessment assessed=ComplaintPriorityEngine.assess(value);
        String currentPriority=validPriority(value.priority)?value.priority:assessed.priority;
        String reason=value.priorityReason==null||value.priorityReason.trim().isEmpty()?assessed.reason:value.priorityReason;
        boolean overridden="admin_override".equals(value.prioritySource);
        severity.setText(currentPriority+" PRIORITY  ·  "+(overridden?"ADMIN OVERRIDE":"RULE-BASED"));
        int priorityColor=ComplaintPriorityEngine.HIGH.equals(currentPriority)?R.color.report_gold:
                ComplaintPriorityEngine.MEDIUM.equals(currentPriority)?R.color.report_sky:R.color.report_ice;
        severity.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(priorityColor)));
        if(overridden&&value.priorityUpdatedAt>0)reason+="\nOverride recorded · "+android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(value.priorityUpdatedAt))+" · "+android.text.format.DateFormat.getTimeFormat(this).format(new Date(value.priorityUpdatedAt));
        priorityReason.setText(reason);
        long escalationDeadline=value.resolutionDeadlineAt>0?value.resolutionDeadlineAt:
                ComplaintEscalationPolicy.deadline(value.createdAt,currentPriority,24,48,72);
        String escalationState=ComplaintEscalationPolicy.state(value.status,currentPriority,value.escalationStatus,escalationDeadline,System.currentTimeMillis(),6);
        TextView escalation=findViewById(R.id.detailEscalation);
        escalation.setText((value.escalationLevel>0?"Escalation level "+value.escalationLevel+"  ·  ":"")+escalationState+"  ·  "+ComplaintEscalationPolicy.remaining(escalationDeadline,escalationState,System.currentTimeMillis())
                +(value.resolutionDeadlineAt>0?"":"\nProjected from priority. Automatic escalation requires the server function."));
        escalation.setVisibility(ComplaintWorkflow.CITIZEN.equals(viewerRole)||RoleRouter.canUseOperations(viewerRole)?View.VISIBLE:View.GONE);
        department.setText(display(value.department, "Not assigned"));
        departmentAudit.setText(value.department.isEmpty()?"Select the team responsible for this report":departmentAudit(value));
        ((ImageView)findViewById(R.id.detailDepartmentIcon)).setImageResource(departmentIcon(value.department));
        rejectionReason.setText("Rejection reason  ·  "+display(value.rejectionReason,"None"));
        resolutionRemarks.setText("Resolution remarks  ·  "+display(value.resolutionRemarks,"None yet"));
        address.setText("Location  ·  " + display(value.address, "Address not available"));
        coordinates.setText("GPS  ·  " + String.format(java.util.Locale.getDefault(), "%.6f, %.6f", value.latitude, value.longitude));
        created.setText(value.createdAt > 0 ? "Reported  ·  " + android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(value.createdAt))
                + " · " + android.text.format.DateFormat.getTimeFormat(this).format(new Date(value.createdAt)) : "Date not available");
        syncStatus.setText(syncLabel(value));
        bindCitizenFeedback(value);
        findViewById(R.id.openMap).setOnClickListener(v -> openMap(value));
        boolean hasLocation = value.latitude != 0 || value.longitude != 0;
        findViewById(R.id.openMap).setVisibility(hasLocation ? View.VISIBLE : View.GONE);
        loadPhoto(value);
        View updateStatus=findViewById(R.id.adminUpdateStatus);
        boolean canManage=ComplaintWorkflow.ADMIN.equals(viewerRole)&&!ComplaintWorkflow.adminStatusActions(value.status).isEmpty();
        updateStatus.setVisibility(canManage?View.VISIBLE:View.GONE);
        updateStatus.setEnabled(!statusUpdateInProgress);
        updateStatus.setOnClickListener(v->showAdminStatusPicker());
        View assignDepartment=findViewById(R.id.adminAssignDepartment);
        boolean canAssign=ComplaintWorkflow.ADMIN.equals(viewerRole);
        assignDepartment.setVisibility(canAssign?View.VISIBLE:View.GONE);
        assignDepartment.setEnabled(canAssign&&!statusUpdateInProgress);
        ((com.google.android.material.button.MaterialButton)assignDepartment).setText(value.department.isEmpty()?"Assign Department":"Change Department");
        assignDepartment.setOnClickListener(v->showDepartmentPicker());
        View overridePriority=findViewById(R.id.adminOverridePriority);
        overridePriority.setVisibility(canAssign?View.VISIBLE:View.GONE);
        overridePriority.setEnabled(canAssign&&!statusUpdateInProgress);
        overridePriority.setOnClickListener(v->showPriorityOverrideDialog());
    }

    private void bindCitizenFeedback(Complaint value){
        boolean eligible=ComplaintWorkflow.CITIZEN.equals(viewerRole)&&viewerUid.equals(value.userId)
                &&ComplaintWorkflow.RESOLVED.equals(value.status);
        feedbackCard.setVisibility(eligible?View.VISIBLE:View.GONE);
        if(!eligible)return;
        feedbackSummary.setText("Checking whether you have already rated this resolved report…");
        feedbackButton.setText("Loading feedback…");feedbackButton.setEnabled(false);feedbackButton.setOnClickListener(null);
        new FeedbackRepository().get(value.id,(feedback,error)->{
            if(isFinishing()||isDestroyed()||complaint==null||!complaint.id.equals(value.id))return;
            if(error!=null){
                feedbackSummary.setText("Feedback could not be loaded. Check your connection, then retry.");
                feedbackButton.setText("Retry");feedbackButton.setEnabled(true);feedbackButton.setOnClickListener(v->bindCitizenFeedback(value));return;
            }
            if(feedback!=null){
                feedbackSummary.setText(renderFeedback(feedback));feedbackButton.setText("Feedback submitted");feedbackButton.setEnabled(false);feedbackButton.setOnClickListener(null);
            }else{
                feedbackSummary.setText("Your complaint is resolved. Tell us how the service went.");
                feedbackButton.setText("Rate your experience");feedbackButton.setEnabled(true);feedbackButton.setOnClickListener(v->showFeedbackDialog(value));
            }
        });
    }

    private String renderFeedback(CitizenFeedback feedback){
        StringBuilder text=new StringBuilder("Your rating  ·  ").append("★ ").append(feedback.rating).append(" / 5");
        if(!feedback.satisfaction.isEmpty())text.append("\nSatisfaction  ·  ").append(feedback.satisfaction);
        if(!feedback.comment.isEmpty())text.append("\n\u201c").append(feedback.comment).append("\u201d");
        if(feedback.submittedAt>0)text.append("\nSubmitted  ·  ").append(android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(feedback.submittedAt)));
        return text.toString();
    }

    private void showFeedbackDialog(Complaint value){
        if(!FeedbackPolicy.canSubmit(value,viewerUid,viewerRole)){
            Toast.makeText(this,"Only the citizen who owns a resolved complaint can submit feedback.",Toast.LENGTH_LONG).show();return;
        }
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),0);
        TextView guidance=new TextView(this);guidance.setText("Your rating helps the city understand service quality. Feedback can be submitted once for this complaint.");guidance.setTextColor(getColor(R.color.report_muted));guidance.setTextSize(14);guidance.setLineSpacing(dp(2),1f);content.addView(guidance);
        android.widget.RatingBar rating=new android.widget.RatingBar(this);rating.setNumStars(5);rating.setStepSize(1f);rating.setRating(0f);rating.setIsIndicator(false);LinearLayout.LayoutParams ratingParams=new LinearLayout.LayoutParams(-2,dp(52));ratingParams.gravity=Gravity.CENTER_HORIZONTAL;ratingParams.topMargin=dp(10);content.addView(rating,ratingParams);
        TextInputEditText commentInput=new TextInputEditText(this);commentInput.setHint("Optional comment (up to 1,000 characters)");commentInput.setMinLines(2);commentInput.setMaxLines(5);commentInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);content.addView(commentInput);
        TextView satisfactionLabel=new TextView(this);satisfactionLabel.setText("Optional service satisfaction");satisfactionLabel.setTextColor(getColor(R.color.report_navy));satisfactionLabel.setTextSize(14);LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,-2);labelParams.topMargin=dp(12);content.addView(satisfactionLabel,labelParams);
        android.widget.Spinner satisfaction=new android.widget.Spinner(this);String[] responses={"Prefer not to say","Very satisfied","Satisfied","Neutral","Dissatisfied","Very dissatisfied"};satisfaction.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,responses));content.addView(satisfaction);
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Rate your experience").setView(content).setNegativeButton("Cancel",null).setPositiveButton("Submit feedback",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            int stars=Math.round(rating.getRating());String comment=commentInput.getText()==null?"":commentInput.getText().toString().trim();String response=String.valueOf(satisfaction.getSelectedItem());
            if(!FeedbackPolicy.isValid(stars,comment,"Prefer not to say".equals(response)?"":response)){commentInput.setError(comment.length()>1000?"Keep comments within 1,000 characters.":null);Toast.makeText(this,"Choose a star rating from 1 to 5.",Toast.LENGTH_SHORT).show();return;}
            button.setEnabled(false);feedbackButton.setEnabled(false);((android.widget.Button)button).setText("Submitting…");
            try{new FeedbackRepository().submit(value,viewerUid,stars,comment,response).addOnSuccessListener(unused->{
                if(isFinishing()||isDestroyed())return;dialog.dismiss();Toast.makeText(this,"Thank you. Your feedback was saved.",Toast.LENGTH_LONG).show();bindCitizenFeedback(value);
            }).addOnFailureListener(error->{
                if(isFinishing()||isDestroyed())return;button.setEnabled(true);((android.widget.Button)button).setText("Submit feedback");feedbackButton.setEnabled(true);
                String message=error.getLocalizedMessage();Toast.makeText(this,message!=null&&message.toLowerCase(java.util.Locale.ROOT).contains("already")?"Feedback was already submitted for this complaint.":"Feedback was not saved. Check your connection and try again.",Toast.LENGTH_LONG).show();bindCitizenFeedback(value);
            });}catch(RuntimeException error){button.setEnabled(true);feedbackButton.setEnabled(true);((android.widget.Button)button).setText("Submit feedback");Toast.makeText(this,error.getMessage()==null?"Feedback could not be submitted.":error.getMessage(),Toast.LENGTH_LONG).show();}
        }));dialog.show();
    }

    private boolean validPriority(String value){return ComplaintPriorityEngine.HIGH.equals(value)||ComplaintPriorityEngine.MEDIUM.equals(value)||ComplaintPriorityEngine.LOW.equals(value);}

    private void showPriorityOverrideDialog(){
        if(!ComplaintWorkflow.ADMIN.equals(viewerRole)||complaint==null||statusUpdateInProgress)return;
        String[] choices={ComplaintPriorityEngine.HIGH,ComplaintPriorityEngine.MEDIUM,ComplaintPriorityEngine.LOW};
        ComplaintPriorityEngine.Assessment assessment=ComplaintPriorityEngine.assess(complaint);
        String selected=validPriority(complaint.priority)?complaint.priority:assessment.priority;
        android.widget.LinearLayout content=new android.widget.LinearLayout(this);content.setOrientation(android.widget.LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),0);
        android.widget.RadioGroup group=new android.widget.RadioGroup(this);group.setOrientation(android.widget.RadioGroup.VERTICAL);
        for(String choice:choices){android.widget.RadioButton button=new android.widget.RadioButton(this);button.setId(View.generateViewId());button.setText(choice+" priority");button.setTag(choice);button.setTextColor(getColor(R.color.report_navy));group.addView(button);if(choice.equals(selected))button.setChecked(true);}
        android.widget.TextView prompt=new android.widget.TextView(this);prompt.setText("Enter why the rule-based assessment should be changed.");prompt.setTextColor(getColor(R.color.report_muted));prompt.setTextSize(14);android.widget.LinearLayout.LayoutParams promptParams=new android.widget.LinearLayout.LayoutParams(-1,-2);promptParams.topMargin=dp(10);content.addView(prompt,promptParams);
        TextInputEditText reasonInput=new TextInputEditText(this);reasonInput.setHint("Override reason (at least 5 characters)");reasonInput.setMinLines(2);reasonInput.setMaxLines(4);reasonInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);content.addView(group);content.addView(reasonInput);
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Override complaint priority").setView(content)
                .setNegativeButton("Cancel",null).setPositiveButton("Save override",null).create();
        dialog.setOnShowListener(ignored->dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int checked=group.getCheckedRadioButtonId();String value="";
            if(checked!=-1){android.widget.RadioButton radio=group.findViewById(checked);if(radio!=null&&radio.getTag()!=null)value=String.valueOf(radio.getTag());}
            String note=reasonInput.getText()==null?"":reasonInput.getText().toString().trim();
            if(!ComplaintPriorityEngine.isValidOverride(value,note)){reasonInput.setError("Choose a priority and enter a 5–300 character reason.");return;}
            savePriorityOverride(value,note);dialog.dismiss();
        }));dialog.show();
    }

    private void savePriorityOverride(String next,String reason){
        if(!ComplaintWorkflow.ADMIN.equals(viewerRole)||complaint==null||statusUpdateInProgress)return;
        if(!ComplaintPriorityEngine.isValidOverride(next,reason)){Toast.makeText(this,"Choose a priority and enter a valid override reason.",Toast.LENGTH_LONG).show();return;}
        com.google.firebase.auth.FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!viewerUid.equals(user.getUid())){showUnauthorized();return;}
        statusUpdateInProgress=true;findViewById(R.id.adminOverridePriority).setEnabled(false);
        long now=System.currentTimeMillis();Map<String,Object> updates=new HashMap<>();
        updates.put("priority",next);updates.put("priorityReason",reason);updates.put("prioritySource","admin_override");
        updates.put("priorityUpdatedBy",viewerUid);updates.put("priorityUpdatedAt",now);updates.put("updatedAt",now);
        FirebaseFirestore.getInstance().collection("Complaints").document(complaint.id).update(updates)
                .addOnSuccessListener(unused->{
                    complaint.priority=next;complaint.priorityReason=reason;complaint.prioritySource="admin_override";complaint.priorityUpdatedBy=viewerUid;complaint.priorityUpdatedAt=now;complaint.updatedAt=now;
                    statusUpdateInProgress=false;setResult(RESULT_OK);render(complaint);
                    io.execute(()->new LocalStore(getApplicationContext()).saveSynced(complaint));
                    Toast.makeText(this,"Priority override saved.",Toast.LENGTH_LONG).show();
                }).addOnFailureListener(error->{
                    statusUpdateInProgress=false;findViewById(R.id.adminOverridePriority).setEnabled(true);
                    String message=error.getLocalizedMessage();Toast.makeText(this,"Priority override failed. No change was saved. "+(message==null?"Check Admin access and your connection.":message),Toast.LENGTH_LONG).show();
                });
    }

    private String departmentAudit(Complaint value){
        String admin=value.assignedAdminUid.isEmpty()?"Admin UID unavailable":("Assigned by admin · "+value.assignedAdminUid);
        if(value.departmentAssignedAt>0)admin+=" · "+android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(value.departmentAssignedAt))+" "+android.text.format.DateFormat.getTimeFormat(this).format(new Date(value.departmentAssignedAt));
        return admin;
    }

    private int departmentIcon(String name){
        if("Road Maintenance".equals(name))return R.drawable.ic_report_roads;
        if("Water Supply".equals(name))return R.drawable.ic_report_water;
        if("Electricity".equals(name))return R.drawable.ic_report_light;
        if("Sanitation".equals(name))return R.drawable.ic_report_garbage;
        return R.drawable.ic_report_other;
    }

    private void showDepartmentPicker(){
        if(!ComplaintWorkflow.ADMIN.equals(viewerRole)||complaint==null||statusUpdateInProgress)return;
        String[] choices=ComplaintDepartments.OPTIONS.toArray(new String[0]);
        new MaterialAlertDialogBuilder(this).setTitle("Assign responsible department")
                .setItems(choices,(dialog,index)->assignDepartment(choices[index])).setNegativeButton("Cancel",null).show();
    }

    private void assignDepartment(String departmentName){
        if(!ComplaintWorkflow.ADMIN.equals(viewerRole)||complaint==null||statusUpdateInProgress)return;
        if(!ComplaintDepartments.isSupported(departmentName)){Toast.makeText(this,"Select a supported department.",Toast.LENGTH_LONG).show();return;}
        if(departmentName.equals(complaint.department)){Toast.makeText(this,"This complaint is already assigned to "+departmentName+".",Toast.LENGTH_SHORT).show();return;}
        com.google.firebase.auth.FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!viewerUid.equals(user.getUid())){showUnauthorized();return;}
        statusUpdateInProgress=true;findViewById(R.id.adminAssignDepartment).setEnabled(false);
        long assignedAt=System.currentTimeMillis();Map<String,Object> updates=new HashMap<>();
        updates.put("assignedDepartment",departmentName);updates.put("assignedAdminUid",viewerUid);
        updates.put("departmentAssignedAt",assignedAt);updates.put("updatedAt",assignedAt);
        FirebaseFirestore db=FirebaseFirestore.getInstance();
        com.google.firebase.firestore.DocumentReference complaintRef=db.collection("Complaints").document(complaint.id);
        com.google.firebase.firestore.DocumentReference notificationRef=db.collection("Notifications").document();
        Map<String,Object> notification=com.example.civicconnect.data.CivicNotification.forDepartmentChange(
                notificationRef.getId(),complaint,user.getUid(),departmentName,assignedAt);
        WriteBatch batch=db.batch();batch.update(complaintRef,updates);batch.set(notificationRef,notification);
        batch.commit()
                .addOnSuccessListener(unused->{
                    complaint.department=departmentName;complaint.assignedAdminUid=viewerUid;complaint.departmentAssignedAt=assignedAt;complaint.updatedAt=assignedAt;
                    statusUpdateInProgress=false;setResult(RESULT_OK);render(complaint);
                    io.execute(()->new LocalStore(getApplicationContext()).saveSynced(complaint));
                    Toast.makeText(this,"Assigned to "+departmentName+".",Toast.LENGTH_LONG).show();
                }).addOnFailureListener(error->{
                    statusUpdateInProgress=false;findViewById(R.id.adminAssignDepartment).setEnabled(true);
                    String detail=error.getLocalizedMessage();Toast.makeText(this,"Department assignment failed. No change was saved. "+(detail==null?"Check admin access and connection.":detail),Toast.LENGTH_LONG).show();
                });
    }

    private void showAdminStatusPicker(){
        if(!ComplaintWorkflow.ADMIN.equals(viewerRole)||complaint==null||statusUpdateInProgress)return;
        java.util.List<String> choices=ComplaintWorkflow.adminStatusActions(complaint.status);
        if(choices.isEmpty()){Toast.makeText(this,"This complaint has no available status changes.",Toast.LENGTH_SHORT).show();return;}
        String[] labels=new String[choices.size()];for(int i=0;i<choices.size();i++)labels[i]=choices.get(i);
        new MaterialAlertDialogBuilder(this).setTitle("Update complaint status")
                .setItems(labels,(dialog,index)->requestAdminStatus(choices.get(index))).setNegativeButton("Cancel",null).show();
    }

    private void requestAdminStatus(String next){
        boolean needsNote=ComplaintWorkflow.REJECTED.equals(next)||ComplaintWorkflow.RESOLVED.equals(next);
        if(!needsNote){commitAdminStatus(next,"");return;}
        TextInputEditText input=new TextInputEditText(this);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);input.setMinLines(2);input.setHint(ComplaintWorkflow.REJECTED.equals(next)?"Required rejection reason":"Required resolution remarks");
        new MaterialAlertDialogBuilder(this).setTitle(ComplaintWorkflow.REJECTED.equals(next)?"Reason for rejection":"Resolution remarks")
                .setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
                    String note=input.getText()==null?"":input.getText().toString().trim();
                    if(!ComplaintWorkflow.canAdminSetStatus(complaint.status,next,note)){
                        Toast.makeText(this,ComplaintWorkflow.REJECTED.equals(next)?"Enter a rejection reason before continuing.":"Enter resolution remarks before continuing.",Toast.LENGTH_LONG).show();return;
                    }
                    commitAdminStatus(next,note);
                }).show();
    }

    private void commitAdminStatus(String next,String note){
        if(!ComplaintWorkflow.ADMIN.equals(viewerRole)||complaint==null||statusUpdateInProgress)return;
        if(!ComplaintWorkflow.canAdminSetStatus(complaint.status,next,note)){
            Toast.makeText(this,"That status transition is not allowed.",Toast.LENGTH_LONG).show();return;
        }
        statusUpdateInProgress=true;View action=findViewById(R.id.adminUpdateStatus);action.setEnabled(false);
        com.google.firebase.auth.FirebaseUser user=FirebaseAuth.getInstance().getCurrentUser();
        if(user==null||!viewerUid.equals(user.getUid())){statusUpdateInProgress=false;action.setEnabled(true);showUnauthorized();return;}
        Map<String,Object> updates=new HashMap<>();updates.put("currentStatus",next);updates.put("updatedAt",System.currentTimeMillis());
        if(ComplaintWorkflow.REJECTED.equals(next))updates.put("rejectionReason",note);
        if(ComplaintWorkflow.RESOLVED.equals(next))updates.put("resolutionRemarks",note);
        Map<String,Object> event=com.example.civicconnect.data.ComplaintRepository.history(complaint.id,complaint.status,next,viewerUid,note);
        event.put("actorEmail",user.getEmail()==null?"":user.getEmail());event.put("actorRole",ComplaintWorkflow.ADMIN);
        FirebaseFirestore db=FirebaseFirestore.getInstance();
        WriteBatch batch=db.batch();
        batch.update(db.collection("Complaints").document(complaint.id),updates);
        batch.set(db.collection("ComplaintStatusHistory").document(),event);
        com.google.firebase.firestore.DocumentReference notificationRef=db.collection("Notifications").document();
        batch.set(notificationRef,com.example.civicconnect.data.CivicNotification.forStatusChange(
                notificationRef.getId(),complaint,user.getUid(),next,System.currentTimeMillis()));
        batch.commit().addOnSuccessListener(unused->{
            complaint.status=next;complaint.updatedAt=System.currentTimeMillis();
            if(ComplaintWorkflow.REJECTED.equals(next))complaint.rejectionReason=note;
            if(ComplaintWorkflow.RESOLVED.equals(next))complaint.resolutionRemarks=note;
            statusUpdateInProgress=false;setResult(RESULT_OK);render(complaint);loadHistory(complaint.id,viewerRole,viewerUid,complaint);
            Toast.makeText(this,"Complaint status updated and history recorded.",Toast.LENGTH_LONG).show();
        }).addOnFailureListener(error->{
            statusUpdateInProgress=false;action.setEnabled(true);
            String message=error.getLocalizedMessage();Toast.makeText(this,"Status update failed. No changes were saved. "+(message==null?"Check authorization and connection.":message),Toast.LENGTH_LONG).show();
        });
    }

    private int categoryIcon(String value) {
        if ("Roads".equalsIgnoreCase(value)) return R.drawable.ic_report_roads;
        if ("Garbage".equalsIgnoreCase(value)) return R.drawable.ic_report_garbage;
        if ("Water".equalsIgnoreCase(value)) return R.drawable.ic_report_water;
        if ("Streetlight".equalsIgnoreCase(value)) return R.drawable.ic_report_light;
        if ("Drainage".equalsIgnoreCase(value)) return R.drawable.ic_report_drainage;
        return R.drawable.ic_report_other;
    }

    private void loadHistory(String complaintId,String role,String uid,Complaint value){
        if(FirebaseApp.getApps(this).isEmpty()){
            history.removeAllViews();addHistoryMessage("Status history is available after cloud sync.");return;
        }
        FirebaseFirestore.getInstance().collection("ComplaintStatusHistory").whereEqualTo("complaintId",complaintId).get()
                .addOnSuccessListener(snapshot->{
                    if(isFinishing()||isDestroyed())return;
                    java.util.List<DocumentSnapshot> events=new java.util.ArrayList<>(snapshot.getDocuments());
                    java.util.Collections.sort(events,(a,b)->Long.compare(timestamp(a.get("timestamp")),timestamp(b.get("timestamp"))));
                    history.removeAllViews();
                    if(events.isEmpty()){addHistoryMessage("No status history is available yet.");return;}
                    for(DocumentSnapshot event:events){
                        String from=event.getString("fromStatus"),state=event.getString("status"),remarks=event.getString("remarks"),actor=event.getString("actorUid"),actorEmail=event.getString("actorEmail");
                        addHistoryEvent(from,state,remarks,actor,actorEmail,event.get("timestamp"));
                    }
                }).addOnFailureListener(error->{if(!isFinishing()&&!isDestroyed()){history.removeAllViews();addHistoryMessage("Status history could not be loaded. Check your connection.");}});
    }

    private void addHistoryMessage(String message) {
        TextView text = new TextView(this);text.setText(message);text.setTextColor(getColor(R.color.report_muted));text.setTextSize(15);history.addView(text);
    }

    private void addHistoryEvent(String from,String state,String remarks,String actor,String actorEmail,Object timestampValue) {
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);rowParams.bottomMargin=dp(19);history.addView(row,rowParams);
        TextView marker=new TextView(this);marker.setText("●");marker.setTextColor(getColor(R.color.report_sky_dark));marker.setTextSize(15);marker.setGravity(Gravity.CENTER);
        row.addView(marker,new LinearLayout.LayoutParams(dp(28),dp(32)));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);LinearLayout.LayoutParams contentParams=new LinearLayout.LayoutParams(0,-2,1);contentParams.leftMargin=dp(10);row.addView(content,contentParams);
        TextView headline=new TextView(this);String label=(from==null||from.trim().isEmpty()?"":from+"  →  ")+display(state,"Status updated");headline.setText(label);headline.setTextColor(getColor(R.color.report_navy));headline.setTextSize(16);headline.setTypeface(null,android.graphics.Typeface.BOLD);content.addView(headline);
        long at=timestamp(timestampValue);if(at>0){TextView date=new TextView(this);date.setText(android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(at)));date.setTextColor(getColor(R.color.report_muted));date.setTextSize(13);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.topMargin=dp(5);content.addView(date,p);}
        String identity=actorEmail==null||actorEmail.trim().isEmpty()?actor:actorEmail.trim();if(identity!=null&&!identity.trim().isEmpty()){TextView who=new TextView(this);who.setText("Updated by  "+identity);who.setTextColor(getColor(R.color.report_muted));who.setTextSize(13);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.topMargin=dp(5);content.addView(who,p);}
        if(remarks!=null&&!remarks.trim().isEmpty()){TextView note=new TextView(this);note.setText(remarks.trim());note.setTextColor(getColor(R.color.report_navy));note.setTextSize(14);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);content.addView(note,p);}
    }

    private long timestamp(Object value){
        if(value instanceof Number)return ((Number)value).longValue();
        if(value instanceof com.google.firebase.Timestamp)return ((com.google.firebase.Timestamp)value).toDate().getTime();
        return 0L;
    }

    private void loadPhoto(Complaint value) {
        photoGallery.removeAllViews();java.util.List<String> localPaths=value.localImagePaths.isEmpty()?java.util.Collections.singletonList(value.localImagePath):value.localImagePaths;
        boolean foundLocal=false;for(String path:localPaths){if(path==null||path.isEmpty())continue;File file=new File(path);if(file.isFile()){ImageView image=createPhotoView();image.setImageURI(Uri.fromFile(file));photoGallery.addView(image);foundLocal=true;}}
        if(foundLocal){photoGallery.setVisibility(View.VISIBLE);return;}
        java.util.List<String> urls=value.imageUrls.isEmpty()?(value.imageUrl==null||value.imageUrl.isEmpty()?java.util.Collections.emptyList():java.util.Collections.singletonList(value.imageUrl)):value.imageUrls;
        if(urls.isEmpty()){photoGallery.setVisibility(View.GONE);return;}photoGallery.setVisibility(View.VISIBLE);
        for(String url:urls){try{FirebaseStorage.getInstance().getReferenceFromUrl(url).getBytes(8L*1024L*1024L).addOnSuccessListener(bytes->{if(!isFinishing()&&!isDestroyed()){ImageView image=createPhotoView();image.setImageBitmap(BitmapFactory.decodeByteArray(bytes,0,bytes.length));photoGallery.addView(image);}}).addOnFailureListener(error->{if(!isFinishing()&&photoGallery.getChildCount()==0)photoGallery.setVisibility(View.GONE);});}catch(IllegalArgumentException|IllegalStateException ignored){if(photoGallery.getChildCount()==0)photoGallery.setVisibility(View.GONE);}}
    }

    private ImageView createPhotoView(){ImageView image=new ImageView(this);image.setContentDescription("Complaint photograph");image.setScaleType(ImageView.ScaleType.CENTER_CROP);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(280),-1);params.setMarginEnd(dp(10));image.setLayoutParams(params);return image;}
    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}

    private void openMap(Complaint value) {
        Uri uri = Uri.parse("geo:" + value.latitude + "," + value.longitude + "?q=" + value.latitude + "," + value.longitude);
        Intent map = new Intent(Intent.ACTION_VIEW, uri);
        if (map.resolveActivity(getPackageManager()) != null) startActivity(map);
        else Toast.makeText(this, "No maps application is available", Toast.LENGTH_SHORT).show();
    }

    private String syncLabel(Complaint value) {
        String role=RoleSession.roleFor(this, FirebaseAuth.getInstance().getCurrentUser()==null?"":FirebaseAuth.getInstance().getCurrentUser().getUid());
        if(!ComplaintWorkflow.CITIZEN.equals(role))return "Cloud record · received by CivicConnect";
        String state = value.syncState == null ? "" : value.syncState;
        if (!value.syncError.isEmpty()) return "Device upload · " + state + " · " + value.syncError;
        if(com.example.civicconnect.data.SyncState.SYNCED.equals(state))return "Cloud sync · Confirmed";
        if(com.example.civicconnect.data.SyncState.UPLOADING.equals(state))return "Cloud sync · Uploading";
        if(com.example.civicconnect.data.SyncState.FAILED.equals(state))return "Cloud sync · Needs attention";
        return "Cloud sync · Waiting for upload";
    }

    private String display(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value; }

    private void showMissingComplaint() {
        Toast.makeText(this, "This complaint could not be found on this device", Toast.LENGTH_LONG).show();
        finish();
    }

    private void showUnauthorized(){Toast.makeText(this,"This account cannot view this complaint.",Toast.LENGTH_LONG).show();finish();}

    private void requireAuthentication(String message){
        Toast.makeText(this,message,Toast.LENGTH_LONG).show();
        startActivity(new Intent(this,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    @Override protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
