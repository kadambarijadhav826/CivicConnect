const admin = require('firebase-admin');
const { onDocumentCreated, onDocumentUpdated } = require('firebase-functions/v2/firestore');
const { onSchedule } = require('firebase-functions/v2/scheduler');
const { logger } = require('firebase-functions');
const { DEFAULT_POLICY, policyFrom, millis, deadlineFor, isOpen } = require('./escalation-policy');

admin.initializeApp();
const db = admin.firestore();
const HOUR = 60 * 60 * 1000;
const COMPLAINTS = 'Complaints';

async function readPolicy() {
  const snapshot = await db.collection('SystemConfig').doc('escalation').get();
  return policyFrom(snapshot.exists ? snapshot.data() : DEFAULT_POLICY);
}

function initialFields(data, policy, now) {
  const submitted = millis(data.createdAt) || now;
  const priority = String(data.priority || 'MEDIUM').toUpperCase();
  return {
    resolutionDeadlineAt: deadlineFor(submitted, priority, policy),
    escalationLevel: 0,
    escalationStatus: isOpen(data.currentStatus) ? 'ON_TRACK' : 'CLOSED',
    lastEscalationAt: 0,
    escalationUpdatedAt: now,
  };
}

exports.initializeComplaintSla = onDocumentCreated(`${COMPLAINTS}/{complaintId}`, async (event) => {
  const snapshot = event.data;
  if (!snapshot) return;
  const data = snapshot.data();
  if (data.resolutionDeadlineAt && data.escalationStatus) return;
  const policy = await readPolicy();
  await snapshot.ref.set(initialFields(data, policy, Date.now()), { merge: true });
});

exports.refreshComplaintSla = onDocumentUpdated(`${COMPLAINTS}/{complaintId}`, async (event) => {
  const before = event.data.before.data();
  const after = event.data.after.data();
  const priorityChanged = String(before.priority || '') !== String(after.priority || '');
  const statusChanged = String(before.currentStatus || '') !== String(after.currentStatus || '');
  if (!priorityChanged && !statusChanged) return;
  const policy = await readPolicy();
  const now = Date.now();
  const update = { escalationUpdatedAt: now };
  if (priorityChanged) update.resolutionDeadlineAt = deadlineFor(after.createdAt, after.priority, policy);
  if (!isOpen(after.currentStatus)) update.escalationStatus = 'CLOSED';
  else if (priorityChanged) update.escalationStatus = 'ON_TRACK';
  await event.data.after.ref.update(update);
});

async function handleComplaint(ref, policy, now) {
  await db.runTransaction(async (transaction) => {
    const complaintSnapshot = await transaction.get(ref);
    if (!complaintSnapshot.exists) return;
    const complaint = complaintSnapshot.data();
    if (!isOpen(complaint.currentStatus)) {
      if (complaint.escalationStatus !== 'CLOSED') transaction.update(ref, { escalationStatus: 'CLOSED', escalationUpdatedAt: now });
      return;
    }

    const deadline = deadlineFor(complaint.createdAt, complaint.priority, policy);
    const storedDeadline = deadline;
    const level = Math.max(0, Number(complaint.escalationLevel) || 0);
    const lastEscalated = Number(complaint.lastEscalationAt) || 0;
    const overdue = now >= storedDeadline;
    const approaching = !overdue && storedDeadline - now <= policy.approachingHours * HOUR;
    const canEscalate = overdue && (level === 0 || now - lastEscalated >= policy.repeatEscalationHours * HOUR);
    const nextLevel = canEscalate ? level + 1 : level;
    const nextState = canEscalate ? 'ESCALATED' : overdue ? (level > 0 ? 'ESCALATED' : 'OVERDUE') : approaching ? 'APPROACHING_DEADLINE' : 'ON_TRACK';

    const fields = {
      resolutionDeadlineAt: storedDeadline,
      escalationLevel: nextLevel,
      escalationStatus: nextState,
      escalationUpdatedAt: now,
    };
    if (canEscalate) fields.lastEscalationAt = now;
    if (!canEscalate) { transaction.update(ref, fields); return; }
    const complaintId = ref.id;
    const eventId = `${complaintId}_${nextLevel}`;
    const citizenId = String(complaint.userId || '');
    const citizenNotificationRef = citizenId ? db.collection('Notifications').doc(`escalation_${eventId}`) : null;
    const adminAlertRef = db.collection('AdminEscalations').doc(eventId);
    const reads = [transaction.get(adminAlertRef)];
    if (citizenNotificationRef) reads.push(transaction.get(citizenNotificationRef));
    const existing = await Promise.all(reads);

    transaction.update(ref, fields);

    if (!existing[0].exists) {
      transaction.create(adminAlertRef, {
        alertId: eventId,
        complaintId,
        complaintTitle: String(complaint.title || 'Civic complaint'),
        department: String(complaint.assignedDepartment || ''),
        assignedAdminUid: String(complaint.assignedAdminUid || ''),
        userId: citizenId,
        priority: String(complaint.priority || 'MEDIUM'),
        escalationLevel: nextLevel,
        escalationStatus: 'ESCALATED',
        deadlineAt: storedDeadline,
        createdAt: now,
        isAcknowledged: false,
      });
    }
    if (citizenNotificationRef && !existing[1].exists) {
      transaction.create(citizenNotificationRef, {
        notificationId: `escalation_${eventId}`,
        userId: citizenId,
        complaintId,
        title: 'Complaint escalated',
        message: `Your ${String(complaint.title || 'civic complaint')} is overdue and has been escalated to level ${nextLevel}. Its status remains ${complaint.currentStatus}.`,
        type: 'escalation',
        value: String(nextLevel),
        createdAt: now,
        isRead: false,
        actorUid: 'system',
      });
    }
  });
}

exports.escalateOverdueComplaints = onSchedule({
  schedule: 'every 15 minutes',
  timeZone: 'Asia/Kolkata',
  retryCount: 3,
  maxInstances: 1,
}, async () => {
  const policy = await readPolicy();
  const now = Date.now();
  const openStatuses = ['Submitted', 'Under Verification', 'Assigned to Department', 'In Progress'];
  let cursor = null;
  let count = 0;
  do {
    let query = db.collection(COMPLAINTS).where('currentStatus', 'in', openStatuses).orderBy(admin.firestore.FieldPath.documentId()).limit(200);
    if (cursor) query = query.startAfter(cursor);
    const page = await query.get();
    for (const document of page.docs) {
      try { await handleComplaint(document.ref, policy, now); count += 1; }
      catch (error) { logger.error('Complaint escalation failed', { complaintId: document.id, error }); }
    }
    cursor = page.docs.length === 200 ? page.docs[page.docs.length - 1] : null;
  } while (cursor);
  logger.info('Escalation sweep complete', { inspected: count });
});
