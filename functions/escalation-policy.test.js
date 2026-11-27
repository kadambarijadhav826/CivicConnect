const test = require('node:test');
const assert = require('node:assert/strict');
const { DEFAULT_POLICY, policyFrom, deadlineFor, isOpen } = require('./escalation-policy');

test('priority deadlines use configured high, medium, and low hours', () => {
  const policy = policyFrom({ highPriorityHours: 24, mediumPriorityHours: 48, lowPriorityHours: 72 });
  assert.equal(deadlineFor(1000, 'HIGH', policy), 1000 + 24 * 3600000);
  assert.equal(deadlineFor(1000, 'MEDIUM', policy), 1000 + 48 * 3600000);
  assert.equal(deadlineFor(1000, 'LOW', policy), 1000 + 72 * 3600000);
});

test('invalid policy values safely fall back to defaults', () => {
  assert.deepEqual(policyFrom({ highPriorityHours: 0, lowPriorityHours: 9000 }), DEFAULT_POLICY);
});

test('only unresolved workflow states remain eligible for escalation', () => {
  assert.equal(isOpen('In Progress'), true);
  assert.equal(isOpen('Resolved'), false);
  assert.equal(isOpen('Rejected'), false);
});
