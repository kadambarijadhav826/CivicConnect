package com.example.civicconnect.ui;

import android.os.Bundle;
import android.text.InputType;
import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import com.google.android.material.navigation.NavigationView;
import android.widget.ScrollView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import com.example.civicconnect.data.ComplaintEscalationPolicy;
import com.example.civicconnect.data.ComplaintAnalytics;
import com.example.civicconnect.data.ComplaintRepository;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.CitizenFeedback;
import com.example.civicconnect.data.FeedbackStats;
import com.example.civicconnect.data.AccountProfileValidator;
import com.example.civicconnect.data.AdminClaimPolicy;
import com.example.civicconnect.data.LocalStore;
import com.example.civicconnect.data.RoleRouter;
import com.example.civicconnect.data.RoleSession;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.location.Location;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin and assigned field-officer view; Firestore rules enforce every read and write. */
public class AdminActivity extends AppCompatActivity implements OnMapReadyCallback {
    private FirebaseFirestore db;
    private ComplaintAdapter adapter;
    private TextView summary,empty;
    private android.widget.ProgressBar adminLoading;
    private final List<Complaint> rows=new ArrayList<>();
    private String role,uid;
    private String searchText="",selectedStatus="All statuses",selectedCategory="All categories";
    private Spinner statusFilter,categoryFilter;
    private boolean filtersReady;
    private DrawerLayout drawer;
    private ScrollView adminScroll;
    private RecyclerView adminList;
    private CivicAnalyticsView analytics;
    private CivicAreaAnalyticsView areaAnalytics;
    private TextView heatmapState;
    private Spinner dateFilter;
    private MapView heatmap;
    private GoogleMap googleMap;
    private ListenerRegistration complaintListener;
    private ListenerRegistration escalationConfigListener;
    private ListenerRegistration feedbackListener;
    private TextView escalationSummary;
    private Spinner escalationFilter;
    private String selectedEscalationFilter="All";
    private int highSlaHours=24,mediumSlaHours=48,lowSlaHours=72,approachingHours=6;
    private boolean serverEscalationConfigured;
    private android.widget.LinearLayout feedbackRecentList,feedbackPanel;
    private TextView feedbackAverage,feedbackTotal,feedbackEmpty;
    private FeedbackDistributionView feedbackDistribution;
    private Spinner feedbackCategoryFilter,feedbackDepartmentFilter;
    private final List<CitizenFeedback> feedbackRows=new ArrayList<>();
    private String selectedFeedbackCategory="All categories",selectedFeedbackDepartment="All departments";
    private final List<Complaint> dateRows=new ArrayList<>();
    private String selectedDateRange="All time";
    private boolean mapKeyConfigured,mapCameraPlaced;
    private boolean authorized;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); setContentView(R.layout.activity_admin);
        summary=findViewById(R.id.summary); empty=findViewById(R.id.empty);adminLoading=findViewById(R.id.adminLoading);
        drawer=findViewById(R.id.adminDrawer);adminScroll=findViewById(R.id.adminScroll);analytics=findViewById(R.id.civicAnalytics);
        areaAnalytics=findViewById(R.id.areaAnalytics);heatmapState=findViewById(R.id.heatmapState);heatmap=findViewById(R.id.adminHeatmap);
        escalationSummary=findViewById(R.id.escalationSummary);
        feedbackPanel=findViewById(R.id.feedbackAnalyticsPanel);feedbackAverage=findViewById(R.id.feedbackAverage);
        feedbackTotal=findViewById(R.id.feedbackTotal);feedbackEmpty=findViewById(R.id.feedbackEmpty);
        feedbackRecentList=findViewById(R.id.feedbackRecentList);feedbackDistribution=findViewById(R.id.feedbackDistribution);
        feedbackCategoryFilter=findViewById(R.id.feedbackCategoryFilter);feedbackDepartmentFilter=findViewById(R.id.feedbackDepartmentFilter);
        configureFeedbackFilters();
        setupHeatmap(state);
        adapter=new ComplaintAdapter(rows);
        adapter.setAdminMode(true);adapter.setClickListener(this::openDetails);adapter.setManageListener(this::openDetails);
        adapter.setEscalationPolicy(highSlaHours,mediumSlaHours,lowSlaHours,approachingHours);
        adminList=findViewById(R.id.adminList); adminList.setLayoutManager(new LinearLayoutManager(this)); adminList.setAdapter(adapter);
        configureFilters();
        findViewById(R.id.adminMenu).setOnClickListener(v->drawer.openDrawer(GravityCompat.START));
        findViewById(R.id.adminLogout).setOnClickListener(v->logout());
        NavigationView navigation=findViewById(R.id.adminNavigation);
        navigation.getMenu().findItem(R.id.adminIntelligence).setVisible(false);
        navigation.setNavigationItemSelectedListener(item->{
            drawer.closeDrawer(GravityCompat.START);
            if(item.getItemId()==R.id.adminOverview){adminScroll.smoothScrollTo(0,0);return true;}
            if(item.getItemId()==R.id.adminReports){adminList.smoothScrollToPosition(0);return true;}
            if(item.getItemId()==R.id.adminIntelligence){startActivity(new Intent(this,AdminFuturePredictorActivity.class));return true;}
            return false;
        });
        findViewById(R.id.futurePredictorButton).setOnClickListener(v->
                startActivity(new Intent(this,AdminFuturePredictorActivity.class)));
        if(FirebaseApp.getApps(this).isEmpty()){deny("Firebase must be configured for administrator operations.");return;}
        com.google.firebase.auth.FirebaseUser signedIn;
        try{signedIn=FirebaseAuth.getInstance().getCurrentUser();}catch(IllegalStateException error){signedIn=null;}
        if(signedIn==null){deny("Sign in to access operations.");return;}
        final com.google.firebase.auth.FirebaseUser verifiedUser=signedIn;
        uid=signedIn.getUid(); db=FirebaseFirestore.getInstance();
        verifiedUser.reload().addOnSuccessListener(unused->{
            if(!verifiedUser.isEmailVerified()){
                deny("Verify your email before opening the Admin Dashboard. Return to Administrator Sign In to request or refresh verification.");return;
            }
            verifiedUser.getIdToken(true).addOnSuccessListener(token->
                    db.collection("Users").document(uid).get(Source.SERVER).addOnSuccessListener(profile->{
                        role=profile.getString("role");
                        boolean adminAuthorized=AdminClaimPolicy.isAdminAuthorized(role,verifiedUser.isEmailVerified(),token.getClaims());
                        boolean officerAuthorized=ComplaintWorkflow.FIELD_OFFICER.equals(role)
                                &&!AdminClaimPolicy.hasAdminClaim(token.getClaims());
                        if(!profile.exists()||!AccountProfileValidator.isValid(role,profile.getString("email"),verifiedUser.getEmail())
                                ||!(adminAuthorized||officerAuthorized)||!RoleRouter.canUseOperations(role)){
                            deny("This account is not authorized for operations. Admin access requires verified email and a trusted Firebase admin claim.");return;
                        }
                        RoleSession.save(this,uid,role);
                        authorized=true;
                        if(ComplaintWorkflow.ADMIN.equals(role)){findViewById(R.id.futurePredictorButton).setVisibility(View.VISIBLE);navigation.getMenu().findItem(R.id.adminIntelligence).setVisible(true);feedbackPanel.setVisibility(View.VISIBLE);observeFeedback();}
                        if(ComplaintWorkflow.FIELD_OFFICER.equals(role))((TextView)findViewById(R.id.adminHeading)).setText("Field officer assignments");
                        observeEscalationConfig();
                        load();
                    }).addOnFailureListener(error->deny("Could not verify your role. Check the connection."))
            ).addOnFailureListener(error->deny("Could not refresh Firebase authorization. Sign in again and retry."));
        }).addOnFailureListener(error->deny("Could not refresh Firebase email verification status. Check your connection and retry."));
    }

    private void logout(){
        authorized=false;
        removeComplaintListener();
        if(feedbackListener!=null){feedbackListener.remove();feedbackListener=null;}feedbackRows.clear();
        RoleSession.clear(this);
        try{FirebaseAuth.getInstance().signOut();}catch(IllegalStateException ignored){}
        rows.clear();
        if(adapter!=null)adapter.set(new ArrayList<>());
        if(analytics!=null)analytics.setComplaints(new ArrayList<>());
        Intent signIn=new Intent(this,AuthActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(signIn);
        finish();
    }

    private void configureFilters(){
        statusFilter=findViewById(R.id.statusFilter);categoryFilter=findViewById(R.id.categoryFilter);dateFilter=findViewById(R.id.dateFilter);escalationFilter=findViewById(R.id.escalationFilter);
        escalationFilter.setAdapter(spinnerAdapter(Arrays.asList("All deadlines","Normal","Approaching deadline","Overdue")));
        escalationFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,android.view.View view,int position,long id){String value=String.valueOf(escalationFilter.getSelectedItem());selectedEscalationFilter="All deadlines".equals(value)?"All":value;applyFilters();}public void onNothingSelected(AdapterView<?> parent){}});
        dateFilter.setAdapter(spinnerAdapter(Arrays.asList("Today","Last 7 days","Last 30 days","All time")));dateFilter.setSelection(3);
        dateFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,android.view.View view,int position,long id){selectedDateRange=String.valueOf(dateFilter.getSelectedItem());updateDashboardAnalytics();applyFilters();}public void onNothingSelected(AdapterView<?> parent){}});
        ArrayAdapter<String> statusAdapter=spinnerAdapter(Arrays.asList("All statuses","Pending",ComplaintWorkflow.VERIFYING,ComplaintWorkflow.ASSIGNED,ComplaintWorkflow.IN_PROGRESS,ComplaintWorkflow.RESOLVED,ComplaintWorkflow.REJECTED));statusFilter.setAdapter(statusAdapter);
        EditText search=findViewById(R.id.adminSearch);search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){searchText=s.toString().trim().toLowerCase(java.util.Locale.ROOT);applyFilters();}public void afterTextChanged(android.text.Editable e){}});
        AdapterView.OnItemSelectedListener changed=new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,android.view.View v,int position,long id){if(!filtersReady){filtersReady=true;return;}selectedStatus=String.valueOf(statusFilter.getSelectedItem());selectedCategory=String.valueOf(categoryFilter.getSelectedItem());applyFilters();}public void onNothingSelected(AdapterView<?> p){}};
        statusFilter.setOnItemSelectedListener(changed);
    }

    private ArrayAdapter<String> spinnerAdapter(List<String> values){ArrayAdapter<String> adapter=new ArrayAdapter<>(this,R.layout.item_admin_spinner,values);adapter.setDropDownViewResource(R.layout.item_admin_spinner_dropdown);return adapter;}

    private void updateCategoryFilter(){
        List<String> categories=new ArrayList<>();categories.add("All categories");
        for(Complaint c:rows)if(c.category!=null&&!c.category.trim().isEmpty()&&!categories.contains(c.category))categories.add(c.category);
        ArrayAdapter<String> categoryAdapter=spinnerAdapter(categories);categoryFilter.setAdapter(categoryAdapter);
        int position=categories.indexOf(selectedCategory);categoryFilter.setSelection(Math.max(position,0));
        categoryFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,android.view.View v,int position,long id){selectedCategory=String.valueOf(categoryFilter.getSelectedItem());applyFilters();}public void onNothingSelected(AdapterView<?> p){}});
    }

    private void deny(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();finish();}

    private void load(){
        if(db==null||!authorized)return;
        removeComplaintListener();
        adminLoading.setVisibility(View.VISIBLE);empty.setVisibility(View.GONE);
        com.google.firebase.firestore.Query q=ComplaintWorkflow.ADMIN.equals(role)
                ? db.collection("Complaints")
                : db.collection("Complaints").whereEqualTo("assignedOfficerUid",uid);
        complaintListener=q.addSnapshotListener((snapshot,error)->{
            if(isFinishing()||isDestroyed())return;
            if(error!=null){
                adminLoading.setVisibility(View.GONE);
                ((TextView)findViewById(R.id.adminDataScope)).setText("Live Firestore updates unavailable. The last successfully received reports are shown.");
                empty.setText("Reports could not be refreshed. Check your connection and tap here to retry.");empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);empty.setOnClickListener(v->load());
                Toast.makeText(this,"Could not refresh reports. Check your access and connection.",Toast.LENGTH_LONG).show();return;
            }
            if(snapshot==null)return;
            adminLoading.setVisibility(View.GONE);
            rows.clear();
            for(DocumentSnapshot doc:snapshot.getDocuments()){
                Complaint c=Complaint.fromMap(doc.getData()==null?new HashMap<>():doc.getData()); c.id=doc.getId(); rows.add(c);new LocalStore(getApplicationContext()).saveSynced(c);
            }
            updateCategoryFilter();applyFilters();
            updateDashboardAnalytics();
            ((TextView)findViewById(R.id.adminDataScope)).setText((ComplaintWorkflow.ADMIN.equals(role)?"Live Firestore complaints":"Live complaints assigned to this field officer")
                    +(snapshot.getMetadata().isFromCache()?" · cached data; waiting for server":" · live server data")+" · Pending includes Submitted, Under Verification and Assigned to Department.");
        });
    }

    private void observeEscalationConfig(){
        if(db==null||!authorized||!ComplaintWorkflow.ADMIN.equals(role))return;
        if(escalationConfigListener!=null)escalationConfigListener.remove();
        escalationConfigListener=db.collection("SystemConfig").document("escalation")
                .addSnapshotListener((snapshot,error)->{
                    if(isFinishing()||isDestroyed())return;
                    if(error!=null){serverEscalationConfigured=false;return;}
                    serverEscalationConfigured=snapshot!=null&&snapshot.exists();
                    if(serverEscalationConfigured){
                        highSlaHours=boundedHours(snapshot.getLong("highPriorityHours"),24);
                        mediumSlaHours=boundedHours(snapshot.getLong("mediumPriorityHours"),48);
                        lowSlaHours=boundedHours(snapshot.getLong("lowPriorityHours"),72);
                        approachingHours=boundedHours(snapshot.getLong("approachingHours"),6);
                    }else{
                        highSlaHours=24;mediumSlaHours=48;lowSlaHours=72;approachingHours=6;
                    }
                    adapter.setEscalationPolicy(highSlaHours,mediumSlaHours,lowSlaHours,approachingHours);
                    updateDashboardAnalytics();applyFilters();
                });
    }

    private void configureFeedbackFilters(){
        feedbackCategoryFilter.setAdapter(spinnerAdapter(Arrays.asList("All categories")));
        feedbackDepartmentFilter.setAdapter(spinnerAdapter(Arrays.asList("All departments")));
        feedbackCategoryFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View view,int position,long id){selectedFeedbackCategory=String.valueOf(feedbackCategoryFilter.getSelectedItem());renderFeedbackAnalytics();}public void onNothingSelected(AdapterView<?> parent){}});
        feedbackDepartmentFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View view,int position,long id){selectedFeedbackDepartment=String.valueOf(feedbackDepartmentFilter.getSelectedItem());renderFeedbackAnalytics();}public void onNothingSelected(AdapterView<?> parent){}});
    }

    private void observeFeedback(){
        if(db==null||!authorized||!ComplaintWorkflow.ADMIN.equals(role))return;
        if(feedbackListener!=null)feedbackListener.remove();
        feedbackEmpty.setText("Loading real feedback…");
        feedbackListener=db.collection("ComplaintFeedback").addSnapshotListener((snapshot,error)->{
            if(isFinishing()||isDestroyed())return;
            if(error!=null){feedbackEmpty.setText("Feedback analytics could not refresh. Check Admin access and connection.");return;}
            feedbackRows.clear();
            if(snapshot!=null)for(DocumentSnapshot document:snapshot.getDocuments()){
                CitizenFeedback item=CitizenFeedback.from(document);
                if(item!=null)feedbackRows.add(item);
            }
            updateFeedbackFilterOptions();renderFeedbackAnalytics();
        });
    }

    private void updateFeedbackFilterOptions(){
        List<String> categories=new ArrayList<>(),departments=new ArrayList<>();categories.add("All categories");departments.add("All departments");boolean hasUnassigned=false;
        for(CitizenFeedback item:feedbackRows){
            if(!item.category.isEmpty()&&!categories.contains(item.category))categories.add(item.category);
            if(!item.department.isEmpty()&&!departments.contains(item.department))departments.add(item.department);else if(item.department.isEmpty())hasUnassigned=true;
        }
        if(hasUnassigned)departments.add("Unassigned");
        feedbackCategoryFilter.setAdapter(spinnerAdapter(categories));feedbackDepartmentFilter.setAdapter(spinnerAdapter(departments));
        feedbackCategoryFilter.setSelection(Math.max(0,categories.indexOf(selectedFeedbackCategory)));
        feedbackDepartmentFilter.setSelection(Math.max(0,departments.indexOf(selectedFeedbackDepartment)));
    }

    private void renderFeedbackAnalytics(){
        if(feedbackAverage==null)return;
        String categoryValue=selectedFeedbackCategory,departmentValue=selectedFeedbackDepartment;
        if("Unassigned".equals(departmentValue))departmentValue="";
        FeedbackStats stats=FeedbackStats.summarize(feedbackRows,categoryValue,departmentValue);
        feedbackAverage.setText(stats.averageLabel());feedbackTotal.setText(String.valueOf(stats.count));feedbackDistribution.setDistribution(stats.distribution);
        feedbackRecentList.removeAllViews();
        if(stats.count==0){feedbackEmpty.setText(feedbackRows.isEmpty()?"No citizen feedback has been received yet.":"No feedback matches these filters.");feedbackEmpty.setVisibility(View.VISIBLE);return;}
        feedbackEmpty.setVisibility(View.GONE);
        for(CitizenFeedback item:stats.recent){
            com.google.android.material.card.MaterialCardView card=new com.google.android.material.card.MaterialCardView(this);
            LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(-1,-2);cardParams.topMargin=dp(7);card.setLayoutParams(cardParams);card.setCardBackgroundColor(getColor(R.color.command_surface_alt));card.setRadius(dp(14));card.setCardElevation(0);card.setStrokeWidth(dp(1));card.setStrokeColor(getColor(R.color.command_line));
            LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(12),dp(10),dp(12),dp(10));
            TextView heading=new TextView(this);heading.setText("★ "+item.rating+" / 5  ·  "+(item.category.isEmpty()?"Other":item.category)+(item.department.isEmpty()?"":"  ·  "+item.department));heading.setTextColor(getColor(R.color.white));heading.setTextSize(14);heading.setTypeface(null,android.graphics.Typeface.BOLD);content.addView(heading);
            TextView comment=new TextView(this);comment.setText(item.comment.isEmpty()?"Rating only · no written comment":item.comment);comment.setTextColor(getColor(R.color.command_muted));comment.setTextSize(13);LinearLayout.LayoutParams commentParams=new LinearLayout.LayoutParams(-1,-2);commentParams.topMargin=dp(4);content.addView(comment,commentParams);
            TextView date=new TextView(this);String timestamp=item.submittedAt>0?android.text.format.DateFormat.getMediumDateFormat(this).format(new java.util.Date(item.submittedAt)):"Date unavailable";date.setText(timestamp+(item.satisfaction.isEmpty()?"":"  ·  "+item.satisfaction));date.setTextColor(getColor(R.color.command_muted));date.setTextSize(11);LinearLayout.LayoutParams dateParams=new LinearLayout.LayoutParams(-1,-2);dateParams.topMargin=dp(4);content.addView(date,dateParams);
            card.addView(content);feedbackRecentList.addView(card);
        }
    }

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}

    private int boundedHours(Long value,int fallback){return value==null?fallback:(int)Math.max(1,Math.min(720,value));}

    private void applyFilters(){
        if(adapter==null||categoryFilter==null)return;
        List<Complaint> filtered=new ArrayList<>();
        for(Complaint c:rows){
            if(!withinDateRange(c,selectedDateRange))continue;
            if(!ComplaintEscalationPolicy.matchesFilter(selectedEscalationFilter,escalationState(c,System.currentTimeMillis())))continue;
            boolean statusOk="All statuses".equals(selectedStatus)||("Pending".equals(selectedStatus)&&ComplaintWorkflow.SUBMITTED.equals(c.status))||selectedStatus.equals(c.status);
            boolean categoryOk="All categories".equals(selectedCategory)||selectedCategory.equals(c.category);
            String haystack=(c.id+" "+c.userId+" "+c.title+" "+c.category+" "+c.description).toLowerCase(java.util.Locale.ROOT);
            if(statusOk&&categoryOk&&haystack.contains(searchText))filtered.add(c);
        }
        ComplaintPriorityEngine.sortByPriority(filtered);
        adapter.set(filtered);
        if(adminLoading.getVisibility()!=View.VISIBLE){
            empty.setText(rows.isEmpty()?"No cloud reports are available in this authorized scope.":"No reports match these filters.");
            empty.setOnClickListener(null);empty.setVisibility(filtered.isEmpty()?View.VISIBLE:View.GONE);
        }
    }

    private void updateDashboardAnalytics(){
        if(analytics==null)return;
        dateRows.clear();for(Complaint complaint:rows)if(ComplaintAnalytics.withinDateRange(complaint.createdAt,selectedDateRange,System.currentTimeMillis()))dateRows.add(complaint);
        int pending=0,inProgress=0,resolved=0,rejected=0,gps=0,overdue=0,approaching=0;
        for(Complaint c:dateRows){
            if(ComplaintWorkflow.SUBMITTED.equals(c.status)||ComplaintWorkflow.VERIFYING.equals(c.status)||ComplaintWorkflow.ASSIGNED.equals(c.status)||"Pending".equalsIgnoreCase(c.status))pending++;
            if(ComplaintWorkflow.IN_PROGRESS.equals(c.status))inProgress++;
            if(ComplaintWorkflow.RESOLVED.equals(c.status))resolved++;
            if(ComplaintWorkflow.REJECTED.equals(c.status))rejected++;
            if(ComplaintAnalytics.validCoordinate(c.latitude,c.longitude))gps++;
            String slaState=escalationState(c,System.currentTimeMillis());
            if(ComplaintEscalationPolicy.OVERDUE.equals(slaState)||ComplaintEscalationPolicy.ESCALATED.equals(slaState))overdue++;
            if(ComplaintEscalationPolicy.APPROACHING.equals(slaState))approaching++;
        }
        String scope=ComplaintWorkflow.ADMIN.equals(role)?"citywide reports":"assigned reports";
        summary.setText(dateRows.size()+" "+scope+" · "+pending+" pending · "+inProgress+" in progress · "+resolved+" resolved · "+rejected+" rejected");
        ((TextView)findViewById(R.id.totalMetric)).setText(String.valueOf(dateRows.size()));
        ((TextView)findViewById(R.id.pendingMetric)).setText(String.valueOf(pending));
        ((TextView)findViewById(R.id.progressMetric)).setText(String.valueOf(inProgress));
        ((TextView)findViewById(R.id.resolvedMetric)).setText(String.valueOf(resolved));
        ((TextView)findViewById(R.id.rejectedMetric)).setText(String.valueOf(rejected));
        ((TextView)findViewById(R.id.gpsMetric)).setText(String.valueOf(gps));
        escalationSummary.setText(overdue+(serverEscalationConfigured?" overdue / escalated":" projected overdue")+" · "+approaching+" approaching deadline · SLA "+highSlaHours+"h / "+mediumSlaHours+"h / "+lowSlaHours+"h (High / Medium / Low)"+(serverEscalationConfigured?" · policy loaded; scheduled function deployment must be verified":" · default policy; configure SystemConfig/escalation and deploy Functions"));
        analytics.setComplaints(dateRows);areaAnalytics.setComplaints(dateRows);renderHeatmap();
    }

    private boolean withinDateRange(Complaint complaint,String range){return ComplaintAnalytics.withinDateRange(complaint.createdAt,range,System.currentTimeMillis());}

    private String escalationState(Complaint complaint,long now){
        String priority=ComplaintPriorityEngine.HIGH.equals(complaint.priority)||ComplaintPriorityEngine.MEDIUM.equals(complaint.priority)||ComplaintPriorityEngine.LOW.equals(complaint.priority)
                ?complaint.priority:ComplaintPriorityEngine.assess(complaint).priority;
        long deadline=complaint.resolutionDeadlineAt>0?complaint.resolutionDeadlineAt
                :ComplaintEscalationPolicy.deadline(complaint.createdAt,priority,highSlaHours,mediumSlaHours,lowSlaHours);
        return ComplaintEscalationPolicy.state(complaint.status,priority,complaint.escalationStatus,deadline,now,approachingHours);
    }

    private void setupHeatmap(Bundle state){
        mapKeyConfigured=hasMapsKey();
        if(!mapKeyConfigured){heatmap.setVisibility(View.GONE);heatmapState.setText("Map preview unavailable. Add a restricted Google Maps Android key as MAPS_API_KEY in local.properties. Location counts remain based on stored Firestore coordinates.");heatmapState.setVisibility(View.VISIBLE);return;}
        heatmap.onCreate(state);heatmap.getMapAsync(this);
        heatmapState.setText("Waiting for complaint locations from Firestore…");heatmapState.setVisibility(View.VISIBLE);
    }

    private boolean hasMapsKey(){
        try{ApplicationInfo app=getPackageManager().getApplicationInfo(getPackageName(),PackageManager.GET_META_DATA);if(app.metaData==null)return false;Object value=app.metaData.get("com.google.android.geo.API_KEY");String key=value==null?"":String.valueOf(value).trim();return !key.isEmpty()&&!key.contains("${");}
        catch(PackageManager.NameNotFoundException|RuntimeException error){return false;}
    }

    private boolean validCoordinate(double latitude,double longitude){return ComplaintAnalytics.validCoordinate(latitude,longitude);}

    @Override public void onMapReady(GoogleMap map){
        googleMap=map;googleMap.getUiSettings().setZoomControlsEnabled(true);googleMap.getUiSettings().setMapToolbarEnabled(true);
        googleMap.setOnCameraIdleListener(this::renderHeatmap);
        googleMap.setOnMarkerClickListener(marker->{showComplaintCluster(marker);return true;});renderHeatmap();
    }

    private void renderHeatmap(){
        if(googleMap==null)return;googleMap.clear();List<ComplaintCluster> clusters=clusterComplaints();
        if(clusters.isEmpty()){long withoutGps=dateRows.size();heatmapState.setText(withoutGps==0?"No complaints are available in this date range.":withoutGps+" complaint"+(withoutGps==1?" has":"s have")+" no valid GPS coordinates. The map uses only reports with stored locations.");heatmapState.setVisibility(View.VISIBLE);return;}
        heatmapState.setVisibility(View.GONE);
        for(ComplaintCluster cluster:clusters){String title=cluster.complaints.size()+" complaint"+(cluster.complaints.size()==1?"":"s")+" · "+cluster.risk+" density / priority";String snippet=cluster.area+" · tap to inspect report details";Marker marker=googleMap.addMarker(new MarkerOptions().position(new LatLng(cluster.latitude,cluster.longitude)).title(title).snippet(snippet).icon(BitmapDescriptorFactory.fromBitmap(clusterMarker(cluster))));if(marker!=null)marker.setTag(cluster);}
        if(!mapCameraPlaced){mapCameraPlaced=true;googleMap.moveCamera(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(new LatLng(clusters.get(0).latitude,clusters.get(0).longitude),12f));}
    }

    private List<ComplaintCluster> clusterComplaints(){
        List<ComplaintCluster> result=new ArrayList<>();if(googleMap==null)return result;
        double zoom=googleMap.getCameraPosition().zoom;double radius=Math.max(45d,Math.min(700d,350d/Math.pow(2d,Math.max(0d,zoom-12d))));
        for(Complaint complaint:dateRows){if(!validCoordinate(complaint.latitude,complaint.longitude))continue;ComplaintCluster nearest=null;double nearestDistance=Double.MAX_VALUE;
            for(ComplaintCluster cluster:result){double distance=distanceMeters(complaint.latitude,complaint.longitude,cluster.latitude,cluster.longitude);if(distance<=radius&&distance<nearestDistance){nearest=cluster;nearestDistance=distance;}}
            if(nearest==null){nearest=new ComplaintCluster();result.add(nearest);}nearest.add(complaint);
        }
        return result;
    }

    private double distanceMeters(double lat1,double lon1,double lat2,double lon2){float[] result=new float[1];Location.distanceBetween(lat1,lon1,lat2,lon2,result);return result[0];}

    private Bitmap clusterMarker(ComplaintCluster cluster){
        int density=cluster.complaints.size();int fill=ComplaintPriorityEngine.HIGH.equals(cluster.risk)?getColor(R.color.report_gold):"MEDIUM".equals(cluster.risk)?getColor(R.color.report_sky_dark):getColor(R.color.report_sky);
        int size=(int)(50*getResources().getDisplayMetrics().density);Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xCC172A46);canvas.drawCircle(size/2f,size/2f,size*.48f,p);p.setColor(fill);canvas.drawCircle(size/2f,size/2f,size*.37f,p);String value=density>99?"99+":String.valueOf(density);p.setColor(getColor(R.color.report_navy));p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(size*(value.length()>2?.23f:.31f));canvas.drawText(value,size/2f,size/2f-p.ascent()/2f-p.descent()/2f,p);return bitmap;
    }

    private void showComplaintCluster(Marker marker){
        Object tag=marker.getTag();if(!(tag instanceof ComplaintCluster))return;ComplaintCluster cluster=(ComplaintCluster)tag;String[] labels=new String[cluster.complaints.size()];for(int i=0;i<labels.length;i++){Complaint c=cluster.complaints.get(i);labels[i]=c.title+" · "+c.category+" · "+c.status;}
        new AlertDialog.Builder(this).setTitle(cluster.complaints.size()+" complaint"+(cluster.complaints.size()==1?"":"s")+" · "+cluster.risk+" priority")
                .setMessage(cluster.area+"\nActual stored GPS coordinates · "+selectedDateRange).setItems(labels,(dialog,which)->openDetails(cluster.complaints.get(which))).setNegativeButton("Close",null).show();
    }

    private final class ComplaintCluster{
        final List<Complaint> complaints=new ArrayList<>();double latitude,longitude;String risk="LOW",area="Stored GPS location";
        void add(Complaint complaint){int n=complaints.size();latitude=(latitude*n+complaint.latitude)/(n+1);longitude=(longitude*n+complaint.longitude)/(n+1);complaints.add(complaint);if(ComplaintPriorityEngine.rank(ComplaintPriorityEngine.effectivePriority(complaint))>ComplaintPriorityEngine.rank(risk))risk=ComplaintPriorityEngine.effectivePriority(complaint);if(complaints.size()>=5)risk=ComplaintPriorityEngine.HIGH;else if(complaints.size()>1&&"LOW".equals(risk))risk=ComplaintPriorityEngine.MEDIUM;String label=ComplaintAnalytics.areaLabel(complaint);if(!label.isEmpty())area=label;}
    }

    private void removeComplaintListener(){if(complaintListener!=null){complaintListener.remove();complaintListener=null;}}

    @Override protected void onStart(){super.onStart();if(mapKeyConfigured&&heatmap!=null)heatmap.onStart();}
    @Override protected void onResume(){super.onResume();if(mapKeyConfigured&&heatmap!=null)heatmap.onResume();if(authorized&&db!=null){if(ComplaintWorkflow.ADMIN.equals(role)){observeEscalationConfig();observeFeedback();}load();}}
    @Override protected void onPause(){if(mapKeyConfigured&&heatmap!=null)heatmap.onPause();super.onPause();}
    @Override protected void onStop(){removeComplaintListener();if(escalationConfigListener!=null){escalationConfigListener.remove();escalationConfigListener=null;}if(feedbackListener!=null){feedbackListener.remove();feedbackListener=null;}if(mapKeyConfigured&&heatmap!=null)heatmap.onStop();super.onStop();}
    @Override protected void onDestroy(){removeComplaintListener();if(escalationConfigListener!=null){escalationConfigListener.remove();escalationConfigListener=null;}if(feedbackListener!=null){feedbackListener.remove();feedbackListener=null;}if(mapKeyConfigured&&heatmap!=null)heatmap.onDestroy();super.onDestroy();}
    @Override public void onLowMemory(){super.onLowMemory();if(mapKeyConfigured&&heatmap!=null)heatmap.onLowMemory();}
    @Override protected void onSaveInstanceState(@NonNull Bundle out){super.onSaveInstanceState(out);if(mapKeyConfigured&&heatmap!=null)heatmap.onSaveInstanceState(out);}

    private void openDetails(Complaint c){
        Intent intent=new Intent(this,ComplaintDetailsActivity.class);intent.putExtra(ComplaintDetailsActivity.EXTRA_COMPLAINT_ID,c.id);startActivity(intent);
    }

}
