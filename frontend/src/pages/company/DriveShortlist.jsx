import { useState, useEffect, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import DashboardLayout from '../../components/layout/DashboardLayout';
import Card from '../../components/ui/Card';
import Button from '../../components/ui/Button';
import Badge from '../../components/ui/Badge';
import Modal from '../../components/ui/Modal';
import { ROUTES } from '../../lib/routes';
import api from '../../lib/api';

function getTodayIstString() {
  const now = new Date();
  const istOffsetMs = 5.5 * 60 * 60 * 1000;
  const ist = new Date(now.getTime() + now.getTimezoneOffset() * 60000 + istOffsetMs);
  return ist.toISOString().slice(0, 10);
}

export default function DriveShortlist() {
  const { driveId } = useParams();

  const [drive, setDrive] = useState(null);
  const [applicants, setApplicants] = useState([]);
  const [shortlist, setShortlist] = useState(null);
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState(false);
  const [error, setError] = useState(null);
  const [feedback, setFeedback] = useState(null);

  // Interview form state
  const [interviewDate, setInterviewDate] = useState('');
  const [interviewTime, setInterviewTime] = useState('');
  const [interviewVenue, setInterviewVenue] = useState('');
  const [interviewInstructions, setInterviewInstructions] = useState('');
  const [formError, setFormError] = useState('');
  const [previewOpen, setPreviewOpen] = useState(false);

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);

      const [driveRes, appsRes, slRes] = await Promise.all([
        api.company.getDrive(driveId),
        api.application.getDriveApplicants(driveId),
        api.company.shortlist.get(driveId),
      ]);

      if (driveRes?.data) setDrive(driveRes.data);
      if (appsRes?.data) setApplicants(appsRes.data);
      if (slRes?.data) {
        setShortlist(slRes.data);
        setInterviewDate(slRes.data.interviewDate || '');
        setInterviewTime(slRes.data.interviewTime || '');
        setInterviewVenue(slRes.data.interviewVenue || '');
        setInterviewInstructions(slRes.data.interviewInstructions || '');
      }
    } catch (err) {
      setError(err.message || 'Failed to load drive applicants and shortlist.');
    } finally {
      setLoading(false);
    }
  }, [driveId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const shortlistedAppIds = new Set((shortlist?.items || []).map((i) => i.applicationId));
  const isEditable = shortlist?.status === 'DRAFT' || shortlist?.status === 'REVISION_REQUESTED';

  const handleToggleShortlist = async (app) => {
    if (!isEditable) return;
    try {
      setActionLoading(true);
      setError(null);
      let res;
      if (shortlistedAppIds.has(app.id)) {
        res = await api.company.shortlist.removeItem(driveId, app.id);
      } else {
        res = await api.company.shortlist.addItem(driveId, app.id);
      }
      if (res?.data) {
        setShortlist(res.data);
      }
    } catch (err) {
      setError(err.message || 'Could not update shortlist.');
    } finally {
      setActionLoading(false);
    }
  };

  const handleDownloadResume = async (app) => {
    try {
      await api.resume.downloadForApplication(app.id, `${(app.studentName || 'candidate').replace(/\s+/g, '_')}_resume.pdf`);
    } catch (err) {
      alert(err.message || 'Failed to download resume.');
    }
  };

  const handleOpenPreview = (e) => {
    e.preventDefault();
    setFormError('');

    if (!shortlist?.items?.length) {
      setFormError('Please select at least one candidate before submitting the shortlist.');
      return;
    }
    const todayIst = getTodayIstString();
    if (!interviewDate || interviewDate <= todayIst) {
      setFormError('Interview date must be a future date (IST).');
      return;
    }
    if (!interviewTime.trim()) {
      setFormError('Interview time is required (e.g., 10:30 AM).');
      return;
    }
    if (!interviewVenue.trim()) {
      setFormError('Interview venue / location cannot be blank.');
      return;
    }

    setPreviewOpen(true);
  };

  const handleConfirmSubmit = async () => {
    try {
      setActionLoading(true);
      setFormError('');
      const res = await api.company.shortlist.submit(driveId, {
        interviewDate,
        interviewTime: interviewTime.trim(),
        interviewVenue: interviewVenue.trim(),
        interviewInstructions: interviewInstructions.trim() || null,
      });
      if (res?.data) {
        setShortlist(res.data);
      }
      setPreviewOpen(false);
      setFeedback('Shortlist and interview schedule have been submitted to the Placement Officer for review and invitation dispatch.');
    } catch (err) {
      setPreviewOpen(false);
      setFormError(err.message || 'Failed to submit shortlist.');
    } finally {
      setActionLoading(false);
    }
  };

  const ineligibleStatuses = ['WITHDRAWN', 'REJECTED', 'SELECTED'];

  return (
    <DashboardLayout
      title={drive ? `Shortlist Candidates · ${drive.jobTitle}` : 'Drive Shortlist Management'}
      breadcrumbs={[
        { label: 'Recruiter Workspace' },
        { label: 'Manage Drives', to: ROUTES.COMPANY_DRIVES },
        { label: 'Applicant Shortlist' },
      ]}
    >
      <Modal
        isOpen={Boolean(feedback)}
        title="Shortlist Submitted"
        message={feedback}
        onConfirm={() => setFeedback(null)}
      />

      {/* Preview Confirmation Modal */}
      {previewOpen && (
        <div
          className="gv-modal-overlay"
          style={{
            position: 'fixed',
            inset: 0,
            backgroundColor: 'rgba(0,0,0,0.6)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 99999,
            padding: '16px',
          }}
        >
          <div
            style={{
              backgroundColor: '#FFFFFF',
              borderRadius: '8px',
              maxWidth: '580px',
              width: '100%',
              padding: '24px',
              borderTop: '5px solid var(--gv-primary, #563828)',
              boxShadow: '0 8px 30px rgba(0,0,0,0.25)',
            }}
          >
            <h3 style={{ margin: '0 0 8px', color: 'var(--gv-primary-brown)' }}>
              Confirm Shortlist Submission
            </h3>
            <p style={{ fontSize: '0.86rem', color: '#555', marginBottom: '16px' }}>
              Once submitted, this shortlist will be forwarded to the Placement Officer and cannot be edited unless revisions are requested.
            </p>

            <div style={{ backgroundColor: '#FAF6F5', padding: '14px', borderRadius: '6px', border: '1px solid var(--gv-border)', marginBottom: '16px', fontSize: '0.86rem' }}>
              <div><strong>Selected Candidates:</strong> {shortlist?.selectedCount || 0}</div>
              <div><strong>Interview Date (IST):</strong> {interviewDate}</div>
              <div><strong>Interview Time (IST):</strong> {interviewTime} IST</div>
              <div><strong>Venue:</strong> {interviewVenue}</div>
              {interviewInstructions && (
                <div><strong>Instructions:</strong> {interviewInstructions}</div>
              )}
            </div>

            <div style={{ maxHeight: '160px', overflowY: 'auto', marginBottom: '16px', border: '1px solid #EEE', borderRadius: '4px', padding: '8px 12px' }}>
              <div style={{ fontSize: '0.78rem', fontWeight: 700, color: '#666', marginBottom: '6px' }}>
                SHORTLISTED CANDIDATES:
              </div>
              {(shortlist?.items || []).map((item, idx) => (
                <div key={item.id} style={{ fontSize: '0.84rem', padding: '3px 0' }}>
                  {idx + 1}. <strong>{item.fullName}</strong> ({item.course} · CGPA {item.cgpa ?? 'N/A'})
                </div>
              ))}
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
              <Button variant="outline" onClick={() => setPreviewOpen(false)} disabled={actionLoading}>
                Back to Edit
              </Button>
              <Button variant="sage" onClick={handleConfirmSubmit} disabled={actionLoading}>
                {actionLoading ? 'Submitting...' : 'Confirm & Submit Shortlist ✓'}
              </Button>
            </div>
          </div>
        </div>
      )}

      {/* Header & Back link */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '18px', flexWrap: 'wrap', gap: '10px' }}>
        <Link to={ROUTES.COMPANY_DRIVES} className="gv-btn gv-btn--outline gv-btn--sm">
          ← Back to Drives
        </Link>
        {shortlist && (
          <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
            <span style={{ fontSize: '0.85rem', fontWeight: 600, color: '#444' }}>
              Shortlist Status:
            </span>
            <Badge status={shortlist.status} />
          </div>
        )}
      </div>

      {error && (
        <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '12px 16px', borderRadius: '4px', marginBottom: '18px', fontSize: '0.88rem' }}>
          {error}
        </div>
      )}

      {shortlist?.status === 'REVISION_REQUESTED' && shortlist?.reviewRemarks && (
        <div style={{ backgroundColor: '#FFF8E1', border: '1.5px solid #FFB300', color: '#795548', padding: '14px 18px', borderRadius: '6px', marginBottom: '18px', fontSize: '0.88rem' }}>
          <strong>Placement Officer Revision Remarks:</strong> {shortlist.reviewRemarks}
        </div>
      )}

      {!loading && shortlist && !isEditable && (
        <div style={{ backgroundColor: '#E0F7FA', border: '1px solid #80DEEA', color: '#006064', padding: '12px 16px', borderRadius: '6px', marginBottom: '18px', fontSize: '0.88rem' }}>
          <strong>Locked (Read-Only):</strong> This shortlist has been submitted ({shortlist.status}) and is managed by the Placement Officer.
        </div>
      )}

      {loading ? (
        <Card title="Loading Drive Applicants...">
          <div style={{ textAlign: 'center', padding: '40px', color: '#666' }}>
            Loading applicants and shortlist data...
          </div>
        </Card>
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 2fr) minmax(300px, 1fr)', gap: '20px', alignItems: 'start' }}>
          {/* Left: Drive Applicants Table */}
          <Card title={`Drive Applicants (${applicants.length}) — ${drive?.jobTitle || ''}`}>
            <p style={{ fontSize: '0.84rem', color: 'var(--gv-text-muted)', marginBottom: '16px' }}>
              Only candidates who applied directly to this placement drive are listed below. Selecting or removing candidates keeps their application status unchanged until the Placement Officer triggers interview invitations.
            </p>

            <div className="gv-table-responsive">
              <table className="gv-table">
                <thead>
                  <tr>
                    <th>Applicant</th>
                    <th>Academics</th>
                    <th>Status</th>
                    <th>Resume</th>
                    <th>Shortlist</th>
                  </tr>
                </thead>
                <tbody>
                  {applicants.length > 0 ? (
                    applicants.map((app) => {
                      const isSelected = shortlistedAppIds.has(app.id);
                      const isIneligible = ineligibleStatuses.includes(app.status);

                      return (
                        <tr key={app.id} style={{ backgroundColor: isSelected ? '#F1F8E9' : 'transparent' }}>
                          <td>
                            <strong style={{ color: 'var(--gv-primary-brown)' }}>{app.studentName || 'Applicant'}</strong>
                            <div style={{ fontSize: '0.76rem', color: '#555' }}>{app.studentEmail}</div>
                            {app.studentPhone && (
                              <div style={{ fontSize: '0.74rem', color: '#777' }}>{app.studentPhone}</div>
                            )}
                          </td>
                          <td>
                            <div style={{ fontSize: '0.82rem', fontWeight: 600 }}>{app.studentCourse || 'N/A'}</div>
                            <div style={{ fontSize: '0.76rem', color: '#555' }}>
                              CGPA: <strong>{app.studentCgpa ?? 'N/A'}</strong> · Backlogs: <strong>{app.studentBacklogs ?? 0}</strong>
                            </div>
                          </td>
                          <td>
                            <Badge status={app.status} />
                          </td>
                          <td>
                            {app.resumeUrl ? (
                              <Button size="sm" variant="outline" onClick={() => handleDownloadResume(app)}>
                                Resume ↓
                              </Button>
                            ) : (
                              <span style={{ fontSize: '0.75rem', color: '#999' }}>No file</span>
                            )}
                          </td>
                          <td>
                            {isIneligible ? (
                              <span style={{ fontSize: '0.75rem', color: '#999', fontStyle: 'italic' }}>
                                Not eligible ({app.status})
                              </span>
                            ) : (
                              <Button
                                size="sm"
                                variant={isSelected ? 'outline' : 'sage'}
                                disabled={!isEditable || actionLoading}
                                onClick={() => handleToggleShortlist(app)}
                              >
                                {isSelected ? 'Remove ✕' : 'Shortlist +'}
                              </Button>
                            )}
                          </td>
                        </tr>
                      );
                    })
                  ) : (
                    <tr>
                      <td colSpan="5" style={{ textAlign: 'center', padding: '30px', color: '#777' }}>
                        No applications were submitted for this placement drive.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Right: Shortlist Summary & Interview Details Form */}
          <Card title={`Shortlist Submission (${shortlist?.selectedCount || 0} Selected)`}>
            <div style={{ marginBottom: '14px', padding: '10px 12px', backgroundColor: '#FAF6F5', borderRadius: '4px', border: '1px solid var(--gv-border)', fontSize: '0.84rem' }}>
              <div><strong>Selected Count:</strong> {shortlist?.selectedCount || 0} of {applicants.length} applicants</div>
              {shortlist?.submittedAt && (
                <div style={{ marginTop: '4px', fontSize: '0.76rem', color: '#666' }}>
                  Submitted: {new Date(shortlist.submittedAt).toLocaleString('en-IN', { timeZone: 'Asia/Kolkata' })} IST
                </div>
              )}
            </div>

            {formError && (
              <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '8px 12px', borderRadius: '4px', marginBottom: '12px', fontSize: '0.82rem' }}>
                {formError}
              </div>
            )}

            <form onSubmit={handleOpenPreview} style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, marginBottom: '4px' }}>
                  Interview Date (IST) *
                </label>
                <input
                  type="date"
                  className="gv-input"
                  value={interviewDate}
                  min={getTodayIstString()}
                  onChange={(e) => setInterviewDate(e.target.value)}
                  disabled={!isEditable}
                  required
                />
              </div>

              <div>
                <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, marginBottom: '4px' }}>
                  Interview Time (IST) *
                </label>
                <input
                  type="text"
                  className="gv-input"
                  placeholder="e.g. 10:30 AM"
                  value={interviewTime}
                  onChange={(e) => setInterviewTime(e.target.value)}
                  disabled={!isEditable}
                  required
                />
              </div>

              <div>
                <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, marginBottom: '4px' }}>
                  Interview Venue / Location *
                </label>
                <input
                  type="text"
                  className="gv-input"
                  placeholder="e.g. Placement Seminar Hall, Block A"
                  value={interviewVenue}
                  onChange={(e) => setInterviewVenue(e.target.value)}
                  disabled={!isEditable}
                  required
                />
              </div>

              <div>
                <label style={{ display: 'block', fontSize: '0.82rem', fontWeight: 600, marginBottom: '4px' }}>
                  Additional Interview Instructions (Optional)
                </label>
                <textarea
                  className="gv-input"
                  rows={3}
                  placeholder="Carry university ID card, 2 copies of updated resume..."
                  value={interviewInstructions}
                  onChange={(e) => setInterviewInstructions(e.target.value)}
                  disabled={!isEditable}
                />
              </div>

              {isEditable && (
                <Button type="submit" variant="primary" disabled={actionLoading || !shortlist?.selectedCount}>
                  Review &amp; Submit Shortlist →
                </Button>
              )}
            </form>
          </Card>
        </div>
      )}
    </DashboardLayout>
  );
}
