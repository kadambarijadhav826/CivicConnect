# CivicConnect

**AI-Based Smart Civic Complaint Management System**

CivicConnect is a Java/XML Android application for reporting, tracking, and managing civic infrastructure complaints. It connects citizens with municipal operations staff and provides data-backed analytics, escalation, and feedback workflows.

| Project detail | Value |
| --- | --- |
| Application name | CivicConnect |
| Android package | `com.example.civicconnect` |
| Department | Computer Science and Engineering |
| Course | Mobile Application Development |
| Project type | Problem-Based Learning (PBL) |

## Problem statement

Civic issues such as damaged roads, water leaks, waste accumulation, drainage problems, and failed streetlights are often difficult to report and follow through. CivicConnect gives citizens a consistent reporting and tracking process and gives authorized administrators a shared view of reports, service performance, and overdue work.

## Objectives

- Make civic issue reporting accessible with photos and location details.
- Preserve reports when the device is offline and synchronize them reliably later.
- Give citizens clear status and department information for their own complaints.
- Restrict administrative operations to trusted, authorized Firebase administrators.
- Help administrators review real complaint trends, deadlines, and citizen feedback.
- Keep automated classifications and analytics explainable and distinguish them from trained AI.

## Features implemented

### Parts 1–7

1. **Baseline, architecture, and security:** Firebase account/profile validation, Citizen/Admin/Field Officer role checks, role-scoped Firestore and Storage rules, complaint status workflow, and status history.
2. **Offline-first synchronization:** SQLite complaint drafts and durable outbox, WorkManager synchronization, retry states, and retained local images for upload retries.
3. **Citizen notifications:** Firestore-backed in-app notifications linked to complaint updates. Firebase Cloud Messaging push delivery is not configured.
4. **Complaint priority:** transparent rule-based priority assessment using complaint information. This is not a trained AI model; no TensorFlow Lite image classification model is included.
5. **Smart City analytics and map:** Admin statistics, date filters, category and area analytics, and complaint map markers based on stored Firestore GPS coordinates. A restricted Google Maps Android key is required to display map tiles.
6. **Automatic escalation:** Admin deadline indicators and filters in Android, with trusted Firebase Cloud Functions source for SLA initialization and scheduled escalation. Automatic server execution is inactive until Functions and Firestore rules are deployed and configured.
7. **Citizen feedback:** one immutable 1–5 star feedback record per resolved complaint, owner-only submission, and Admin rating/distribution/recent-comment analytics. Firestore rules must be deployed before cloud feedback is available.

### Additional application modules

- Separate Citizen and Admin navigation and dashboards.
- Complaint photo upload, GPS tagging, status tracking, department assignment, rejection reasons, and resolution remarks.
- Preventive maintenance publishing and citizen updates.
- Civic Future Predictor using explainable statistics from stored complaints; it reports insufficient data when history is inadequate.
- Profile, search, complaint notifications, and local persistence for authenticated offline use.

## Technology and architecture

### Android application

- Java (Android app code) and XML layouts; no Kotlin or Jetpack Compose.
- Android Activities and Fragments, RecyclerView, ConstraintLayout, Material components, and ViewBinding.
- Organized `data` and `ui` packages with repository and SQLite storage classes.
- Firebase Authentication, Cloud Firestore, and Firebase Storage.
- SQLite through `SQLiteOpenHelper`, SharedPreferences, and WorkManager.
- Google Maps SDK and Fused Location Provider.
- JUnit and Robolectric unit tests.

### Trusted backend

The `functions/` directory contains Firebase Cloud Functions v2 source for scheduled complaint escalation. This backend uses Node.js 20; it is separate from the Java-only Android application. Functions run with server-side Firebase Admin access and must never be replaced by client-side privilege checks.

## System workflow

1. A citizen registers or signs in with Firebase Authentication. The app validates the Firebase user and matching role profile before opening protected screens.
2. The citizen creates a report with category, description, optional photo evidence, and location. The report is saved to the local outbox before cloud synchronization.
3. WorkManager retries eligible uploads. On successful cloud synchronization, the complaint and initial status history are stored in Firestore.
4. Authorized administrators review reports, assign departments, and update status with required reasons or resolution remarks. Citizens can track their own report and receive in-app updates.
5. Admin analytics use records received from Firestore. Optional map and scheduled escalation services require their external configuration and deployment steps below.
6. After resolution, the complaint owner can submit one immutable rating and optional feedback. Admin feedback analytics use actual submitted records.

## Project structure

```text
app/                         Android application module
  src/main/java/.../data/    Models, repositories, workflow and local storage
  src/main/java/.../ui/      Activities, fragments, adapters and custom views
  src/main/res/              XML layouts, drawables, menus and themes
  src/test/                  Java unit and Robolectric tests
functions/                   Trusted Node.js Cloud Functions source and tests
firestore.rules              Firestore authorization rules
storage.rules                Firebase Storage authorization rules
firebase.json                Firebase CLI and emulator configuration
ARCHITECTURE.md              Architecture notes
```

## Setup

### Requirements

- Android Studio and Android SDK Platform 37.
- JDK 17 or newer for the Android Gradle build.
- Firebase project with Firebase Authentication (Email/Password), Cloud Firestore, and Firebase Storage configured.
- Firebase CLI for deploying rules or Cloud Functions.
- Node.js 20 for the escalation functions.

### Open, test, and build

1. Clone or download the repository and open its root folder in Android Studio.
2. Let Android Studio create the machine-specific `local.properties` file and install the required Android SDK.
3. Run the project tests and create a debug APK:

   ```powershell
   .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
   ```

4. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A debug APK is for development and demonstration; it is not a signed release build.

### Firebase Android configuration

1. Register or select the Android app whose package name is `com.example.civicconnect` in your Firebase project.
2. Download that app's `google-services.json` from Firebase Console and place it at `app/google-services.json`. This project intentionally excludes that file from Git because it contains project-specific identifiers and an API key. Do not paste it into issues or commit it.
3. Enable Email/Password sign-in and create Firestore and Storage in the Firebase project.
4. Admin access requires a verified user, `Users/{uid}.role == admin`, and a trusted server-assigned Firebase Auth custom claim `admin: true`. Citizen registration cannot grant this claim. Use a trusted server/Admin SDK process; never provision roles from Android client code.
5. For emulator App Check, use the debug provider only in debug builds and register the locally emitted debug token in Firebase Console. Treat that token as a credential and keep it out of Git.
6. Generate the signing fingerprints for your own build with `.\gradlew.bat signingReport` and configure only the needed fingerprints and APIs in Firebase/Google Cloud Console. Do not copy fingerprints from another developer's machine.

### Google Maps configuration

Create a restricted Google Maps Android API key for this application. Add it to the ignored, machine-local `local.properties` file:

```properties
MAPS_API_KEY=your_restricted_maps_key
```

Restrict the key to the Android package and your signing certificate, enable Maps SDK for Android, and configure required Google Cloud billing. Without this key, map tiles are unavailable; complaint coordinates are not fabricated.

### Firestore and Storage rules

Review `firestore.rules` and `storage.rules` for the target Firebase project before deployment. Deploying rules affects the selected live project; builds do not deploy rules. After selecting and confirming the intended project with Firebase CLI, deploy explicitly:

```powershell
firebase use <your-firebase-project-id>
firebase deploy --only firestore:rules,storage
```

Do not deploy temporary permissive rules. Use Firebase Emulator Suite/rules tests before relying on the rules in production.

### Escalation Cloud Functions

The escalation function source is present but must be deployed to operate automatically. Cloud Scheduler must be enabled; scheduled functions require billing configuration. Configure the `SystemConfig/escalation` document with approved SLA values before relying on customized limits. Review function source and rules first, then from the project root:

```powershell
Push-Location functions
npm install
Pop-Location
firebase deploy --only functions
```

Firebase in-app notifications are stored in Firestore. FCM push delivery is not configured.

## AI and data integrity notes

- Complaint categorization, priority, duplicate signals, and recurring issue analysis are deterministic rules/statistics, not trained machine-learning predictions.
- No trained TensorFlow Lite image model is included; the application does not claim photo-based AI classification.
- Analytics and maps use stored Firestore complaints only. Missing coordinates are omitted from map plotting; no coordinates or sample complaint statistics are generated.
- Civic Future Predictor results are descriptive signals from available history, not guaranteed forecasts. It shows insufficient data when its configured minimums are not met.
- Automatic escalation requires the trusted Cloud Functions deployment. Android-only deadline projections are not reliable background automation.

## Screenshots

Screenshots have not been included in this checkout. Add genuine screenshots captured from the running application here before publishing:

- `docs/screenshots/citizen-dashboard.png` — Citizen dashboard
- `docs/screenshots/report-flow.png` — Complaint reporting
- `docs/screenshots/complaint-tracking.png` — Complaint status and feedback
- `docs/screenshots/admin-dashboard.png` — Admin analytics and complaint operations

Do not include screenshots that expose real citizen names, addresses, complaint photos, account emails, notification content, API keys, or debug tokens. Use consented or properly redacted data.

## Team contributions

Kadambari Jadhav – Project Lead & Developer

* Frontend development using Java and XML.
* Backend integration and core application implementation.
* Application functionality and module development.
* Project presentation and PPT preparation.

Madhushree – Documentation & Backend Support

* Project report preparation.
* Assistance with backend development.
* Project documentation and academic paperwork.

Jayashree – Documentation

* Project report preparation.
* Academic project documentation support.

## Security and deployment status

This repository does not include Firebase Android configuration, local SDK settings, Maps keys, signing keys, service-account credentials, or App Check debug tokens. Source rules are included, but their live deployment and Firebase Emulator Suite validation are not asserted by this README. Firebase Console configuration, deployed rules, Maps key setup, Admin claim provisioning, and Cloud Functions deployment are project-owner responsibilities and must be verified in the target Firebase project before a public demonstration or production use.
