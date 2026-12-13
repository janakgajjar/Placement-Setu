import { useState, useEffect, useCallback } from 'react';
import DashboardLayout from '../../components/layout/DashboardLayout';
import Card from '../../components/ui/Card';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import Modal from '../../components/ui/Modal';
import StudentInspectModal from '../../components/officer/StudentInspectModal';
import api from '../../lib/api';

const STATUS_TABS = [
  { id: 'ALL', label: 'All Statuses' },
  { id: 'SUBMITTED', label: 'Pending Review' },
  { id: 'APPROVED', label: 'Approved' },
  { id: 'CHANGES_REQUESTED', label: 'Changes Requested' },
  { id: 'DRAFT', label: 'Draft' },
];

function getRemainingLockMinutes(student) {
  if (!student?.accountLocked || !student?.lockoutUntil) return 0;
  const diffMs = new Date(student.lockoutUntil).getTime() - Date.now();
  if (Number.isNaN(diffMs) || diffMs <= 0) return 0;
  return Math.max(1, Math.ceil(diffMs / 60000));
}

export default function OfficerStudents() {
  const [students, setStudents] = useState([]);
  const [statusFilter, setStatusFilter] = useState('SUBMITTED');
  const [lockedOnly, setLockedOnly] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  // Detail Modal
  const [selectedStudent, setSelectedStudent] = useState(null);

  // Request Changes & Unlock Confirmation Modals
  const [changeModal, setChangeModal] = useState({ isOpen: false, student: null, remarks: '', error: null });
  const [unlockTarget, setUnlockTarget] = useState(null);
  const [feedbackModal, setFeedbackModal] = useState(null);
  const [actionLoading, setActionLoading] = useState(false);

  const loadStudents = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const params = new URLSearchParams();
      if (statusFilter && statusFilter !== 'ALL') {
        params.append('status', statusFilter);
      }
      if (lockedOnly) {
        params.append('lockedOnly', 'true');
      }
      if (searchQuery.trim()) {
        params.append('search', searchQuery.trim());
      }
      params.append('page', page);
      params.append('size', '15');

      const res = await api.officer.getStudentProfiles(`?${params.toString()}`);
      if (res?.data) {
        setStudents(res.data.content || []);
        setTotalPages(res.data.totalPages || 1);
        setTotalElements(res.data.totalElements || 0);
      }
    } catch (err) {
      console.error('Failed to load student profiles:', err);
      setError(err.message || 'Failed to load student profiles from server.');
    } finally {
      setLoading(false);
    }
  }, [statusFilter, lockedOnly, searchQuery, page]);

  useEffect(() => {
    loadStudents();
  }, [loadStudents]);

  const handleTabChange = (tabId) => {
    setStatusFilter(tabId);
    setPage(0);
  };

  const handleConfirmUnlock = async () => {
    if (!unlockTarget) return;
    try {
      setActionLoading(true);
      await api.officer.unlockStudentAccount(unlockTarget.id);
      setFeedbackModal(`Account for ${unlockTarget.fullName} has been unlocked. They can now sign in immediately.`);
      setUnlockTarget(null);
      setSelectedStudent(null);
      await loadStudents();
    } catch (err) {
      alert(err.message || 'Failed to unlock student account.');
    } finally {
      setActionLoading(false);
    }
  };

  const handleApprove = async (profileId) => {
    try {
      setActionLoading(true);
      await api.officer.approveStudentProfile(profileId);
      setFeedbackModal('Student profile approved successfully. Student is now verified for campus placements.');
      setSelectedStudent(null);
      await loadStudents();
    } catch (err) {
      alert(err.message || 'Failed to approve student profile.');
    } finally {
      setActionLoading(false);
    }
  };

  const handleRequestChangesSubmit = async (e) => {
    e.preventDefault();
    if (!changeModal.remarks.trim()) {
      setChangeModal((prev) => ({ ...prev, error: 'Please specify the corrections or remarks required.' }));
      return;
    }

    try {
      setActionLoading(true);
      await api.officer.requestProfileChanges(changeModal.student.id, changeModal.remarks.trim());
      setChangeModal({ isOpen: false, student: null, remarks: '', error: null });
      setSelectedStudent(null);
      setFeedbackModal('Changes requested successfully. Student has been notified to revise their KYC details.');
      await loadStudents();
    } catch (err) {
      setChangeModal((prev) => ({ ...prev, error: err.message || 'Failed to request changes.' }));
    } finally {
      setActionLoading(false);
    }
  };

  return (
    <DashboardLayout
      title="Student Profile KYC Verification"
      breadcrumbs={[{ label: 'Officer Desk' }, { label: 'Student Profiles' }]}
    >
      <Modal
        isOpen={Boolean(feedbackModal)}
        title="Verification Updated"
        message={feedbackModal}
        onConfirm={() => setFeedbackModal(null)}
      />

      {unlockTarget && (
        <div style={{
          position: 'fixed', top: 0, left: 0, right: 0, bottom: 0,
          backgroundColor: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1150, padding: '20px'
        }}>
          <div style={{
            background: '#fff', borderRadius: '8px', maxWidth: '460px', width: '100%', padding: '24px', boxShadow: '0 4px 20px rgba(0,0,0,0.15)'
          }}>
            <h3 style={{ margin: '0 0 10px', color: 'var(--gv-primary-brown)' }}>Unlock Student Account</h3>
            <p style={{ fontSize: '0.9rem', color: 'var(--gv-text-muted)', marginBottom: '18px' }}>
              Are you sure you want to immediately unlock <strong>{unlockTarget.fullName}</strong> ({unlockTarget.email})?
              This will clear the 15-minute lockout and reset their failed login counter.
            </p>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
              <Button type="button" variant="outline" onClick={() => setUnlockTarget(null)} disabled={actionLoading}>
                Cancel
              </Button>
              <Button type="button" variant="primary" onClick={handleConfirmUnlock} disabled={actionLoading}>
                {actionLoading ? 'Unlocking...' : 'Confirm Unlock'}
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Request Changes Modal */}
      {changeModal.isOpen && (
        <div style={{
          position: 'fixed', top: 0, left: 0, right: 0, bottom: 0,
          backgroundColor: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1100, padding: '20px'
        }}>
          <div style={{
            background: '#fff', borderRadius: '8px', maxWidth: '520px', width: '100%', padding: '24px', boxShadow: '0 4px 20px rgba(0,0,0,0.15)'
          }}>
            <h3 style={{ margin: '0 0 12px', color: 'var(--gv-primary-brown)' }}>
              Request Changes: {changeModal.student?.fullName}
            </h3>
            <p style={{ fontSize: '0.85rem', color: 'var(--gv-text-muted)', marginBottom: '16px' }}>
              Specify the exact academic, APAAR ID, or KYC discrepancy that the student must correct.
            </p>

            {changeModal.error && (
              <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '8px 12px', borderRadius: '4px', marginBottom: '14px', fontSize: '0.85rem' }}>
                 {changeModal.error}
              </div>
            )}

            <form onSubmit={handleRequestChangesSubmit}>
              <textarea
                className="gv-input"
                rows={4}
                placeholder="e.g. Please verify APAAR ID formatting and upload latest semester mark sheet."
                value={changeModal.remarks}
                onChange={(e) => setChangeModal((prev) => ({ ...prev, remarks: e.target.value, error: null }))}
                required
              />

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '16px' }}>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setChangeModal({ isOpen: false, student: null, remarks: '', error: null })}
                  disabled={actionLoading}
                >
                  Cancel
                </Button>
                <Button
                  type="submit"
                  variant="primary"
                  disabled={actionLoading}
                >
                  {actionLoading ? 'Sending...' : 'Send Revision Request'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}

      <StudentInspectModal
        student={selectedStudent}
        onClose={() => setSelectedStudent(null)}
        onApprove={(profileId) => handleApprove(profileId)}
        onRequestChanges={(student) => setChangeModal({ isOpen: true, student, remarks: '', error: null })}
        onUnlock={(student) => setUnlockTarget(student)}
        actionLoading={actionLoading}
      />

      {/* Status Filter Tabs + Search + Locked Profiles Filter */}
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
        <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--gv-border)', overflowX: 'auto', paddingBottom: '4px' }}>
          {STATUS_TABS.map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => handleTabChange(tab.id)}
              style={{
                padding: '8px 14px',
                border: 'none',
                background: 'none',
                cursor: 'pointer',
                fontWeight: 600,
                fontSize: '0.88rem',
                color: statusFilter === tab.id ? 'var(--gv-primary)' : 'var(--gv-text-muted)',
                borderBottom: statusFilter === tab.id ? '2px solid var(--gv-primary)' : '2px solid transparent',
                transition: 'all 0.15s ease',
              }}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <div style={{ display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' }}>
          <input
            type="search"
            className="gv-input"
            placeholder="Search name, email, APAAR..."
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setPage(0);
            }}
            style={{ width: '220px', padding: '7px 10px' }}
          />
          <button
            type="button"
            className={`gv-btn gv-btn--sm ${lockedOnly ? 'gv-btn--primary' : 'gv-btn--outline'}`}
            onClick={() => {
              const nextLocked = !lockedOnly;
              setLockedOnly(nextLocked);
              if (nextLocked) {
                setStatusFilter('ALL');
              }
              setPage(0);
            }}
          >
            {lockedOnly ? 'Locked profiles ✓' : 'Locked profiles'}
          </button>
        </div>
      </div>

      {error && (
        <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '12px', borderRadius: '4px', marginBottom: '20px' }}>
           {error}
        </div>
      )}

      <Card title={`Student KYC Records (${totalElements})`}>
        {loading ? (
          <div style={{ textAlign: 'center', padding: '40px', color: 'var(--gv-text-muted)' }}>
            <span className="gv-spinner" style={{ marginRight: '8px' }}></span>
            Loading student records...
          </div>
        ) : (
          <>
            <div className="gv-table-responsive">
              <table className="gv-table">
                <thead>
                  <tr>
                    <th>Student Name</th>
                    <th>Course &amp; Batch</th>
                    <th>APAAR / ABC ID</th>
                    <th>CGPA / Backlogs</th>
                    <th>Status</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {students.length > 0 ? (
                    students.map((s) => (
                      <tr key={s.id}>
                        <td>
                          <strong style={{ color: 'var(--gv-primary-brown)', fontSize: '0.92rem' }}>{s.fullName}</strong>
                          <div style={{ fontSize: '0.75rem', color: 'var(--gv-text-subtle)' }}>{s.email}</div>
                        </td>
                        <td>
                          {s.course} ({s.graduationYear || 2026})
                        </td>
                        <td>
                          <code>{s.apparId || 'N/A'}</code>
                        </td>
                        <td>
                          {s.cgpa ? `${s.cgpa} CGPA` : 'N/A'} • {s.backlogs ?? 0} backlogs
                        </td>
                        <td>
                          <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', alignItems: 'center' }}>
                            <Badge status={s.approvalStatus || 'DRAFT'} />
                            {getRemainingLockMinutes(s) > 0 && (
                              <Badge variant="error">
                                Locked ({getRemainingLockMinutes(s)}m left)
                              </Badge>
                            )}
                          </div>
                        </td>
                        <td>
                          <div style={{ display: 'flex', gap: '6px', alignItems: 'center', flexWrap: 'wrap' }}>
                            <Button
                              size="sm"
                              variant="outline"
                              onClick={() => setSelectedStudent(s)}
                            >
                              Inspect KYC 
                            </Button>
                            {getRemainingLockMinutes(s) > 0 && (
                              <Button
                                size="sm"
                                variant="primary"
                                onClick={() => setUnlockTarget(s)}
                                disabled={actionLoading}
                              >
                                Unlock
                              </Button>
                            )}
                            {s.approvalStatus === 'SUBMITTED' && (
                              <Button
                                size="sm"
                                variant="sage"
                                onClick={() => handleApprove(s.id)}
                                disabled={actionLoading}
                              >
                                Approve 
                              </Button>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))
                  ) : (
                    <tr>
                      <td colSpan="6" style={{ textAlign: 'center', padding: '30px', color: 'var(--gv-text-subtle)' }}>
                        No {lockedOnly ? 'currently locked ' : ''}student profiles found under "{STATUS_TABS.find(t => t.id === statusFilter)?.label}".
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            {/* Pagination Controls */}
            {totalPages > 1 && (
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: '16px', paddingTop: '12px', borderTop: '1px solid var(--gv-border)' }}>
                <span style={{ fontSize: '0.85rem', color: 'var(--gv-text-muted)' }}>
                  Page {page + 1} of {totalPages} ({totalElements} total)
                </span>
                <div style={{ display: 'flex', gap: '8px' }}>
                  <Button
                    size="sm"
                    variant="outline"
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                  >
                     Previous
                  </Button>
                  <Button
                    size="sm"
                    variant="outline"
                    disabled={page >= totalPages - 1}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Next 
                  </Button>
                </div>
              </div>
            )}
          </>
        )}
      </Card>
    </DashboardLayout>
  );
}
