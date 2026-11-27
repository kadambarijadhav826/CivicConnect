# CivicConnect architecture

## Application structure

CivicConnect is a single Android `:app` module using Java and XML. Activities and Fragments in `ui` handle navigation and presentation. `data` contains complaint and maintenance models, Firestore repositories, workflow/policy helpers, notification support, and `LocalStore` (`SQLiteOpenHelper`). WorkManager delegates durable complaint uploads to `SyncWorker`.

The current app is organized around UI and data/repository packages; it is **not a strict MVVM implementation**. Firebase and SQLite are accessed through repository/store classes where implemented. Do not describe unused lifecycle dependencies as evidence of an implemented ViewModel layer.

```mermaid
flowchart TD
    Citizen[Citizen Activities and Fragments] --> Auth[Firebase Authentication and role validation]
    Admin[Admin Activities] --> Auth
    Citizen --> Repo[Data repositories and workflow policies]
    Admin --> Repo
    Repo --> Local[SQLite complaint store and outbox]
    Local --> Worker[WorkManager SyncWorker]
    Worker --> Storage[Firebase Storage]
    Worker --> Cloud[Cloud Firestore]
    Admin --> Cloud
    Cloud --> Rules[Firestore and Storage security rules]
    Cloud --> Functions[Trusted Cloud Functions escalation]
```

## Identity and authorization

Firebase Authentication proves identity. The app validates the Firebase user and the matching `Users/{uid}` profile before routing to protected features. Citizen registration assigns the citizen role only. Admin operations require a verified Firebase account, refreshed `admin: true` custom claim, and `Users/{uid}.role == admin`. Field Officers are scoped to reports assigned to their UID. Firestore rules are the server-side authorization boundary; the UI alone is not trusted.

## Complaint lifecycle and data

```mermaid
stateDiagram-v2
  [*] --> Submitted
  Submitted --> UnderVerification
  Submitted --> Rejected
  UnderVerification --> Assigned
  UnderVerification --> Rejected
  Assigned --> InProgress
  Assigned --> Rejected
  InProgress --> Resolved
  InProgress --> Rejected
```

Admin status changes follow the declared workflow and record status-history events. Assignment, rejection, and resolution require their corresponding department or remarks/reason. Citizen complaint reads are owner-scoped; Admin and assigned-officer access follows their authorized role.

Main Firestore collections include:

- `Users/{uid}` — role and profile fields.
- `Complaints/{complaintId}` — complaint details, timestamps, location, status, department, priority, and escalation fields.
- `ComplaintStatusHistory/{eventId}` — append-only status transitions.
- `Notifications/{notificationId}` — owner-scoped in-app complaint notifications.
- `ComplaintFeedback/{complaintId}` — one immutable rating per resolved complaint.
- `PreventiveMaintenanceTasks/{taskId}` — maintenance schedules and publication state.
- `CivicHotspots`, `PredictorAlerts`, `HotspotEvidence`, and optional `Wards` — predictor aggregates and supporting records.
- `SystemConfig/escalation` and `AdminEscalations/{alertId}` — SLA settings and server-generated escalation alerts.

Firestore and Storage rules are versioned in the repository. Android builds do not deploy these rules.

## Offline synchronization

The app persists citizen reports and their outbox state in SQLite before attempting cloud transfer. WorkManager uses network constraints and retry/backoff to run `SyncWorker`. Pending complaint data and local image paths are retained across process restarts. Uploads use stable complaint IDs and Storage paths so retries can reconcile completed writes. Local records are marked synced only after cloud confirmation. The SQLite schema is at version 9 and migrations are additive.

```mermaid
flowchart LR
  Form[Report form] --> Copy[Private image copy]
  Copy --> Outbox[SQLite complaint and outbox transaction]
  Outbox --> Work[WorkManager with network constraint]
  Work --> Worker[SyncWorker with retry/backoff]
  Worker --> Upload[Firebase Storage image upload]
  Worker --> Write[Firestore complaint and initial history batch]
  Write --> Done[Mark local outbox SYNCED after confirmation]
```

## Analytics, intelligence, and notifications

- Category priority, duplicate signals, and recurrence analytics are explainable deterministic rules/statistics. They are not trained AI models. There is no TensorFlow Lite image model in this repository.
- Admin analytics use actual Firestore complaint and feedback records. Complaints without usable GPS coordinates are not plotted.
- The predictor reports insufficient data when its configured minimum data requirements are not met; it does not create sample predictions or reports.
- Citizens receive Firestore-backed in-app notifications. FCM push delivery is not configured.
- The Admin UI can display SLA deadline projections. Reliable automatic escalation requires deploying `functions/` and configuring Cloud Scheduler/billing and the `SystemConfig/escalation` document. A local projection is not a background server service.

## External configuration and verification boundaries

`app/google-services.json`, `local.properties`, signing credentials, Admin SDK credentials, API keys, and App Check debug tokens are machine/project-specific and must not be committed. See the README for Firebase, Maps, rules, and Functions setup.

Unit and Robolectric tests cover workflow/profile policies, analytics, feedback rules/statistics, and SQLite outbox behavior. Passing unit tests does not validate Firebase Console configuration, deployed security rules, live Firestore data, Cloud Scheduler, or FCM. Those require Firebase Emulator Suite and/or a properly configured project/device test.
