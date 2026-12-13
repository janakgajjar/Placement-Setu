import { useState, useEffect } from 'react';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import api from '../../lib/api';

function getRemainingLockMinutes(student) {
  if (!student?.accountLocked || !student?.lockoutUntil) return 0;
  const diffMs = new Date(student.lockoutUntil).getTime() - Date.now();
  if (Number.isNaN(diffMs) || diffMs <= 0) return 0;
  return Math.max(1, Math.ceil(diffMs / 60000));
}

export default function StudentInspectModal({
  student,
  onClose,
  onApprove,
  onRequestChanges,
  onUnlock,
  actionLoading = false,
}) {
  const [resumeLoading, setResumeLoading] = useState(false);
  const [resumeError, setResumeError] = useState('');
  const [resumePreviewUrl, setResumePreviewUrl] = useState(null);
  const [resumeContentType, setResumeContentType] = useState('');

  useEffect(() => {
    return () => {
      if (resumePreviewUrl) {
        URL.revokeObjectURL(resumePreviewUrl);
      }
    };
  }, [resumePreviewUrl]);

  useEffect(() => {
    setResumeError('');
    setResumeContentType('');
    setResumePreviewUrl((prev) => {
      if (prev) URL.revokeObjectURL(prev);
      return null;
    });
  }, [student?.id]);

  if (!student) return null;

  const lockMinutes = getRemainingLockMinutes(student);

  const handleLoadResume = async () => {
    try {
      setResumeLoading(true);
      setResumeError('');
      const { blob, contentType } = await api.officer.fetchStudentResumeBlob(student.id);
      const url = URL.createObjectURL(blob);
      setResumePreviewUrl((prev) => {
        if (prev) URL.revokeObjectURL(prev);
        return url;
      });
      setResumeContentType(contentType || '');
    } catch (err) {
      setResumeError(err.message || 'Unable to load student resume.');
    } finally {
      setResumeLoading(false);
    }
  };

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
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px', borderBottom: '1px solid var(--gv-border)', paddingBottom: '12px', gap: '12px', flexWrap: 'wrap' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
            <h3 style={{ margin: 0, color: 'var(--gv-primary-brown)' }}>{student.fullName}</h3>
            <Badge status={student.approvalStatus || 'DRAFT'} />
            {lockMinutes > 0 && <Badge variant="error">Locked ({lockMinutes}m left)</Badge>}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close Inspect Modal"
            style={{ background: 'none', border: 'none', fontSize: '1.5rem', cursor: 'pointer', color: 'var(--gv-text-subtle)' }}
          >
            &times;
          </button>
        </div>

        {lockMinutes > 0 && (
          <div style={{ backgroundColor: '#FFEBEE', border: '1px solid #EF5350', color: '#C62828', padding: '10px 14px', borderRadius: '4px', marginBottom: '16px', fontSize: '0.86rem', display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
            <span>
              <strong>Account Locked:</strong> {lockMinutes} min remaining
              {student.lockoutUntil ? ` (until ${new Date(student.lockoutUntil).toLocaleTimeString()})` : ''}
            </span>
            {onUnlock && (
              <Button size="sm" variant="primary" onClick={() => onUnlock(student)} disabled={actionLoading}>
                Unlock Account
              </Button>
            )}
          </div>
        )}

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '12px', fontSize: '0.9rem', marginBottom: '18px' }}>
          <div><strong>Email:</strong> {student.email || 'N/A'}</div>
          <div><strong>Phone:</strong> {student.phone || 'N/A'}</div>
          <div><strong>Course:</strong> {student.course || 'N/A'} ({student.graduationYear || 'N/A'})</div>
          <div><strong>Institution:</strong> {student.institution || 'Gujarat Vidyapith'}</div>
          <div><strong>APAAR / ABC ID:</strong> <code>{student.apparId || 'N/A'}</code></div>
          <div><strong>CGPA:</strong> {student.cgpa ?? 'N/A'}</div>
          <div><strong>Active Backlogs:</strong> {student.backlogs ?? 0}</div>
          <div><strong>Gender:</strong> {student.gender || 'N/A'}</div>
          <div>
            <strong>Date of Birth:</strong>{' '}
            {student.dateOfBirth
              ? `${student.dateOfBirth} (Age: ${Math.floor((Date.now() - new Date(student.dateOfBirth).getTime()) / (365.25 * 24 * 60 * 60 * 1000))} yrs)`
              : 'N/A'}
          </div>
          <div><strong>Completion:</strong> {student.completionPercentage ?? 0}%</div>
          {student.address && (
            <div style={{ gridColumn: '1 / -1' }}><strong>Address:</strong> {student.address}</div>
          )}
          {student.githubUrl && (
            <div style={{ gridColumn: '1 / -1' }}>
              <strong>GitHub:</strong> <a href={student.githubUrl} target="_blank" rel="noopener noreferrer">{student.githubUrl}</a>
            </div>
          )}
          {student.linkedinUrl && (
            <div style={{ gridColumn: '1 / -1' }}>
              <strong>LinkedIn:</strong> <a href={student.linkedinUrl} target="_blank" rel="noopener noreferrer">{student.linkedinUrl}</a>
            </div>
          )}
        </div>

        {student.skills?.length > 0 && (
          <div style={{ marginBottom: '16px' }}>
            <strong style={{ display: 'block', marginBottom: '6px' }}>Skills:</strong>
            <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
              {student.skills.map((s, i) => (
                <span key={i} style={{ backgroundColor: '#FAF6F5', padding: '3px 8px', borderRadius: '4px', fontSize: '0.8rem', border: '1px solid var(--gv-border)' }}>
                  {typeof s === 'string' ? s : s.name}
                </span>
              ))}
            </div>
          </div>
        )}

        {student.projects?.length > 0 && (
          <div style={{ marginBottom: '16px' }}>
            <strong style={{ display: 'block', marginBottom: '6px' }}>Projects:</strong>
            <ul style={{ margin: 0, paddingLeft: '18px', fontSize: '0.86rem', color: 'var(--gv-text-muted)' }}>
              {student.projects.map((p, i) => (
                <li key={p.id || i} style={{ marginBottom: '4px' }}>
                  <strong>{p.title}</strong>{p.description ? ` — ${p.description}` : ''}
                </li>
              ))}
            </ul>
          </div>
        )}

        {student.certifications?.length > 0 && (
          <div style={{ marginBottom: '16px' }}>
            <strong style={{ display: 'block', marginBottom: '6px' }}>Certifications:</strong>
            <ul style={{ margin: 0, paddingLeft: '18px', fontSize: '0.86rem', color: 'var(--gv-text-muted)' }}>
              {student.certifications.map((c, i) => (
                <li key={c.id || i} style={{ marginBottom: '4px' }}>
                  <strong>{c.name}</strong>{c.issuingOrganization ? ` (${c.issuingOrganization})` : ''}
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Secure Resume Preview / Download */}
        <div style={{ padding: '12px 14px', borderRadius: '6px', backgroundColor: '#FAF6F5', border: '1px solid var(--gv-border)', marginBottom: '16px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
            <div>
              <strong>Uploaded Resume:</strong>{' '}
              <span style={{ fontSize: '0.85rem', color: 'var(--gv-text-muted)' }}>
                {student.resumeUploaded ? `Available (${student.resumeProcessingStatus || 'UPLOADED'})` : 'Not uploaded yet'}
              </span>
            </div>
            {student.resumeUploaded && (
              <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                <Button size="sm" variant="outline" onClick={handleLoadResume} disabled={resumeLoading}>
                  {resumeLoading ? 'Loading Resume...' : resumePreviewUrl ? 'Reload Resume' : 'Preview Resume'}
                </Button>
                {resumePreviewUrl && (
                  <a
                    href={resumePreviewUrl}
                    download={`${(student.fullName || 'student').replace(/\s+/g, '_')}_resume`}
                    className="gv-btn gv-btn--sage gv-btn--sm"
                    style={{ textDecoration: 'none' }}
                  >
                    Download Resume
                  </a>
                )}
              </div>
            )}
          </div>

          {resumeError && (
            <div style={{ marginTop: '8px', color: '#C62828', fontSize: '0.84rem' }}>{resumeError}</div>
          )}

          {resumePreviewUrl && (resumeContentType.includes('pdf') || resumeContentType.includes('text')) && (
            <iframe
              title="Student Resume Preview"
              src={resumePreviewUrl}
              style={{ width: '100%', height: '320px', border: '1px solid var(--gv-border)', borderRadius: '4px', marginTop: '12px', backgroundColor: '#fff' }}
            />
          )}
          {resumePreviewUrl && !resumeContentType.includes('pdf') && !resumeContentType.includes('text') && (
            <div style={{ marginTop: '8px', fontSize: '0.82rem', color: 'var(--gv-text-muted)' }}>
              Inline browser preview is not supported for this document format. Use <strong>Download Resume</strong> above to open it.
            </div>
          )}
        </div>

        {student.reviewRemarks && (
          <div style={{ backgroundColor: '#FFF3E0', border: '1px solid #FFE082', padding: '10px 14px', borderRadius: '4px', marginBottom: '16px', fontSize: '0.85rem' }}>
            <strong>Current Remarks:</strong> {student.reviewRemarks}
          </div>
        )}

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', borderTop: '1px solid var(--gv-border)', paddingTop: '16px', flexWrap: 'wrap' }}>
          <Button variant="outline" onClick={onClose}>
            Close
          </Button>
          {student.approvalStatus === 'SUBMITTED' && onRequestChanges && (
            <Button variant="outline" onClick={() => onRequestChanges(student)} disabled={actionLoading}>
              Request Changes
            </Button>
          )}
          {student.approvalStatus === 'SUBMITTED' && onApprove && (
            <Button variant="sage" onClick={() => onApprove(student.id)} disabled={actionLoading}>
              {actionLoading ? 'Approving...' : 'Approve Profile ✓'}
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
