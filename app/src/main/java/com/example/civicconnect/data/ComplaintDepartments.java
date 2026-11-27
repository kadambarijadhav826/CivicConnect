package com.example.civicconnect.data;

/** Supported department names for Admin complaint assignment. */
public final class ComplaintDepartments {
    public static final java.util.List<String> OPTIONS=java.util.Collections.unmodifiableList(java.util.Arrays.asList("Road Maintenance","Water Supply","Electricity","Sanitation","Other"));
    private ComplaintDepartments() { }
    public static boolean isSupported(String department){
        if(department==null)return false;
        for(String option:OPTIONS)if(option.equals(department.trim()))return true;
        return false;
    }
}
