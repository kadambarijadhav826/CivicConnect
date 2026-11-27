const DEFAULT_POLICY = Object.freeze({
  highPriorityHours: 24,
  mediumPriorityHours: 48,
  lowPriorityHours: 72,
  approachingHours: 6,
  repeatEscalationHours: 24,
});

function policyFrom(data = {}) {
  const bounded = (name, max, fallback) => {
    const value = Number(data[name]);
    return Number.isInteger(value) && value >= 1 && value <= max ? value : fallback;
  };
  return {
    highPriorityHours: bounded('highPriorityHours', 720, DEFAULT_POLICY.highPriorityHours),
    mediumPriorityHours: bounded('mediumPriorityHours', 720, DEFAULT_POLICY.mediumPriorityHours),
    lowPriorityHours: bounded('lowPriorityHours', 720, DEFAULT_POLICY.lowPriorityHours),
    approachingHours: bounded('approachingHours', 72, DEFAULT_POLICY.approachingHours),
    repeatEscalationHours: bounded('repeatEscalationHours', 720, DEFAULT_POLICY.repeatEscalationHours),
  };
}

function millis(value) {
  if (value && typeof value.toMillis === 'function') return value.toMillis();
  const number = Number(value);
  return Number.isFinite(number) ? number : 0;
}

function deadlineFor(createdAt, priority, policy) {
  const hours = String(priority || 'MEDIUM').toUpperCase() === 'HIGH'
    ? policy.highPriorityHours
    : String(priority || '').toUpperCase() === 'LOW'
      ? policy.lowPriorityHours : policy.mediumPriorityHours;
  return millis(createdAt) + hours * 60 * 60 * 1000;
}

function isOpen(status) {
  return ['Submitted', 'Under Verification', 'Assigned to Department', 'In Progress'].includes(status);
}

module.exports = { DEFAULT_POLICY, policyFrom, millis, deadlineFor, isOpen };
