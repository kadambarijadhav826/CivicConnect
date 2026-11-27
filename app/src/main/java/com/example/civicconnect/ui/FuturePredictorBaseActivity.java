package com.example.civicconnect.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.location.Location;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.civicconnect.R;
import com.example.civicconnect.data.AdminClaimPolicy;
import com.example.civicconnect.data.AccountProfileValidator;
import com.example.civicconnect.data.CivicHotspot;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.PredictorEngine;
import com.example.civicconnect.data.RoleSession;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared presentation with independent, verified citizen/admin entry activities. */
public abstract class FuturePredictorBaseActivity extends AppCompatActivity implements OnMapReadyCallback {
    private FirebaseFirestore db;
    private FirebaseUser user;
    private boolean admin;
    private MapView mapView;
    private GoogleMap googleMap;
    private TextView stateText, tasksText;
    private HotspotAdapter adapter;
    private final List<CivicHotspot> hotspots = new ArrayList<>();
    private final List<Map<String,Object>> tasks = new ArrayList<>();
    private Location citizenLocation;
    private boolean initialCameraPositioned;
    private final ActivityResultLauncher<String[]> locationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> loadCitizenLocation());
    protected abstract boolean isAdminPanel();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        admin = isAdminPanel();
        user = FirebaseAuth.getInstance().getCurrentUser();
        if (FirebaseApp.getApps(this).isEmpty() || user == null) { deny("Sign in to CivicConnect before opening this feature."); return; }
        setContentView(R.layout.activity_future_predictor);
        db = FirebaseFirestore.getInstance();
        TextView heading = findViewById(R.id.predictorHeading);
        heading.setText(admin ? "Civic Future Predictor · Admin" : "Nearby civic outlook");
        findViewById(R.id.predictorAction).setVisibility(admin ? View.VISIBLE : View.GONE);
        findViewById(R.id.predictorAction).setOnClickListener(v -> refreshAnalysis());
        stateText = findViewById(R.id.predictorState);
        tasksText = findViewById(R.id.maintenanceUpdates);
        tasksText.setOnClickListener(v -> startActivity(new Intent(this,admin?MaintenanceAdminActivity.class:MaintenanceCitizenActivity.class)));
        adapter = new HotspotAdapter(hotspots, admin, new HotspotAdapter.Actions() {
            @Override public void onEvidence(CivicHotspot hotspot) { submitEvidence(hotspot); }
            @Override public void onPublish(CivicHotspot hotspot) { togglePublication(hotspot); }
            @Override public void onTask(CivicHotspot hotspot) { createTask(hotspot); }
            @Override public void onViewEvidence(CivicHotspot hotspot) { showEvidence(hotspot); }
        });
        RecyclerView list = findViewById(R.id.hotspotList);
        list.setLayoutManager(new LinearLayoutManager(this)); list.setAdapter(adapter);
        mapView = findViewById(R.id.hotspotMap);
        if(mapsKeyConfigured()){mapView.onCreate(state);mapView.getMapAsync(this);}
        else{mapView.setVisibility(View.GONE);mapView=null;findViewById(R.id.mapKeyPlaceholder).setVisibility(View.VISIBLE);}
        if (admin) verifyAdmin(); else verifyCitizen();
    }

    private void verifyCitizen() {
        if (!RoleSession.hasRole(this, user.getUid(), ComplaintWorkflow.CITIZEN)) { deny("Only an authenticated citizen can view published civic outlooks."); return; }
        user.getIdToken(true).addOnSuccessListener(token -> db.collection("Users").document(user.getUid()).get(Source.SERVER).addOnSuccessListener(profile -> {
            String role=profile.getString("role");
            if(!profile.exists()||!AccountProfileValidator.isValid(role,profile.getString("email"),user.getEmail())
                    ||!AdminClaimPolicy.isAuthorizedRole(role,token.getClaims())||!ComplaintWorkflow.CITIZEN.equals(role)){
                deny("Your current Firebase profile is not authorized for the Citizen predictor.");return;
            }
            RoleSession.save(this,user.getUid(),role);
            boolean fine=ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
            boolean coarse=ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
            if(!fine&&!coarse)locationPermission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION});
            else loadCitizenLocation();
            loadPublished();
        }).addOnFailureListener(error->deny("Could not verify your Citizen role. Check your connection.")))
                .addOnFailureListener(error->deny("Could not refresh your Firebase session. Sign in again."));
    }

    private void verifyAdmin() {
        user.reload().addOnSuccessListener(unused -> {
            if (!user.isEmailVerified()) { deny("Verify your email before opening administrator predictions."); return; }
            user.getIdToken(true).addOnSuccessListener(token -> db.collection("Users").document(user.getUid()).get(Source.SERVER)
                    .addOnSuccessListener(profile -> {
                        if (!profile.exists() || !AdminClaimPolicy.isAdminAuthorized(profile.getString("role"), user.isEmailVerified(), token.getClaims())) {
                            deny("Administrator access requires a trusted Firebase admin claim."); return;
                        }
                        RoleSession.save(this, user.getUid(), "admin"); refreshAnalysis(); loadTasks(true);
                    }).addOnFailureListener(error -> deny("Could not verify administrator access. Check your connection.")))
                    .addOnFailureListener(error -> deny("Could not refresh administrator authorization. Sign in again."));
        }).addOnFailureListener(error -> deny("Could not refresh account verification. Check your connection."));
    }

    private void refreshAnalysis() {
        stateText.setText("Analyzing stored complaint records…");
        db.collection("Complaints").get(Source.SERVER).addOnSuccessListener(snapshot -> {
            List<Complaint> records = new ArrayList<>();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                Complaint c = Complaint.fromMap(doc.getData() == null ? Collections.emptyMap() : doc.getData());
                c.id = doc.getId(); records.add(c);
            }
            PredictorEngine.Analysis analysis = PredictorEngine.analyze(records, System.currentTimeMillis());
            db.collection("CivicHotspots").get(Source.SERVER).addOnSuccessListener(old -> {
                Map<String,Boolean> published = new HashMap<>();
                for (DocumentSnapshot doc : old.getDocuments()) published.put(doc.getId(), Boolean.TRUE.equals(doc.getBoolean("isPublished")));
                hotspots.clear();
                java.util.Set<String> currentIds=new java.util.HashSet<>();for(CivicHotspot h:analysis.hotspots)currentIds.add(h.id);
                for(DocumentSnapshot stale:old.getDocuments())if(!currentIds.contains(stale.getId()))stale.getReference().update("isActive",false,"isPublished",false,"supersededAt",System.currentTimeMillis());
                int highAlerts=0;
                for (CivicHotspot h : analysis.hotspots) {
                    Boolean wasPublished=published.get(h.id);h.published=wasPublished!=null&&wasPublished;h.active=true;hotspots.add(h);
                    db.collection("CivicHotspots").document(h.id).set(h.toMap(), SetOptions.merge())
                            .addOnFailureListener(error -> Toast.makeText(this, "Could not save predictor result. Check Firestore rules.", Toast.LENGTH_LONG).show());
                    if ("HIGH".equals(h.riskLevel)) { highAlerts++; createAlert(h); }
                }
                String alertSummary=admin?"\nEarly-warning alerts currently supported by data: "+highAlerts+" HIGH-risk hotspot(s).":"";
                stateText.setText(analysis.message + alertSummary + "\nRule-based recurrence signal · last 180 days · 0.01° approximate grid unless a stored ward is present. At least 3 reports across 2 months per hotspot. This is not an ML prediction.");
                filterNearby(); renderMarkers(); adapter.notifyDataSetChanged();
            }).addOnFailureListener(error -> stateText.setText("Could not read saved publication settings. Check Firestore rules and connection."));
        }).addOnFailureListener(error -> stateText.setText("Historical complaint data is unavailable. Connect to Firebase and retry; no predictions were generated."));
    }

    private void createAlert(CivicHotspot h) {
        Map<String,Object> alert = new HashMap<>(); alert.put("hotspotId", h.id); alert.put("riskLevel", h.riskLevel);
        alert.put("category", h.category); alert.put("areaLabel", h.areaLabel); alert.put("reportCount", h.complaintCount);
        alert.put("recent30DayCount", h.recent30DayCount); alert.put("status", "OPEN"); alert.put("updatedAt", System.currentTimeMillis());
        db.collection("PredictorAlerts").document(h.id).set(alert, SetOptions.merge());
    }

    private void togglePublication(CivicHotspot h) {
        boolean publish = !h.published;
        db.collection("CivicHotspots").document(h.id).update("isPublished", publish, "publishedBy", user.getUid(), "publishedAt", System.currentTimeMillis())
                .addOnSuccessListener(unused -> { h.published = publish; adapter.notifyDataSetChanged(); Toast.makeText(this, publish ? "Verified recurring signal published to citizens." : "Signal unpublished.", Toast.LENGTH_SHORT).show(); })
                .addOnFailureListener(error -> Toast.makeText(this, "Could not change publication. Verify admin access and connection.", Toast.LENGTH_LONG).show());
    }

    private void createTask(CivicHotspot h) {
        Intent intent=new Intent(this,MaintenanceAdminActivity.class);intent.putExtra("prefillTitle",h.category+" maintenance · "+h.areaLabel);intent.putExtra("prefillArea",h.areaLabel);intent.putExtra("prefillCategory",h.category);intent.putExtra("prefillHotspotId",h.id);intent.putExtra("prefillLatitude",h.latitude);intent.putExtra("prefillLongitude",h.longitude);startActivity(intent);
    }

    private void loadPublished() {
        db.collection("CivicHotspots").whereEqualTo("isPublished",true).whereEqualTo("isActive",true).get(Source.SERVER).addOnSuccessListener(snapshot -> {
            hotspots.clear(); for (DocumentSnapshot doc : snapshot) hotspots.add(CivicHotspot.fromMap(doc.getData()));
            stateText.setText(hotspots.isEmpty()?"No verified recurring hotspots have been published yet.":"Published recurring issues from stored reports. Distance filtering uses your location when permission is available.");
            filterNearby(); renderMarkers(); adapter.notifyDataSetChanged(); loadTasks(false);
        }).addOnFailureListener(error -> stateText.setText("Published civic outlooks could not be loaded. Connect to the internet and retry."));
    }

    private void loadTasks(boolean adminView) {
        com.google.firebase.firestore.Query query=adminView?db.collection("PreventiveMaintenanceTasks"):db.collection("PreventiveMaintenanceTasks").whereEqualTo("isPublished",true);
        query.get(Source.SERVER).addOnSuccessListener(snapshot -> {
            tasks.clear(); StringBuilder text=new StringBuilder("Preventive maintenance updates");
            for(DocumentSnapshot doc:snapshot){Map<String,Object> data=doc.getData();if(data!=null){Map<String,Object> item=new HashMap<>(data);item.put("_id",doc.getId());tasks.add(item);text.append("\n• ").append(data.get("title")).append(" · ").append(data.get("status")).append(" · ").append(data.get("areaLabel"));}}
            tasksText.setText("Preventive maintenance  ·  "+tasks.size()+" update"+(tasks.size()==1?"":"s")+"  ·  Tap to view");
        }).addOnFailureListener(error -> tasksText.setText("Maintenance updates unavailable. Check your connection."));
    }

    private void manageMaintenance() {
        startActivity(new Intent(this,MaintenanceAdminActivity.class));
    }

    private boolean mapsKeyConfigured(){
        try { android.content.pm.ApplicationInfo info=getPackageManager().getApplicationInfo(getPackageName(),PackageManager.GET_META_DATA);String key=info.metaData==null?null:info.metaData.getString("com.google.android.geo.API_KEY");return key!=null&&!key.trim().isEmpty(); }
        catch(Exception ignored){return false;}
    }

    private void submitEvidence(CivicHotspot h) {
        EditText input=new EditText(this); input.setHint("Describe what you observed (at least 10 characters)"); input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(this).setTitle("Submit local evidence").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Submit",(d,w)->{
            String description=input.getText().toString().trim(); if(description.length()<10){Toast.makeText(this,"Please add more detail.",Toast.LENGTH_SHORT).show();return;}
            Map<String,Object> evidence=new HashMap<>(); evidence.put("hotspotId",h.id);evidence.put("userId",user.getUid());evidence.put("description",description);evidence.put("createdAt",System.currentTimeMillis());evidence.put("latitude",citizenLocation==null?null:citizenLocation.getLatitude());evidence.put("longitude",citizenLocation==null?null:citizenLocation.getLongitude());
            db.collection("HotspotEvidence").add(evidence).addOnSuccessListener(ref->Toast.makeText(this,"Evidence submitted for administrator review.",Toast.LENGTH_LONG).show()).addOnFailureListener(error->Toast.makeText(this,"Evidence could not be sent. Check your connection.",Toast.LENGTH_LONG).show());
        }).show();
    }

    private void showEvidence(CivicHotspot h) {
        db.collection("HotspotEvidence").whereEqualTo("hotspotId",h.id).get(Source.SERVER).addOnSuccessListener(snapshot->{StringBuilder text=new StringBuilder();for(DocumentSnapshot doc:snapshot){String line=doc.getString("description");if(line!=null)text.append("• ").append(line).append("\n\n");}new AlertDialog.Builder(this).setTitle("Community evidence").setMessage(text.length()==0?"No evidence submitted yet.":text.toString()).setPositiveButton("Close",null).show();}).addOnFailureListener(error->Toast.makeText(this,"Evidence is unavailable.",Toast.LENGTH_SHORT).show());
    }

    private void loadCitizenLocation() {
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
        LocationServices.getFusedLocationProviderClient(this).getLastLocation().addOnSuccessListener(location->{citizenLocation=location;filterNearby();renderMarkers();adapter.notifyDataSetChanged();});
    }
    private void filterNearby() { if(!admin && citizenLocation!=null){List<CivicHotspot> nearby=new ArrayList<>();for(CivicHotspot h:hotspots)if(distanceKm(citizenLocation.getLatitude(),citizenLocation.getLongitude(),h.latitude,h.longitude)<=10)nearby.add(h);/* Keep all published records if no nearby signal exists so the map does not hide verified context. */if(!nearby.isEmpty()){adapter.setVisible(nearby);return;}}adapter.setVisible(hotspots); }
    private static double distanceKm(double a,double b,double c,double d){float[] result=new float[1];Location.distanceBetween(a,b,c,d,result);return result[0]/1000.0;}
    private void renderMarkers(){
        if(googleMap==null)return;googleMap.clear();List<MapCluster> clusters=clusterHotspots();
        for(MapCluster cluster:clusters){
            String title=cluster.members.size()>1?cluster.members.size()+" recurring signals · "+cluster.risk+" risk":cluster.members.get(0).category+" · "+cluster.risk+" risk";
            String snippet=cluster.members.size()>1?cluster.reports+" stored complaints · tap to inspect cluster":cluster.members.get(0).areaLabel+" · "+cluster.reports+" stored complaints";
            Marker marker=googleMap.addMarker(new MarkerOptions().position(new LatLng(cluster.latitude,cluster.longitude)).title(title).snippet(snippet).icon(BitmapDescriptorFactory.fromBitmap(clusterIcon(cluster.members.size(),cluster.risk))));
            if(marker!=null)marker.setTag(cluster);
        }
        if(!initialCameraPositioned&&!hotspots.isEmpty()){initialCameraPositioned=true;CivicHotspot first=hotspots.get(0);googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(first.latitude,first.longitude),11f));}
    }

    private List<MapCluster> clusterHotspots(){
        List<MapCluster> result=new ArrayList<>();if(googleMap==null)return result;
        float zoom=googleMap.getCameraPosition().zoom;double radius=Math.max(80d,Math.min(2500d,2000d/Math.pow(2d,Math.max(0d,zoom-10d))));
        for(CivicHotspot hotspot:hotspots){MapCluster nearest=null;double nearestDistance=Double.MAX_VALUE;
            for(MapCluster candidate:result){double distance=distanceMeters(hotspot.latitude,hotspot.longitude,candidate.latitude,candidate.longitude);if(distance<=radius&&distance<nearestDistance){nearest=candidate;nearestDistance=distance;}}
            if(nearest==null){nearest=new MapCluster();result.add(nearest);}nearest.add(hotspot);
        }
        return result;
    }
    private static double distanceMeters(double lat1,double lon1,double lat2,double lon2){double earth=6371000d;double dLat=Math.toRadians(lat2-lat1),dLon=Math.toRadians(lon2-lon1);double a=Math.sin(dLat/2)*Math.sin(dLat/2)+Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.sin(dLon/2)*Math.sin(dLon/2);return earth*2*Math.atan2(Math.sqrt(a),Math.sqrt(1-a));}
    private Bitmap clusterIcon(int count,String risk){int fill="HIGH".equals(risk)?0xFFD7B77A:"MEDIUM".equals(risk)?0xFF254637:0xFF36A879;int text="MEDIUM".equals(risk)?0xFFF5F1E8:0xFF172720;int size=(int)(48*getResources().getDisplayMetrics().density);Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xAA172720);canvas.drawCircle(size/2f,size/2f,size*.46f,p);p.setColor(fill);canvas.drawCircle(size/2f,size/2f,size*.36f,p);if(count>1){String label=count>99?"99+":String.valueOf(count);p.setColor(text);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));p.setTextSize(size*(label.length()>2?.27f:.34f));canvas.drawText(label,size/2f,size*.50f-p.ascent()/2f-p.descent()/2f,p);}return bitmap;}
    private void showMarkerDetails(Marker marker){Object tag=marker.getTag();if(!(tag instanceof MapCluster))return;MapCluster cluster=(MapCluster)tag;if(cluster.members.size()==1){showHotspotDetails(cluster.members.get(0));return;}String[] labels=new String[cluster.members.size()];for(int i=0;i<labels.length;i++){CivicHotspot h=cluster.members.get(i);labels[i]=h.category+" · "+h.riskLevel+" · "+h.complaintCount+" reports";}new AlertDialog.Builder(this).setTitle(cluster.members.size()+" nearby recurring signals").setMessage(cluster.reports+" historical reports · worst risk "+cluster.risk+"\nSelect a signal for its recurrence details.").setItems(labels,(dialog,which)->showHotspotDetails(cluster.members.get(which))).setNeutralButton("Zoom in",(dialog,which)->googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(cluster.latitude,cluster.longitude),Math.min(googleMap.getCameraPosition().zoom+2f,19f)))).setNegativeButton("Close",null).show();}
    private void showHotspotDetails(CivicHotspot hotspot){String message="Risk level: "+hotspot.riskLevel+"\nStored reports: "+hotspot.complaintCount+"\nDistinct months: "+hotspot.distinctMonths+"\nReports in last 30 days: "+hotspot.recent30DayCount+"\nArea: "+hotspot.areaLabel+"\nAnalysis: previous 180 days · explainable recurring-count rules";new AlertDialog.Builder(this).setTitle(hotspot.category+" recurring signal").setMessage(message).setPositiveButton("Close",null).show();}
    private static final class MapCluster{final List<CivicHotspot> members=new ArrayList<>();double latitude,longitude;int reports;String risk="LOW";void add(CivicHotspot h){int n=members.size();latitude=(latitude*n+h.latitude)/(n+1);longitude=(longitude*n+h.longitude)/(n+1);members.add(h);reports+=h.complaintCount;if(riskScore(h.riskLevel)>riskScore(risk))risk=h.riskLevel;}private static int riskScore(String s){return "HIGH".equals(s)?3:"MEDIUM".equals(s)?2:1;}}
    private void deny(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();startActivity(new Intent(this,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NEW_TASK));finish();}
    @Override public void onMapReady(@NonNull GoogleMap map){googleMap=map;googleMap.getUiSettings().setZoomControlsEnabled(true);googleMap.getUiSettings().setMapToolbarEnabled(true);googleMap.setOnCameraIdleListener(this::renderMarkers);googleMap.setOnMarkerClickListener(marker->{showMarkerDetails(marker);return true;});renderMarkers();}
    @Override protected void onStart(){super.onStart();if(mapView!=null)mapView.onStart();}
    @Override protected void onResume(){super.onResume();if(mapView!=null)mapView.onResume();}
    @Override protected void onPause(){if(mapView!=null)mapView.onPause();super.onPause();}
    @Override protected void onStop(){if(mapView!=null)mapView.onStop();super.onStop();}
    @Override protected void onDestroy(){if(mapView!=null)mapView.onDestroy();super.onDestroy();}
    @Override public void onLowMemory(){super.onLowMemory();if(mapView!=null)mapView.onLowMemory();}
    @Override protected void onSaveInstanceState(@NonNull Bundle out){super.onSaveInstanceState(out);if(mapView!=null)mapView.onSaveInstanceState(out);}
}
