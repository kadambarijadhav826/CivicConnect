package com.example.civicconnect.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.lifecycle.Observer;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import com.example.civicconnect.R;
import com.example.civicconnect.data.Complaint;
import com.example.civicconnect.data.ComplaintRepository;
import com.example.civicconnect.data.ComplaintPriorityEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ComplaintListFragment extends Fragment {
    public static ComplaintListFragment newInstance(boolean admin){return new ComplaintListFragment();}
    private ComplaintAdapter adapter;
    private TextView empty;
    private String searchText="";

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,@Nullable ViewGroup parent,@Nullable Bundle state){
        View view=inflater.inflate(R.layout.fragment_list,parent,false);
        adapter=new ComplaintAdapter(new ArrayList<>());
        adapter.setClickListener(this::openComplaint);
        adapter.setRetryListener(this::retry);
        RecyclerView list=view.findViewById(R.id.list);list.setLayoutManager(new LinearLayoutManager(getContext()));list.setAdapter(adapter);
        empty=view.findViewById(R.id.empty);
        EditText search=view.findViewById(R.id.search);
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){searchText=s.toString();load();}
            public void afterTextChanged(android.text.Editable value){}
        });
        return view;
    }

    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle state){
        super.onViewCreated(view,state);
        WorkManager.getInstance(requireContext())
                .getWorkInfosForUniqueWorkLiveData(com.example.civicconnect.data.SyncScheduler.UNIQUE_WORK_NAME)
                .observe(getViewLifecycleOwner(),(Observer<java.util.List<WorkInfo>>)workInfos->{
                    if(isAdded()&&workInfos!=null&&!workInfos.isEmpty())load();
                });
    }

    @Override public void onResume(){super.onResume();load();}
    private void load(){
        if(getContext()==null)return;
        new ComplaintRepository(requireContext()).load(HomeFragment.uid(),items->{
            if(!isAdded())return;List<Complaint> filtered=new ArrayList<>();
            for(Complaint c:items)if((c.title+" "+c.category+" "+c.status).toLowerCase(Locale.ROOT).contains(searchText.toLowerCase(Locale.ROOT)))filtered.add(c);
            ComplaintPriorityEngine.sortByPriority(filtered);
            adapter.set(filtered);empty.setVisibility(filtered.isEmpty()?View.VISIBLE:View.GONE);
        });
    }
    private void retry(Complaint complaint){
        if(!isAdded())return;
        new ComplaintRepository(requireContext()).retry(complaint,(ok,message)->{
            if(!isAdded())return;Toast.makeText(requireContext(),message,Toast.LENGTH_LONG).show();load();
        });
    }

    private void openComplaint(Complaint complaint){
        if(!isAdded()||complaint==null||complaint.id==null||complaint.id.trim().isEmpty())return;
        android.content.Intent intent=new android.content.Intent(requireContext(),ComplaintDetailsActivity.class);
        intent.putExtra(ComplaintDetailsActivity.EXTRA_COMPLAINT_ID,complaint.id);
        startActivity(intent);
    }
}
