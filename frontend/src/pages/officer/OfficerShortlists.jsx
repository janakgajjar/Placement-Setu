import { useState, useEffect, useCallback } from 'react';
import DashboardLayout from '../../components/layout/DashboardLayout';
import Card from '../../components/ui/Card';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import api from '../../lib/api';

const STATUS_TABS = [
  { id: '', label: 'All Submissions' },
  { id: 'SUBMITTED', label: 'Submitted' },
  { id: 'UNDER_REVIEW', label: 'Under Review' },
  { id: 'EMAIL_SENDING', label: 'Sending Emails' },
  { id: 'EMAIL_PARTIALLY_SENT', label: 'Partially Sent' },
  { id: 'EMAIL_SENT', label: 'Emails Sent' },
  { id: 'REVISION_REQUESTED', label: 'Revision Requested' },
  { id: 'REJECTED', label: 'Rejected' },
];

export default function OfficerShortlists() {
  const [shortlists, setShortlists] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [feedback, setFeedback] = useState(null);
  const [actionLoading, setActionLoading] = useState(false);

  // Selected shortlist details + email tracking
  const [selected, setSelected] = useState(null);
  const [emailSummary, setEmailSummary] = useState(null);
  const [remarksModal, setRemarksModal] = useState({ isOpen: false, mode: '', shortlistId: null, remarks: '', error: '' });

  const loadShortlists = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const res = await api.officer.shortlists.list(statusFilter);
      if (res?.data) {
        setShortlists(res.data);
      }
    } catch (err) {
      setError(err.message || 'Failed to load shortlist submissions.');
    } finally {
      setLoading(false);
    }
  }, [statusFilter]);

  useEffect(() => {
    loadShortlists();
  }, [loadShortlists]);

  const openDetails = async (shortlist) => {
    setSelected(shortlist);
    setEmailSummary(null);
    try {
      const detailRes = await api.officer.shortlists.get(shortlist.id);
      if (detailRes?.data) setSelected(detailRes.data);
      if (['EMAIL_SENDING', 'EMAIL_PARTIALLY_SENT', 'EMAIL_SENT'].includes(shortlist.status)) {
        const emailRes = await api.officer.shortlists.getEmailStatus(shortlist.id);
        if (emailRes?.data) setEmailSummary(emailRes.data);
      }
    } catch (err) {
      console.warn('Error loading shortlist details:', err);
    }
  };

  const handleMarkUnderReview = async (shortlistId) => {
    try {
      setActionLoading(true);
      const res = await api.officer.shortlists.markUnderReview(shortlistId);
      if (res?.data) setSelected(res.data);
      await loadShortlists();
    } catch (err) {
      alert(err.message || 'Could not mark under review.');
    } finally {
      setActionLoading(false);
    }
  };

  const handleSendInvitations = async (shortlistId) => {
    try {
      setActionLoading(true);
      const res = await api.officer.shortlists.sendInvitations(shortlistId);
      if (res?.data) setSelected(res.data);
      const emailRes = await api.officer.shortlists.getEmailStatus(shortlistId);
      if (emailRes?.data) setEmailSummary(emailRes.data);
      setFeedback('Interview invitation emails have been queued for individual delivery via EmailOutboxDispatcher.');
      await loadShortlists();
    } catch (err) {
      alert(err.message || 'Failed to trigger interview invitations.');
    } finally {
      setActionLoading(false);
    }
  };

  const handleRetryFailed = async (shortlistId) => {
    try {
      setActionLoading(true);
      const res = await api.officer.shortlists.retryFailedEmails(shortlistId);
      if (res?.data) setEmailSummary(res.data);
      setFeedback('Unsuccessful interview invitation emails have been re-queued for delivery.');
      await loadShortlists();
    } catch (err) {
      alert(err.message || 'Failed to retry emails.');
    } finally {
      setActionLoading(false);
    }
  };

  const handleSubmitRemarks = async (e) => {
    e.preventDefault();
    if (!remarksModal.remarks || remarksModal.remarks.trim().length < 5) {
      setRemarksModal((prev) => ({ ...prev, error: 'Please provide at least 5 characters of remarks.' }));
      return;
    }

    try {
      setActionLoading(true);
      if (remarksModal.mode === 'revision') {
        await api.officer.shortlists.requestRevision(remarksModal.shortlistId, remarksModal.remarks.trim());
        setFeedback('Revision requested. The company has been notified to update and resubmit.');
      } else {
        await api.officer.shortlists.reject(remarksModal.shortlistId, remarksModal.remarks.trim());
        setFeedback('Shortlist rejected. The company has been notified.');
      }
      setRemarksModal({ isOpen: false, mode: '', shortlistId: null, remarks: '', error: '' });
      setSelected(null);
      await loadShortlists();
    } catch (err) {
      setRemarksModal((prev) => ({ ...prev, error: err.message || 'Action failed.' }));
    } finally {
      setActionLoading(false);
    }
  };

  const handleDownloadResume = async (applicationId, fullName) => {
    try {
      await api.resume.downloadForApplication(applicationId, `${(fullName || 'candidate').replace(/\s+/g, '_')}_resume.pdf`);
    } catch (err) {
      alert(err.message || 'Failed to download resume.');
    }
  };

  return (
    <DashboardLayout
      title="Shortlist Submissions &amp; Interview Invitations"
      breadcrumbs={[{ label: 'Officer Desk' }, { label: 'Shortlist Submissions' }]}
    >
      <Modal
        isOpen={Boolean(feedback)}
        title="Action Completed"
        message={feedback}
        onConfirm={() => setFeedback(null)}
      />

      {/* Revision / Reject Remarks Modal */}
      {remarksModal.isOpen && (
        <div style={{ position: 'fixed', inset: 0, backgroundColor: 'rgba(0,0,0,0.55)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 100000, padding: '16px' }}>
          <div style={{ background: '#fff', borderRadius: '8px', maxWidth: '500px', width: '100%', padding: '24px' }}>
            <h3 style={{ margin: '0 0 10px', color: remarksModal.mode === 'reject' ? '#C62828' : 'var(--gv-primary-brown)' }}>
              {remarksModal.mode === 'reject' ? 'Reject Shortlist Submission' : 'Request Shortlist Revision'}
            </h3>
            {remarksModal.error && (
              <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '8px 12px', borderRadius: '4px', marginBottom: '12px', fontSize: '0.84rem' }}>
                {remarksModal.error}
              </div>
            )}
            <form onSubmit={handleSubmitRemarks}>
              <textarea
                className="gv-input"
                rows={4}
                placeholder="Provide clear remarks for the company..."
                value={remarksModal.remarks}
                onChange={(e) => setRemarksModal((prev) => ({ ...prev, remarks: e.target.value, error: '' }))}
                required
              />
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '14px' }}>
                <Button type="button" variant="outline" onClick={() => setRemarksModal({ isOpen: false, mode: '', shortlistId: null, remarks: '', error: '' })}>
                  Cancel
                </Button>
                <Button type="submit" variant={remarksModal.mode === 'reject' ? 'danger' : 'primary'} disabled={actionLoading}>
                  {actionLoading ? 'Submitting...' : 'Confirm'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Detail Review & Email Tracking Modal */}
      {selected && (
        <div style={{ position: 'fixed', inset: 0, backgroundColor: 'rgba(0,0,0,0.55)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 99999, padding: '16px' }}>
          <div style={{ background: '#fff', borderRadius: '8px', maxWidth: '860px', width: '100%', maxHeight: '90vh', overflowY: 'auto', padding: '24px', borderTop: '5px solid var(--gv-primary)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '12px', marginBottom: '16px' }}>
              <div>
                <h2 style={{ margin: '0 0 4px', color: 'var(--gv-primary-brown)' }}>{selected.jobTitle}</h2>
                <div style={{ fontSize: '0.9rem', color: '#555' }}>
                  <strong>{selected.companyName}</strong> · {selected.selectedCount} shortlisted out of {selected.totalApplicants} applicants
                </div>
              </div>
              <Badge status={selected.status} />
            </div>

            {/* Interview Schedule Box */}
            <div style={{ backgroundColor: '#FAF6F5', padding: '14px 18px', borderRadius: '6px', border: '1px solid var(--gv-border)', marginBottom: '16px', fontSize: '0.86rem' }}>
              <div style={{ fontWeight: 700, color: 'var(--gv-primary-brown)', marginBottom: '8px' }}>
                Interview Schedule (IST)
              </div>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '8px' }}>
                <div><strong>Date:</strong> {selected.interviewDate || 'N/A'}</div>
                <div><strong>Time:</strong> {selected.interviewTime ? `${selected.interviewTime} IST` : 'N/A'}</div>
                <div><strong>Venue:</strong> {selected.interviewVenue || 'N/A'}</div>
              </div>
              {selected.interviewInstructions && (
                <div style={{ marginTop: '8px' }}><strong>Instructions:</strong> {selected.interviewInstructions}</div>
              )}
            </div>

            {/* Shortlisted Candidates */}
            <h4 style={{ margin: '0 0 8px', color: '#333' }}>Shortlisted Candidates ({selected.items?.length || 0})</h4>
            <div className="gv-table-responsive" style={{ marginBottom: '18px' }}>
              <table className="gv-table">
                <thead>
                  <tr>
                    <th>Student</th>
                    <th>Course &amp; Academics</th>
                    <th>Application Status</th>
                    <th>Resume</th>
                  </tr>
                </thead>
                <tbody>
                  {(selected.items || []).map((item) => (
                    <tr key={item.id}>
                      <td>
                        <strong>{item.fullName}</strong>
                        <div style={{ fontSize: '0.75rem', color: '#666' }}>{item.email}</div>
                      </td>
                      <td>
                        {item.course} · CGPA: <strong>{item.cgpa ?? 'N/A'}</strong> · Backlogs: {item.backlogs ?? 0}
                      </td>
                      <td><Badge status={item.applicationStatus} /></td>
                      <td>
                        {item.hasResume ? (
                          <Button size="sm" variant="outline" onClick={() => handleDownloadResume(item.applicationId, item.fullName)}>
                            Download ↓
                          </Button>
                        ) : (
                          <span style={{ fontSize: '0.75rem', color: '#999' }}>None</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {/* Email Delivery Tracker */}
            {emailSummary && (
              <div style={{ marginBottom: '18px', padding: '14px', borderRadius: '6px', border: '1px solid var(--gv-border)', backgroundColor: '#FDFCFB' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px', marginBottom: '10px' }}>
                  <h4 style={{ margin: 0, color: '#333' }}>Email Delivery Status</h4>
                  <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', fontSize: '0.78rem', fontWeight: 700 }}>
                    <span>Total: {emailSummary.totalEmails}</span>
                    <span style={{ color: '#2E7D32' }}>Sent: {emailSummary.sentCount}</span>
                    <span style={{ color: '#0288D1' }}>Pending: {emailSummary.pendingCount}</span>
                    <span style={{ color: '#C62828' }}>Failed: {emailSummary.failedCount}</span>
                    <span style={{ color: '#EF6C00' }}>Skipped: {emailSummary.skippedCount}</span>
                  </div>
                </div>

                {emailSummary.skippedCount > 0 && (
                  <div style={{ backgroundColor: '#FFF3E0', border: '1px solid #FFB74D', color: '#E65100', padding: '8px 12px', borderRadius: '4px', marginBottom: '10px', fontSize: '0.8rem' }}>
                    One or more emails were SKIPPED because SMTP delivery was disabled or unconfigured. Enable SMTP (`MAIL_ENABLED=true`) and retry to deliver them.
                  </div>
                )}

                <div className="gv-table-responsive">
                  <table className="gv-table">
                    <thead>
                      <tr>
                        <th>Student</th>
                        <th>Email</th>
                        <th>Status</th>
                        <th>Attempts</th>
                        <th>Last Error</th>
                      </tr>
                    </thead>
                    <tbody>
                      {(emailSummary.items || []).map((row) => (
                        <tr key={row.outboxId}>
                          <td>{row.studentName}</td>
                          <td>{row.recipientEmail}</td>
                          <td><Badge status={row.status} /></td>
                          <td>{row.attempts} / {row.maxAttempts}</td>
                          <td style={{ fontSize: '0.75rem', color: '#C62828' }}>{row.lastError || '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {(emailSummary.failedCount > 0 || (emailSummary.skippedCount > 0 && emailSummary.mailDeliveryReady)) && (
                  <div style={{ marginTop: '12px', display: 'flex', justifyContent: 'flex-end' }}>
                    <Button size="sm" variant="primary" onClick={() => handleRetryFailed(selected.id)} disabled={actionLoading}>
                      Retry Failed / Skipped Emails ⟳
                    </Button>
                  </div>
                )}
              </div>
            )}

            {/* Action Buttons */}
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', flexWrap: 'wrap', borderTop: '1px solid var(--gv-border)', paddingTop: '14px' }}>
              <Button variant="outline" onClick={() => setSelected(null)}>Close</Button>
              {selected.status === 'SUBMITTED' && (
                <Button variant="outline" onClick={() => handleMarkUnderReview(selected.id)} disabled={actionLoading}>
                  Mark Under Review
                </Button>
              )}
              {(selected.status === 'SUBMITTED' || selected.status === 'UNDER_REVIEW') && (
                <>
                  <Button
                    variant="outline"
                    onClick={() => setRemarksModal({ isOpen: true, mode: 'revision', shortlistId: selected.id, remarks: '', error: '' })}
                    disabled={actionLoading}
                  >
                    Request Revision
                  </Button>
                  <Button
                    variant="danger"
                    onClick={() => setRemarksModal({ isOpen: true, mode: 'reject', shortlistId: selected.id, remarks: '', error: '' })}
                    disabled={actionLoading}
                  >
                    Reject
                  </Button>
                  <Button variant="sage" onClick={() => handleSendInvitations(selected.id)} disabled={actionLoading}>
                    {actionLoading ? 'Triggering...' : 'Send Interview Invitation Emails ✉'}
                  </Button>
                </>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Status Filter Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--gv-border)', marginBottom: '20px', overflowX: 'auto', paddingBottom: '4px' }}>
        {STATUS_TABS.map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => setStatusFilter(tab.id)}
            style={{
              padding: '8px 14px',
              border: 'none',
              background: 'none',
              cursor: 'pointer',
              fontWeight: 600,
              fontSize: '0.85rem',
              whiteSpace: 'nowrap',
              color: statusFilter === tab.id ? 'var(--gv-primary)' : 'var(--gv-text-muted)',
              borderBottom: statusFilter === tab.id ? '2px solid var(--gv-primary)' : '2px solid transparent',
            }}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {error && (
        <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '12px', borderRadius: '4px', marginBottom: '18px' }}>
          {error}
        </div>
      )}

      <Card title={`Submitted Shortlists (${shortlists.length})`}>
        {loading ? (
          <div style={{ textAlign: 'center', padding: '40px', color: '#666' }}>
            Loading shortlist submissions...
          </div>
        ) : (
          <div className="gv-table-responsive">
            <table className="gv-table">
              <thead>
                <tr>
                  <th>Company &amp; Drive</th>
                  <th>Candidates</th>
                  <th>Interview Schedule (IST)</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {shortlists.length > 0 ? (
                  shortlists.map((sl) => (
                    <tr key={sl.id}>
                      <td>
                        <strong style={{ color: 'var(--gv-primary-brown)' }}>{sl.jobTitle}</strong>
                        <div style={{ fontSize: '0.8rem', color: '#555' }}>{sl.companyName}</div>
                      </td>
                      <td>
                        <strong>{sl.selectedCount}</strong> shortlisted / {sl.totalApplicants} applied
                      </td>
                      <td style={{ fontSize: '0.82rem' }}>
                        <div>{sl.interviewDate || 'N/A'} · {sl.interviewTime ? `${sl.interviewTime} IST` : 'N/A'}</div>
                        <div style={{ color: '#666' }}>{sl.interviewVenue || 'N/A'}</div>
                      </td>
                      <td><Badge status={sl.status} /></td>
                      <td>
                        <Button size="sm" variant="primary" onClick={() => openDetails(sl)}>
                          Review &amp; Manage →
                        </Button>
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan="5" style={{ textAlign: 'center', padding: '35px', color: '#777' }}>
                      No shortlist submissions found under this filter.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </DashboardLayout>
  );
}
