import Button from '../ui/Button';
import Badge from '../ui/Badge';

export default function CompanyInspectModal({
  company,
  onClose,
  onApprove,
  onReject,
  actionLoading = false,
}) {
  if (!company) return null;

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
          maxWidth: '640px',
          width: '100%',
          maxHeight: '90vh',
          overflowY: 'auto',
          padding: '22px',
          boxShadow: '0 6px 24px rgba(0,0,0,0.18)',
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px', borderBottom: '1px solid var(--gv-border)', paddingBottom: '12px', gap: '10px', flexWrap: 'wrap' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
            <h3 style={{ margin: 0, color: 'var(--gv-primary-brown)' }}>{company.companyName}</h3>
            <Badge status={company.accountStatus || 'PENDING'} />
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close Company Inspect"
            style={{ background: 'none', border: 'none', fontSize: '1.5rem', cursor: 'pointer', color: 'var(--gv-text-subtle)' }}
          >
            &times;
          </button>
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '12px', fontSize: '0.9rem', marginBottom: '18px' }}>
          <div><strong>GSTIN:</strong> <code>{company.gstin || 'N/A'}</code></div>
          <div><strong>Contact Person:</strong> {company.contactPerson || 'N/A'}</div>
          <div><strong>HR Email:</strong> {company.email || 'N/A'}</div>
          <div><strong>Phone:</strong> {company.phone || 'N/A'}</div>
          <div><strong>Registered On:</strong> {company.createdAt ? new Date(company.createdAt).toLocaleString() : 'N/A'}</div>
          {typeof company.numberOfDrives === 'number' && (
            <div><strong>Total Drives:</strong> {company.numberOfDrives}</div>
          )}
          <div style={{ gridColumn: '1 / -1' }}>
            <strong>Website:</strong>{' '}
            {company.website ? (
              <a href={company.website} target="_blank" rel="noopener noreferrer" style={{ color: 'var(--gv-portal-cyan-dark)' }}>
                {company.website} ↗
              </a>
            ) : 'N/A'}
          </div>
          <div style={{ gridColumn: '1 / -1' }}>
            <strong>Registered Address:</strong> {company.address || 'N/A'}
          </div>
        </div>

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', borderTop: '1px solid var(--gv-border)', paddingTop: '16px', flexWrap: 'wrap' }}>
          <Button variant="outline" onClick={onClose}>
            Close
          </Button>
          {onReject && (
            <Button
              variant="outline"
              style={{ borderColor: '#D32F2F', color: '#D32F2F' }}
              onClick={() => onReject(company)}
              disabled={actionLoading}
            >
              Reject ✕
            </Button>
          )}
          {onApprove && (
            <Button
              variant="sage"
              onClick={() => onApprove(company)}
              disabled={actionLoading}
            >
              Approve ✓
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
