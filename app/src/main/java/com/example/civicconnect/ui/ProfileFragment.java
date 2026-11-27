package com.example.civicconnect.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.civicconnect.R;
import com.example.civicconnect.data.ComplaintWorkflow;
import com.example.civicconnect.data.RoleSession;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

public class ProfileFragment extends Fragment {
    public static ProfileFragment newInstance(){return new ProfileFragment();}
    @Nullable @Override public View onCreateView(@NonNull android.view.LayoutInflater inflater,@Nullable android.view.ViewGroup parent,@Nullable Bundle state){
        View view=inflater.inflate(R.layout.fragment_profile,parent,false);TextView email=view.findViewById(R.id.email);TextView monogram=view.findViewById(R.id.profileMonogram);TextView roleLabel=view.findViewById(R.id.profileRole);
        try{
            if(FirebaseAuth.getInstance().getCurrentUser()!=null){
                String uid=FirebaseAuth.getInstance().getCurrentUser().getUid();String accountEmail=FirebaseAuth.getInstance().getCurrentUser().getEmail();email.setText(accountEmail==null?"CivicConnect member":accountEmail);if(accountEmail!=null&&!accountEmail.isEmpty())monogram.setText(accountEmail.substring(0,1).toUpperCase(java.util.Locale.ROOT));
                FirebaseFirestore.getInstance().collection("Users").document(uid).get().addOnSuccessListener(doc->{
                    if(!isAdded())return;String role=doc.getString("role");
                    if(role!=null)roleLabel.setText(role.replace('_',' ').toUpperCase(java.util.Locale.ROOT)+" ACCOUNT");
                    // Operations accounts are routed directly to AdminActivity after verified sign-in.
                    view.findViewById(R.id.adminButton).setVisibility(View.GONE);
                }).addOnFailureListener(error->{if(isAdded())email.setText("Could not load account role. Check your connection.");});
            }
        }catch(IllegalStateException ignored){email.setText("Account unavailable");roleLabel.setText("OFFLINE");}
        view.findViewById(R.id.logoutButton).setOnClickListener(v->{
            RoleSession.clear(requireContext());try{FirebaseAuth.getInstance().signOut();}catch(IllegalStateException ignored){}
            startActivity(new Intent(requireContext(),AuthActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        });
        return view;
    }
}
