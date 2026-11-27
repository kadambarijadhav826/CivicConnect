package com.example.civicconnect.data;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Map;

public class MaintenanceTaskTest {
    private MaintenanceTask valid(){MaintenanceTask t=new MaintenanceTask();t.id="task-1";t.title="Repair streetlight";t.description="Replace failed lamp and inspect wiring.";t.area="Ward 4";t.category="Streetlight";t.department="Electricity Department";t.scheduledDate=1000;t.expectedCompletionDate=2000;t.status=MaintenanceTask.PLANNED;t.createdBy="admin-uid";return t;}
    @Test public void rejectsMissingOrInvalidFields(){MaintenanceTask t=valid();assertTrue(t.isValid());t.title="No";assertFalse(t.isValid());t=valid();t.expectedCompletionDate=999;assertFalse(t.isValid());t=valid();t.department="Random Department";assertFalse(t.isValid());t=valid();t.category="Unknown";assertFalse(t.isValid());}
    @Test public void maintenanceStateAdvancesOnlyThroughWorkflow(){assertEquals(MaintenanceTask.IN_PROGRESS,MaintenanceTask.nextStatus(MaintenanceTask.PLANNED));assertEquals(MaintenanceTask.COMPLETED,MaintenanceTask.nextStatus(MaintenanceTask.IN_PROGRESS));assertEquals("",MaintenanceTask.nextStatus(MaintenanceTask.COMPLETED));assertTrue(MaintenanceTask.isStatus(MaintenanceTask.PLANNED));assertFalse(MaintenanceTask.isStatus("Scheduled"));}
    @Test public void schemaIncludesCitizenVisibilityAndWorkEvidence(){MaintenanceTask t=valid();t.beforePhotoPath="maintenance/task-1/before.jpg";t.afterPhotoPath="maintenance/task-1/after.jpg";t.published=true;Map<String,Object> values=t.toMap();assertEquals("task-1",values.get("taskId"));assertEquals(t.beforePhotoPath,values.get("beforePhotoPath"));assertEquals(t.afterPhotoPath,values.get("afterPhotoPath"));assertEquals(Boolean.TRUE,values.get("isPublished"));}
}
