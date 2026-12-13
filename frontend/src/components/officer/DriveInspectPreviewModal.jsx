import { useState, useEffect } from 'react';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import api from '../../lib/api';

export default function DriveInspectPreviewModal({
  drive,
  onClose,
  onApprove,
  onReject,
  actionLoading = false,
}) {
  const [activeView, setActiveView] = useState('officer'); // 'officer' | 'student'
  const [details, setDetails] = useState(drive);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    setDetails(drive);
    setActiveView('officer');
    setError('');
    if (!drive?.id || String(drive.id).startsWith('d')) return;

    let active = true;
    setLoading(true);
    api.officer
      .getDriveDetails(drive.id)
      .then((res) => {
        if (active && res?.data) {
          setDetails(res.data);
        }
      })
      .catch((err) => {
        if (active) setError(err.message || 'Could not refresh full drive details.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [drive]);

  if (!drive) return null;

  const d = details || drive;
  const skillsList = d.skills || d.requiredSkills || [];

  return (
    <div
      style={{
        position: 'fixed',
        inset: 0,
        backgroundColor: 'rgba(0,0,0,0.55)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        zIndex: 1050,
        padding: '16px',
      }}
      role="dialog"
      aria-modal="true"
    >
      <div
        style={{
          background: '#fff',
          borderRadius: '8px',
          maxWidth: '760px',
          width: '100%',
          maxHeight: '90vh',
          overflowY: 'auto',
          padding: '22px',
          boxShadow: '0 6px 24px rgba(0,0,0,0.18)',
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px', borderBottom: '1px solid var(--gv-border)', paddingBottom: '12px', gap: '10px', flexWrap: 'wrap' }}>
          <div>
            <h3 style={{ margin: 0, color: 'var(--gv-primary-brown)' }}>{d.jobTitle}</h3>
            <div style={{ fontSize: '0.86rem', color: 'var(--gv-text-muted)' }}>
              {d.companyName || 'Verified Corporate Partner'}
              {d.companyWebsite && (
                <>
                  {' · '}
                  <a href={d.companyWebsite} target="_blank" rel="noopener noreferrer" style={{ color: 'var(--gv-portal-cyan-dark)' }}>
                    {d.companyWebsite} ↗
                  </a>
                </>
              )}
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close Drive Preview"
            style={{ background: 'none', border: 'none', fontSize: '1.5rem', cursor: 'pointer', color: 'var(--gv-text-subtle)' }}
          >
            &times;
          </button>
        </div>

        {/* View Switcher: Officer Inspection vs Preview as Student */}
        <div style={{ display: 'flex', gap: '8px', marginBottom: '16px', flexWrap: 'wrap' }}>
          <button
            type="button"
            className={`gv-btn gv-btn--sm ${activeView === 'officer' ? 'gv-btn--primary' : 'gv-btn--outline'}`}
            onClick={() => setActiveView('officer')}
          >
            Officer Inspection
          </button>
          <button
            type="button"
            className={`gv-btn gv-btn--sm ${activeView === 'student' ? 'gv-btn--primary' : 'gv-btn--outline'}`}
            onClick={() => setActiveView('student')}
          >
            Preview as Student (Read-Only)
          </button>
        </div>

        {loading && (
          <div style={{ padding: '12px', fontSize: '0.85rem', color: 'var(--gv-text-muted)' }}>
            Loading latest drive details...
          </div>
        )}

        {error && (
          <div style={{ backgroundColor: '#FFF3E0', border: '1px solid #FFE082', color: '#E65100', padding: '10px 12px', borderRadius: '4px', marginBottom: '14px', fontSize: '0.84rem' }}>
            {error}
          </div>
        )}

        {activeView === 'officer' ? (
          <div>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))', gap: '12px', fontSize: '0.9rem', marginBottom: '16px' }}>
              <div><strong>Status:</strong> <Badge status={d.status} /></div>
              <div><strong>Applicants:</strong> {d.applicantCount ?? 0}</div>
              <div><strong>Drive Type:</strong> {d.driveType || 'FULL_TIME'}</div>
              <div><strong>Vacancies:</strong> {d.vacancies ?? 'N/A'}</div>
              <div><strong>Location:</strong> {d.location || 'Gujarat'}</div>
              <div><strong>CTC Package:</strong> {d.ctc ? `₹${(d.ctc / 100000).toFixed(2)} LPA (₹${Number(d.ctc).toLocaleString()})` : 'N/A'}</div>
              <div><strong>Monthly Stipend:</strong> {d.stipend ? `₹${Number(d.stipend).toLocaleString()}/month` : 'N/A'}</div>
              <div><strong>Min CGPA:</strong> {d.minimumCgpa ?? 'No Bar'}</div>
              <div><strong>Max Backlogs:</strong> {d.maximumBacklogs ?? 'No Bar'}</div>
              <div><strong>Target Course:</strong> {d.requiredCourse || 'Open to All'}</div>
              <div><strong>Graduation Year:</strong> {d.graduationYear || 'All'}</div>
              <div><strong>Max Age:</strong> {d.maximumAge || 'No Limit'}</div>
              <div><strong>Dream Offer:</strong> {d.isDreamOffer ? 'Yes' : 'No'}</div>
              <div><strong>Reg. Start:</strong> {d.registrationStart ? new Date(d.registrationStart).toLocaleString() : 'N/A'}</div>
              <div><strong>Reg. End:</strong> {d.registrationEnd ? new Date(d.registrationEnd).toLocaleString() : 'N/A'}</div>
              <div><strong>Submitted At:</strong> {d.submittedAt ? new Date(d.submittedAt).toLocaleString() : 'N/A'}</div>
            </div>

            {d.reviewRemarks && (
              <div style={{ backgroundColor: '#E8F5E9', border: '1px solid #A5D6A7', color: '#2E7D32', padding: '8px 12px', borderRadius: '4px', marginBottom: '12px', fontSize: '0.84rem' }}>
                <strong>Officer Remarks:</strong> {d.reviewRemarks}
              </div>
            )}
            {d.rejectionReason && (
              <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF9A9A', color: '#C62828', padding: '8px 12px', borderRadius: '4px', marginBottom: '12px', fontSize: '0.84rem' }}>
                <strong>Rejection Reason:</strong> {d.rejectionReason}
              </div>
            )}

            {d.description && (
              <div style={{ marginBottom: '16px' }}>
                <strong style={{ display: 'block', marginBottom: '4px' }}>Job Description:</strong>
                <p style={{ margin: 0, fontSize: '0.88rem', color: 'var(--gv-text-muted)', whiteSpace: 'pre-line' }}>
                  {d.description}
                </p>
              </div>
            )}

            <div style={{ marginBottom: '16px' }}>
              <strong style={{ display: 'block', marginBottom: '6px' }}>Required Skills:</strong>
              {skillsList.length > 0 ? (
                <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                  {skillsList.map((s, idx) => (
                    <span key={idx} style={{ backgroundColor: '#EFE8DD', color: 'var(--gv-primary-brown)', padding: '3px 8px', borderRadius: '4px', fontSize: '0.8rem', fontWeight: 600 }}>
                      {s}
                    </span>
                  ))}
                </div>
              ) : (
                <span style={{ fontSize: '0.85rem', color: 'var(--gv-text-subtle)' }}>No mandatory skills specified (open to all eligible students).</span>
              )}
            </div>
          </div>
        ) : (
          <div style={{ border: '1px solid var(--gv-border)', borderRadius: '8px', padding: '18px', backgroundColor: '#FAF6F5' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px', flexWrap: 'wrap', gap: '8px' }}>
              <Badge status={d.status || 'PUBLISHED'} />
              <span style={{ fontSize: '0.75rem', fontWeight: 700, color: '#0288D1', backgroundColor: '#E1F5FE', padding: '2px 8px', borderRadius: '4px' }}>
                STUDENT PREVIEW (READ-ONLY)
              </span>
            </div>
            <h4 style={{ margin: '0 0 4px', color: 'var(--gv-primary-brown)', fontSize: '1.15rem' }}>{d.jobTitle}</h4>
            <p style={{ margin: '0 0 12px', fontWeight: 600, color: 'var(--gv-text-main)' }}>{d.companyName || 'Verified Corporate Partner'}</p>

            <div style={{ display: 'flex', flexDirection: 'column', gap: '6px', fontSize: '0.86rem', color: 'var(--gv-text-muted)', marginBottom: '14px' }}>
              <div><strong>Location:</strong> {d.location || 'Gujarat'}</div>
              <div><strong>Target Course:</strong> {d.requiredCourse || 'Open to All'}</div>
              <div><strong>Min CGPA:</strong> {d.minimumCgpa ? `${d.minimumCgpa} / 10` : 'No Bar'}</div>
              {d.ctc && <div style={{ color: 'var(--gv-primary-brown-dark)', fontWeight: 700 }}><strong>CTC Package:</strong> ₹{(d.ctc / 100000).toFixed(1)} LPA</div>}
              {d.stipend && <div style={{ color: 'var(--gv-sage-green-dark)', fontWeight: 700 }}><strong>Monthly Stipend:</strong> ₹{d.stipend.toLocaleString()}/month</div>}
            </div>

            {d.description && (
              <p style={{ fontSize: '0.85rem', color: 'var(--gv-text-muted)', marginBottom: '14px', whiteSpace: 'pre-line' }}>
                {d.description}
              </p>
            )}

            {skillsList.length > 0 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '14px' }}>
                {skillsList.map((s, idx) => (
                  <span key={idx} style={{ backgroundColor: '#EFE8DD', color: 'var(--gv-primary-brown)', fontSize: '0.75rem', padding: '3px 7px', borderRadius: '3px', fontWeight: 600 }}>
                    {s}
                  </span>
                ))}
              </div>
            )}

            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', borderTop: '1px solid var(--gv-border)', paddingTop: '12px', flexWrap: 'wrap', gap: '10px' }}>
              <span style={{ fontSize: '0.85rem' }}>👥 {d.vacancies || 0} Vacancies</span>
              <button type="button" className="gv-btn gv-btn--primary gv-btn--sm" disabled style={{ opacity: 0.6, cursor: 'not-allowed' }}>
                Apply via Portal (Student Preview Only)
              </button>
            </div>
          </div>
        )}

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', borderTop: '1px solid var(--gv-border)', paddingTop: '16px', marginTop: '16px', flexWrap: 'wrap' }}>
          <Button variant="outline" onClick={onClose}>
            Close
          </Button>
          {d.status === 'PENDING_APPROVAL' && onReject && (
            <Button variant="outline" onClick={() => onReject(d)} disabled={actionLoading}>
              Reject
            </Button>
          )}
          {d.status === 'PENDING_APPROVAL' && onApprove && (
            <Button variant="sage" onClick={() => onApprove(d)} disabled={actionLoading}>
              {actionLoading ? 'Approving...' : 'Approve & Publish ✓'}
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
