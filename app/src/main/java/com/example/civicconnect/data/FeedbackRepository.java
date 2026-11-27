package com.example.civicconnect.data;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.Locale;

/** Feedback writes are immutable and owner-bound; Firestore rules are the final authorization boundary. */
public final class FeedbackRepository {
    public interface Callback<T> { void onResult(T value,Exception error); }
    private final FirebaseFirestore db;
    public FeedbackRepository(){db=FirebaseFirestore.getInstance();}

    public void get(String complaintId,Callback<CitizenFeedback> callback){
        if(complaintId==null||complaintId.trim().isEmpty()){callback.onResult(null,new IllegalArgumentException("Complaint ID is missing."));return;}
        db.collection("ComplaintFeedback").document(complaintId).get()
                .addOnSuccessListener(snapshot->callback.onResult(CitizenFeedback.from(snapshot),null))
                .addOnFailureListener(error->callback.onResult(null,error));
    }

    public Task<Void> submit(Complaint complaint,String uid,int rating,String comment,String satisfaction){
        String trimmedComment=comment==null?"":comment.trim();
        String response=satisfaction==null||"Prefer not to say".equals(satisfaction)?"":satisfaction;
        if(!FeedbackPolicy.canSubmit(complaint,uid,ComplaintWorkflow.CITIZEN))throw new IllegalArgumentException("Feedback is available only to the complaint owner after resolution.");
        if(!FeedbackPolicy.isValid(rating,trimmedComment,response))throw new IllegalArgumentException("Choose 1 to 5 stars and keep comments within 1,000 characters.");
        if(FirebaseAuth.getInstance().getCurrentUser()==null||!uid.equals(FirebaseAuth.getInstance().getCurrentUser().getUid()))
            throw new IllegalStateException("Sign in with the citizen account that submitted this complaint.");
        CitizenFeedback feedback=new CitizenFeedback(complaint.id,uid,rating,trimmedComment,response,System.currentTimeMillis(),
                complaint.department,complaint.category,complaint.title);
        DocumentReference document=db.collection("ComplaintFeedback").document(complaint.id);
        return db.runTransaction(transaction->{
            DocumentSnapshot existing=transaction.get(document);
            if(existing.exists())throw new IllegalStateException("Feedback has already been submitted for this complaint.");
            transaction.set(document,feedback.toMap());return null;
        });
    }
}
