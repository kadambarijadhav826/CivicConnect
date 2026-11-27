package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;

public class ComplaintDepartmentsTest {
    @Test public void acceptsOnlyTheRequestedDepartmentNames(){
        for(String department:ComplaintDepartments.OPTIONS)assertTrue(ComplaintDepartments.isSupported(department));
        assertFalse(ComplaintDepartments.isSupported("Roads Department"));
        assertFalse(ComplaintDepartments.isSupported(" "));
        assertFalse(ComplaintDepartments.isSupported(null));
    }

}
