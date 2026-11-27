package com.example.civicconnect.ui;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintRepository;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.PanelAccessPolicy;
import com.example.civicconnect.data.RoleSession;
import com.example.civicconnect.data.SmartTriage;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Citizen report composer. The outbox remains the source of truth for queued submissions. */
public class ReportActivity extends AppCompatActivity implements OnMapReadyCallback {
    public static final String EXTRA_PREFILL_CATEGORY="com.example.civicconnect.extra.PREFILL_CATEGORY";
    private static final long MAX_IMAGE_BYTES=8L*1024L*1024L;
    private static final int MAX_IMAGES=5;
    private AutoCompleteTextView category,ward;
    private com.google.android.material.textfield.TextInputLayout wardFieldLayout;
    private EditText title,description;
    private EditText address;
    private TextView photoName,locationText,stepLabel,triageHint;
    private LinearLayout photoPreview;
    private View submitButton,submitHint;
    private final List<String> localImagePaths=new ArrayList<>(),localImageMimeTypes=new ArrayList<>();
    private WardChoice selectedWard;
    private boolean photoCopying,hasLocation,userSelectedPriority;
    private int pendingReplaceIndex=-1;
    private File pendingCameraFile;
    private double latitude,longitude;
    private String severity="LOW";
    private FusedLocationProviderClient locationClient;
    private MapView mapView;
    private GoogleMap map;
    private Marker locationMarker;
    private final ExecutorService io=Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String> gallery=registerForActivityResult(new ActivityResultContracts.GetMultipleContents(),this::copyImagesToPrivateStorage);
    private final ActivityResultLauncher<String> replacementGallery=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{if(uri!=null&&pendingReplaceIndex>=0)copyReplacementToPrivateStorage(uri,pendingReplaceIndex);pendingReplaceIndex=-1;});
    private final ActivityResultLauncher<Uri> camera=registerForActivityResult(new ActivityResultContracts.TakePicture(),saved->{
        if(saved&&pendingCameraFile!=null&&pendingCameraFile.isFile()&&pendingCameraFile.length()>0&&pendingCameraFile.length()<MAX_IMAGE_BYTES){
            if(pendingReplaceIndex>=0){File old=new File(localImagePaths.set(pendingReplaceIndex,pendingCameraFile.getAbsolutePath()));if(old.isFile())old.delete();localImageMimeTypes.set(pendingReplaceIndex,"image/jpeg");}
            else if(localImagePaths.size()<MAX_IMAGES){localImagePaths.add(pendingCameraFile.getAbsolutePath());localImageMimeTypes.add("image/jpeg");}
            else pendingCameraFile.delete();photoName.setText(photoCountLabel()+" · saved for offline sync");renderImagePreviews();updateProgress();
        }else{if(pendingCameraFile!=null&&pendingCameraFile.exists())pendingCameraFile.delete();if(saved)Toast.makeText(this,"The camera photo is empty or exceeds 8 MiB.",Toast.LENGTH_LONG).show();}
        pendingCameraFile=null;pendingReplaceIndex=-1;
    });
    private final ActivityResultLauncher<Intent> review=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{if(result.getResultCode()==RESULT_OK){setResult(RESULT_OK);finish();}});
    private final ActivityResultLauncher<String> locationPermission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),granted->{
        if(granted)getLocation();else Toast.makeText(this,"Location permission denied. You can still pin a place on the map or continue without location.",Toast.LENGTH_LONG).show();
    });

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        String denial=authorizationError();
        if(denial!=null){Toast.makeText(this,denial,Toast.LENGTH_LONG).show();startActivity(new Intent(this,AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();return;}
        setContentView(R.layout.activity_report);
        category=findViewById(R.id.category);ward=findViewById(R.id.ward);wardFieldLayout=findViewById(R.id.wardFieldLayout);title=findViewById(R.id.title);description=findViewById(R.id.description);address=findViewById(R.id.address);
        photoName=findViewById(R.id.photoName);locationText=findViewById(R.id.locationText);photoPreview=findViewById(R.id.photoPreview);stepLabel=findViewById(R.id.stepLabel);triageHint=findViewById(R.id.triageHint);
        submitButton=findViewById(R.id.submit);submitHint=findViewById(R.id.submitHint);locationClient=LocationServices.getFusedLocationProviderClient(this);
        category.setText("Other",false);severity=SmartTriage.severity("","Other");selectPriority(severity,false);selectCategory("Other",false);
        bindCategoryCard(R.id.catRoads,"Roads");bindCategoryCard(R.id.catGarbage,"Garbage");bindCategoryCard(R.id.catWater,"Water");bindCategoryCard(R.id.catStreetlight,"Streetlight");bindCategoryCard(R.id.catDrainage,"Drainage");bindCategoryCard(R.id.catOther,"Other");
        String requestedCategory=getIntent().getStringExtra(EXTRA_PREFILL_CATEGORY);
        if("Roads".equals(requestedCategory)||"Garbage".equals(requestedCategory)||"Water".equals(requestedCategory)||"Streetlight".equals(requestedCategory)||"Drainage".equals(requestedCategory)||"Other".equals(requestedCategory)){
            category.setText(requestedCategory,false);severity=SmartTriage.severity("",requestedCategory);selectPriority(severity,false);selectCategory(requestedCategory,false);
        }
        findViewById(R.id.reportBack).setOnClickListener(v->onBackPressed());
        findViewById(R.id.photo).setOnClickListener(v->launchGallery());
        findViewById(R.id.photoUpload).setOnClickListener(v->launchGallery());
        findViewById(R.id.camera).setOnClickListener(v->launchCamera(-1));
        findViewById(R.id.location).setOnClickListener(v->{if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)getLocation();else locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION);});
        findViewById(R.id.manualLocation).setOnClickListener(v->showManualLocationDialog());
        bindPriority(R.id.priorityLow,"LOW");bindPriority(R.id.priorityMedium,"MEDIUM");bindPriority(R.id.priorityHigh,"HIGH");
        submitButton.setOnClickListener(v->submit());
        title.addTextChangedListener(watcher(()->{updateTriageHint();updateProgress();}));
        description.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){String guess=SmartTriage.classify(s.toString());if(!"Other".equals(guess))selectCategory(guess,false);if(!userSelectedPriority){severity=SmartTriage.severity(s.toString(),category.getText().toString());selectPriority(severity,false);}updateTriageHint();updateProgress();}
            public void afterTextChanged(android.text.Editable value){}
        });
        address.addTextChangedListener(watcher(this::updateTriageHint));
        loadWardDirectory();
        setupMap(state);
        updateTriageHint();
        updateProgress();
    }

    private android.text.TextWatcher watcher(Runnable update){return new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}public void afterTextChanged(android.text.Editable value){}};}

    private void bindCategoryCard(int viewId,String value){findViewById(viewId).setOnClickListener(v->{selectCategory(value,true);if(!userSelectedPriority){severity=SmartTriage.severity(description.getText().toString(),value);selectPriority(severity,false);}updateTriageHint();updateProgress();});}
    private void selectCategory(String value,boolean animate){
        category.setText(value,false);
        int[] ids={R.id.catRoads,R.id.catGarbage,R.id.catWater,R.id.catStreetlight,R.id.catDrainage,R.id.catOther};String[] names={"Roads","Garbage","Water","Streetlight","Drainage","Other"};
        for(int i=0;i<ids.length;i++){com.google.android.material.card.MaterialCardView card=findViewById(ids[i]);boolean selected=names[i].equals(value);card.setCardBackgroundColor(ContextCompat.getColor(this,selected?R.color.report_ice:R.color.report_cream));card.setStrokeColor(ContextCompat.getColor(this,selected?R.color.report_sky:R.color.report_line));card.setStrokeWidth(dp(selected?2:1));if(selected&&animate)card.animate().scaleX(1.03f).scaleY(1.03f).setDuration(110).withEndAction(()->card.animate().scaleX(1f).scaleY(1f).setDuration(110).start()).start();}
    }

    private void bindPriority(int viewId,String value){findViewById(viewId).setOnClickListener(v->{userSelectedPriority=true;severity=value;selectPriority(value,true);updateTriageHint();updateProgress();});}
    private void selectPriority(String value,boolean animate){
        int[] ids={R.id.priorityLow,R.id.priorityMedium,R.id.priorityHigh};String[] values={"LOW","MEDIUM","HIGH"};
        for(int i=0;i<ids.length;i++){com.google.android.material.card.MaterialCardView card=findViewById(ids[i]);boolean selected=values[i].equals(value);int color=selected?("HIGH".equals(value)?R.color.report_gold:R.color.report_sky):R.color.report_ice;card.setCardBackgroundColor(ContextCompat.getColor(this,color));card.setStrokeColor(ContextCompat.getColor(this,selected?R.color.report_sky_dark:R.color.report_line));card.setStrokeWidth(dp(selected?2:1));if(selected&&animate)card.animate().alpha(.82f).setDuration(100).withEndAction(()->card.animate().alpha(1f).setDuration(120).start()).start();}
    }

    private void updateProgress(){
        if(stepLabel==null)return;boolean details=title!=null&&title.getText().toString().trim().length()>=5&&description.getText().toString().trim().length()>=15;boolean evidence=hasLocation||!localImagePaths.isEmpty();int active=details?(evidence?3:2):1;
        int[] ids={R.id.stepOneDot,R.id.stepTwoDot,R.id.stepThreeDot};String[] labels={"ISSUE DETAILS","EVIDENCE & LOCATION","READY TO SUBMIT"};
        for(int i=0;i<ids.length;i++){TextView dot=findViewById(ids[i]);dot.setBackgroundResource(i<active?R.drawable.bg_report_step_active:R.drawable.bg_report_step_idle);dot.setTextColor(ContextCompat.getColor(this,i<active?R.color.report_navy:R.color.report_muted));}
        stepLabel.setText(labels[active-1]);
    }

    private void updateTriageHint(){
        if(triageHint==null||category==null||description==null)return;
        String text=description.getText()==null?"":description.getText().toString();
        String guess=SmartTriage.classify(text);
        ComplaintPriorityEngine.Assessment assessment=ComplaintPriorityEngine.assess(
                category.getText().toString(),title==null?"":title.getText().toString(),text,severity,
                address==null?"":address.getText().toString(),selectedWard==null?"":selectedWard.name);
        String categoryNote="Other".equals(guess)?"Category suggestion · review the selected category.":"Suggested category · "+guess+" · change it if needed.";
        triageHint.setText(categoryNote+"\nRule-based priority · "+assessment.priority+" — "+assessment.reason);
    }

    private void copyImagesToPrivateStorage(List<Uri> uris){
        if(uris==null||uris.isEmpty())return;
        if(uris.size()+localImagePaths.size()>MAX_IMAGES){Toast.makeText(this,"You can attach up to 5 photos to one report.",Toast.LENGTH_LONG).show();return;}
        photoCopying=true;photoName.setText("Saving photos securely on this device…");findViewById(R.id.photo).setEnabled(false);findViewById(R.id.camera).setEnabled(false);
        io.execute(()->{
            List<File> saved=new ArrayList<>();List<String> mimeTypes=new ArrayList<>();String error=null;
            try{
                File directory=new File(getFilesDir(),"complaint-images");if(!directory.exists()&&!directory.mkdirs())throw new java.io.IOException("Could not create the private photo folder.");
                for(Uri uri:uris){String mime=getContentResolver().getType(uri);if(!"image/jpeg".equals(mime)&&!"image/png".equals(mime)&&!"image/webp".equals(mime))throw new java.io.IOException("Choose JPEG, PNG, or WebP photos.");
                    String extension="image/png".equals(mime)?".png":"image/webp".equals(mime)?".webp":".jpg";File target=new File(directory,UUID.randomUUID()+extension);saved.add(target);
                    try(InputStream input=getContentResolver().openInputStream(uri);OutputStream output=new FileOutputStream(target)){if(input==null)throw new java.io.IOException("Could not open one of the selected photos.");byte[] buffer=new byte[8192];long total=0;int read;while((read=input.read(buffer))!=-1){total+=read;if(total>=MAX_IMAGE_BYTES)throw new ImageTooLargeException();output.write(buffer,0,read);}if(total==0)throw new java.io.IOException("A selected photo is empty.");}
                    mimeTypes.add(mime);
                }
            }catch(Exception ex){error=ex instanceof ImageTooLargeException?"Each photo must be smaller than 8 MiB.":(ex.getLocalizedMessage()==null?"Could not save the selected photos.":ex.getLocalizedMessage());for(File file:saved)file.delete();}
            final String failure=error;final List<File> completed=saved;final List<String> completedMimes=mimeTypes;
            runOnUiThread(()->{
                photoCopying=false;findViewById(R.id.photo).setEnabled(true);findViewById(R.id.camera).setEnabled(true);
                if(failure!=null){photoName.setText(photoCountLabel());Toast.makeText(this,failure,Toast.LENGTH_LONG).show();return;}
                for(int i=0;i<completed.size();i++){localImagePaths.add(completed.get(i).getAbsolutePath());localImageMimeTypes.add(completedMimes.get(i));}
                if(!localImagePaths.isEmpty()){photoName.setText(photoCountLabel()+" · saved for offline sync");renderImagePreviews();}
                updateProgress();
            });
        });
    }

    private String photoCountLabel(){return localImagePaths.isEmpty()?"Tap to add photo evidence":localImagePaths.size()+" photo"+(localImagePaths.size()==1?"":"s")+" selected";}
    private void launchGallery(){if(photoCopying)return;if(localImagePaths.size()>=MAX_IMAGES){Toast.makeText(this,"This report already has the maximum of 5 photos.",Toast.LENGTH_SHORT).show();return;}pendingReplaceIndex=-1;gallery.launch("image/*");}
    private void launchCamera(int replaceIndex){
        if(photoCopying)return;if(replaceIndex<0&&localImagePaths.size()>=MAX_IMAGES){Toast.makeText(this,"This report already has the maximum of 5 photos.",Toast.LENGTH_SHORT).show();return;}
        try{File directory=new File(getFilesDir(),"complaint-images");if(!directory.exists()&&!directory.mkdirs())throw new java.io.IOException("Could not create private image storage.");pendingCameraFile=new File(directory,UUID.randomUUID()+".jpg");pendingReplaceIndex=replaceIndex;Uri output=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".fileprovider",pendingCameraFile);camera.launch(output);}
        catch(Exception error){pendingCameraFile=null;pendingReplaceIndex=-1;Toast.makeText(this,"Camera could not be opened. You can select an image from your gallery.",Toast.LENGTH_LONG).show();}
    }
    private void chooseReplacement(int index){new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Update this photo").setItems(new String[]{"Take a replacement photo","Choose replacement from gallery","Remove photo"},(dialog,which)->{if(which==0)launchCamera(index);else if(which==1){pendingReplaceIndex=index;replacementGallery.launch("image/*");}else removePhoto(index);}).show();}
    private void copyReplacementToPrivateStorage(Uri uri,int index){
        String mime=getContentResolver().getType(uri);if(!"image/jpeg".equals(mime)&&!"image/png".equals(mime)&&!"image/webp".equals(mime)){Toast.makeText(this,"Choose a JPEG, PNG, or WebP image.",Toast.LENGTH_LONG).show();return;}
        photoCopying=true;photoName.setText("Replacing photo securely…");findViewById(R.id.photo).setEnabled(false);findViewById(R.id.camera).setEnabled(false);
        io.execute(()->{File target=null;String error=null;try{File directory=new File(getFilesDir(),"complaint-images");if(!directory.exists()&&!directory.mkdirs())throw new java.io.IOException("Could not create private image storage.");String ext="image/png".equals(mime)?".png":"image/webp".equals(mime)?".webp":".jpg";target=new File(directory,UUID.randomUUID()+ext);try(InputStream input=getContentResolver().openInputStream(uri);OutputStream output=new FileOutputStream(target)){if(input==null)throw new java.io.IOException("Could not read the selected image.");byte[] bytes=new byte[8192];long size=0;int count;while((count=input.read(bytes))!=-1){size+=count;if(size>=MAX_IMAGE_BYTES)throw new ImageTooLargeException();output.write(bytes,0,count);}if(size==0)throw new java.io.IOException("The selected image is empty.");}}catch(Exception ex){error=ex instanceof ImageTooLargeException?"Each photo must be smaller than 8 MiB.":(ex.getLocalizedMessage()==null?"Could not replace the photo.":ex.getLocalizedMessage());if(target!=null)target.delete();}final File result=target;final String failure=error;runOnUiThread(()->{photoCopying=false;findViewById(R.id.photo).setEnabled(true);findViewById(R.id.camera).setEnabled(true);if(failure!=null){Toast.makeText(this,failure,Toast.LENGTH_LONG).show();photoName.setText(photoCountLabel());return;}if(index<0||index>=localImagePaths.size()){result.delete();return;}File old=new File(localImagePaths.set(index,result.getAbsolutePath()));if(old.isFile())old.delete();localImageMimeTypes.set(index,mime);photoName.setText(photoCountLabel()+" · saved for offline sync");renderImagePreviews();updateProgress();});});
    }
    private void removePhoto(int index){if(index<0||index>=localImagePaths.size())return;File old=new File(localImagePaths.remove(index));if(old.isFile())old.delete();localImageMimeTypes.remove(index);photoName.setText(photoCountLabel());renderImagePreviews();updateProgress();}

    private void renderImagePreviews(){
        photoPreview.removeAllViews();for(int i=0;i<localImagePaths.size();i++){
            final int index=i;FrameLayout frame=new FrameLayout(this);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(88),dp(88));params.setMarginEnd(dp(8));frame.setLayoutParams(params);frame.setBackgroundResource(R.drawable.bg_report_card);frame.setClipToOutline(true);
            ImageView image=new ImageView(this);image.setImageURI(Uri.fromFile(new File(localImagePaths.get(i))));image.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
            TextView replace=new TextView(this);replace.setText("↻");replace.setTextColor(ContextCompat.getColor(this,R.color.report_navy));replace.setTextSize(17);replace.setGravity(Gravity.CENTER);replace.setBackgroundResource(R.drawable.bg_report_step_active);FrameLayout.LayoutParams replaceParams=new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.TOP|Gravity.START);replaceParams.setMargins(dp(4),dp(4),0,0);frame.addView(replace,replaceParams);replace.setContentDescription("Replace photo");replace.setOnClickListener(v->chooseReplacement(index));
            TextView remove=new TextView(this);remove.setText("×");remove.setTextColor(ContextCompat.getColor(this,R.color.report_navy));remove.setTextSize(18);remove.setGravity(Gravity.CENTER);remove.setBackgroundResource(R.drawable.bg_report_step_active);FrameLayout.LayoutParams removeParams=new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.TOP|Gravity.END);removeParams.setMargins(0,dp(4),dp(4),0);frame.addView(remove,removeParams);remove.setOnClickListener(v->removePhoto(index));image.setOnClickListener(v->chooseReplacement(index));
            photoPreview.addView(frame);
        }
    }

    private void setupMap(Bundle state){
        mapView=findViewById(R.id.reportMap);if(!hasMapsKey()){mapView.setVisibility(View.GONE);findViewById(R.id.mapUnavailable).setVisibility(View.VISIBLE);return;}
        mapView.onCreate(state);mapView.setVisibility(View.VISIBLE);findViewById(R.id.mapUnavailable).setVisibility(View.GONE);mapView.getMapAsync(this);
    }

    private boolean hasMapsKey(){try{ApplicationInfo info=getPackageManager().getApplicationInfo(getPackageName(),PackageManager.GET_META_DATA);String key=info.metaData==null?null:info.metaData.getString("com.google.android.geo.API_KEY");return key!=null&&!key.trim().isEmpty()&&!key.contains("${");}catch(PackageManager.NameNotFoundException ignored){return false;}}

    @Override public void onMapReady(GoogleMap googleMap){
        map=googleMap;map.getUiSettings().setZoomControlsEnabled(true);map.getUiSettings().setCompassEnabled(true);
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED){try{map.setMyLocationEnabled(true);}catch(SecurityException ignored){}}
        map.setOnMapClickListener(point->setPinnedLocation(point,true));
        map.setOnMarkerDragListener(new GoogleMap.OnMarkerDragListener(){public void onMarkerDragStart(Marker marker){}public void onMarkerDrag(Marker marker){}public void onMarkerDragEnd(Marker marker){setPinnedLocation(marker.getPosition(),false);}});
        if(hasLocation)setPinnedLocation(new LatLng(latitude,longitude),false);
    }

    private void setPinnedLocation(LatLng point,boolean moveCamera){setPinnedLocation(point,moveCamera,true);}

    private void setPinnedLocation(LatLng point,boolean moveCamera,boolean allowReverseGeocoding){
        latitude=point.latitude;longitude=point.longitude;hasLocation=true;
        if(map!=null){if(locationMarker==null)locationMarker=map.addMarker(new MarkerOptions().position(point).title("Civic issue location").draggable(true));else locationMarker.setPosition(point);if(moveCamera)map.animateCamera(CameraUpdateFactory.newLatLngZoom(point,16f));}
        locationText.setText(String.format(Locale.getDefault(),"Pinned location · %.5f, %.5f  ·  tap map or drag pin to adjust",latitude,longitude));
        if(!allowReverseGeocoding){locationText.setText("Test GPS location detected · verify the pin and enter your local address before submitting.");}
        else if(address.getText().toString().trim().isEmpty()&&Geocoder.isPresent())io.execute(()->{try{List<Address> found=new Geocoder(getApplicationContext(),Locale.getDefault()).getFromLocation(latitude,longitude,1);if(found!=null&&!found.isEmpty()){Address place=found.get(0);String line=place.getAddressLine(0);if(line!=null&&!line.trim().isEmpty())runOnUiThread(()->{if(address.getText().toString().trim().isEmpty())address.setText(line);});}}catch(Exception ignored){}});
        updateProgress();
    }

    private void showManualLocationDialog(){
        android.widget.LinearLayout fields=new android.widget.LinearLayout(this);fields.setOrientation(android.widget.LinearLayout.VERTICAL);int pad=dp(22);fields.setPadding(pad,dp(8),pad,0);
        com.google.android.material.textfield.TextInputLayout latLayout=new com.google.android.material.textfield.TextInputLayout(this);latLayout.setHint("Latitude");latLayout.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);com.google.android.material.textfield.TextInputEditText latInput=new com.google.android.material.textfield.TextInputEditText(this);latInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);if(hasLocation)latInput.setText(String.valueOf(latitude));latLayout.addView(latInput);fields.addView(latLayout);
        com.google.android.material.textfield.TextInputLayout lonLayout=new com.google.android.material.textfield.TextInputLayout(this);lonLayout.setHint("Longitude");lonLayout.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);com.google.android.material.textfield.TextInputEditText lonInput=new com.google.android.material.textfield.TextInputEditText(this);lonInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);if(hasLocation)lonInput.setText(String.valueOf(longitude));lonLayout.addView(lonInput);LinearLayout.LayoutParams lonParams=new LinearLayout.LayoutParams(-1,-2);lonParams.topMargin=dp(10);fields.addView(lonLayout,lonParams);
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder=new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Choose report coordinates").setMessage("Enter the latitude and longitude for the issue location.").setView(fields).setNegativeButton("Cancel",(dialog,which)->{}).setPositiveButton("Pin location",null);androidx.appcompat.app.AlertDialog dialog=builder.create();dialog.setOnShowListener(ignored->dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{double lat=Double.parseDouble(latInput.getText().toString().trim()),lon=Double.parseDouble(lonInput.getText().toString().trim());if(lat < -90||lat>90||lon < -180||lon>180){latLayout.setError("Latitude must be −90 to 90");lonLayout.setError("Longitude must be −180 to 180");return;}latLayout.setError(null);lonLayout.setError(null);setPinnedLocation(new LatLng(lat,lon),true);dialog.dismiss();}catch(NumberFormatException error){latLayout.setError("Enter a valid coordinate");lonLayout.setError("Enter a valid coordinate");}}));dialog.show();
    }

    private void getLocation(){
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return;
        locationText.setText("Finding your location…");
        locationClient.getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,null).addOnSuccessListener(location->{if(location==null){locationText.setText("Location unavailable. Check GPS or pin a place on the map.");return;}boolean simulated=androidx.core.location.LocationCompat.isMock(location);setPinnedLocation(new LatLng(location.getLatitude(),location.getLongitude()),true,!simulated);}).addOnFailureListener(error->locationClient.getLastLocation().addOnSuccessListener(location->{if(location==null){locationText.setText("Could not get location. Pin a place on the map or continue without location.");return;}boolean simulated=androidx.core.location.LocationCompat.isMock(location);setPinnedLocation(new LatLng(location.getLatitude(),location.getLongitude()),true,!simulated);}));
    }

    private void submit(){
        if(photoCopying){Toast.makeText(this,"Wait for the selected photos to finish saving.",Toast.LENGTH_SHORT).show();return;}
        String t=title.getText().toString().trim(),d=description.getText().toString().trim(),cat=category.getText().toString().trim();
        if(t.length()<5){title.setError("Enter a clear title (at least 5 characters)");title.requestFocus();scrollTo(title);return;}
        if(d.length()<15){description.setError("Add a little more detail (at least 15 characters)");description.requestFocus();scrollTo(description);return;}
        if(cat.isEmpty()){Toast.makeText(this,"Choose an issue category.",Toast.LENGTH_SHORT).show();scrollTo(findViewById(R.id.catRoads));return;}
        Complaint complaint=new Complaint();complaint.id="CC-"+UUID.randomUUID().toString().toUpperCase(Locale.ROOT);complaint.userId=HomeFragment.uid();complaint.title=t;complaint.description=d;complaint.category=cat;
        complaint.severity=severity;complaint.latitude=hasLocation?latitude:0;complaint.longitude=hasLocation?longitude:0;
        complaint.address=address.getText().toString().trim();
        if(selectedWard!=null){complaint.wardId=selectedWard.id;complaint.wardName=selectedWard.name;}
        complaint.localImagePaths.addAll(localImagePaths);complaint.localImageMimeTypes.addAll(localImageMimeTypes);
        if(!localImagePaths.isEmpty()){complaint.localImagePath=localImagePaths.get(0);complaint.localImageMimeType=localImageMimeTypes.get(0);}
        Intent reviewIntent=new Intent(this,ReportReviewActivity.class);reviewIntent.putExtra(ReportReviewActivity.EXTRA_ID,complaint.id);reviewIntent.putExtra(ReportReviewActivity.EXTRA_USER_ID,complaint.userId);reviewIntent.putExtra(ReportReviewActivity.EXTRA_TITLE,complaint.title);reviewIntent.putExtra(ReportReviewActivity.EXTRA_DESCRIPTION,complaint.description);reviewIntent.putExtra(ReportReviewActivity.EXTRA_CATEGORY,complaint.category);reviewIntent.putExtra(ReportReviewActivity.EXTRA_SEVERITY,complaint.severity);reviewIntent.putExtra(ReportReviewActivity.EXTRA_LATITUDE,complaint.latitude);reviewIntent.putExtra(ReportReviewActivity.EXTRA_LONGITUDE,complaint.longitude);reviewIntent.putExtra(ReportReviewActivity.EXTRA_HAS_LOCATION,hasLocation);reviewIntent.putExtra(ReportReviewActivity.EXTRA_ADDRESS,complaint.address);reviewIntent.putExtra(ReportReviewActivity.EXTRA_WARD_ID,complaint.wardId);reviewIntent.putExtra(ReportReviewActivity.EXTRA_WARD_NAME,complaint.wardName);reviewIntent.putStringArrayListExtra(ReportReviewActivity.EXTRA_IMAGE_PATHS,new ArrayList<>(localImagePaths));reviewIntent.putStringArrayListExtra(ReportReviewActivity.EXTRA_IMAGE_MIMES,new ArrayList<>(localImageMimeTypes));review.launch(reviewIntent);
    }
    private void scrollTo(View target){ScrollView scroll=findViewById(R.id.reportScroll);scroll.post(()->scroll.smoothScrollTo(0,target.getTop()));}

    private String authorizationError(){
        if(FirebaseApp.getApps(this).isEmpty())return "Firebase is unavailable. Connect to the internet and sign in before reporting an issue.";
        FirebaseUser user;try{user=FirebaseAuth.getInstance().getCurrentUser();}catch(IllegalStateException error){user=null;}
        if(user==null)return "Connect to the internet and sign in with a Firebase citizen account before reporting an issue.";
        return PanelAccessPolicy.canOpenCitizenPanel(true,true,RoleSession.hasRole(this,user.getUid(),ComplaintWorkflow.CITIZEN))?null:"Only authorized citizen accounts can submit reports.";
    }

    private void loadWardDirectory(){
        if(FirebaseApp.getApps(this).isEmpty())return;
        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("Wards").get(com.google.firebase.firestore.Source.SERVER).addOnSuccessListener(snapshot->{
            List<WardChoice> choices=new ArrayList<>();List<String> labels=new ArrayList<>();for(com.google.firebase.firestore.DocumentSnapshot doc:snapshot){String name=doc.getString("wardName");if(name==null||name.trim().isEmpty())name=doc.getString("name");if(name!=null&&!name.trim().isEmpty()){WardChoice choice=new WardChoice(doc.getId(),name.trim());choices.add(choice);labels.add(choice.name);}}
            ward.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));ward.setOnItemClickListener((parent,view,position,id)->{selectedWard=choices.get(position);updateTriageHint();});if(choices.isEmpty())wardFieldLayout.setHelperText("No verified ward list yet; location coordinates will still be saved.");
        }).addOnFailureListener(error->wardFieldLayout.setHelperText("Ward list unavailable; location coordinates can still be saved."));
    }

    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}
    private static final class WardChoice{final String id,name;WardChoice(String id,String name){this.id=id;this.name=name;}}
    @Override protected void onStart(){super.onStart();if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onStart();}
    @Override protected void onResume(){super.onResume();if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onResume();}
    @Override protected void onPause(){if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onPause();super.onPause();}
    @Override protected void onStop(){if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onStop();super.onStop();}
    @Override protected void onSaveInstanceState(Bundle state){if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onSaveInstanceState(state);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onDestroy();io.shutdownNow();super.onDestroy();}
    @Override public void onLowMemory(){super.onLowMemory();if(mapView!=null&&mapView.getVisibility()==View.VISIBLE)mapView.onLowMemory();}
    private static final class ImageTooLargeException extends Exception { }
}
