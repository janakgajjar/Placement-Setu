import { useState, useEffect, useCallback } from 'react';
import DashboardLayout from '../../components/layout/DashboardLayout';
import Card from '../../components/ui/Card';
import StatCard from '../../components/ui/StatCard';
import Badge from '../../components/ui/Badge';
import api from '../../lib/api';

const PALETTE = {
  placed: '#2E7D32',
  shortlisted: '#17A2B8',
  applied: '#F5B041',
  notPlaced: '#8A7F78',
  brown: '#563828',
  sage: '#7D8A58',
  taupe: '#7D6E60',
  cyan: '#17A2B8',
  gold: '#F5B041',
};

const DEMO_ANALYTICS = {
  registeredStudents: 420,
  eligibleStudents: 365,
  placedStudents: 278,
  notPlacedStudents: 142,
  placementPercentage: 76.2,
  totalCompanies: 34,
  activeDrives: 9,
  averagePackage: 5.85,
  placementStatusDistribution: [
    { label: 'Placed', count: 278 },
    { label: 'Shortlisted / Interview', count: 54 },
    { label: 'Applied / Under Review', count: 48 },
    { label: 'Not Placed', count: 40 },
  ],
  courseWisePlacement: [
    { course: 'MCA', registered: 120, eligible: 108, placed: 92, placementRate: 76.7 },
    { course: 'BCA', registered: 110, eligible: 94, placed: 71, placementRate: 64.5 },
    { course: 'M.Sc (CS)', registered: 75, eligible: 68, placed: 54, placementRate: 72.0 },
    { course: 'MBA', registered: 65, eligible: 55, placed: 41, placementRate: 63.1 },
    { course: 'B.Sc (IT)', registered: 50, eligible: 40, placed: 20, placementRate: 40.0 },
  ],
  academicYearTrend: [
    { academicYear: '2023', registered: 340, placed: 215, placementRate: 63.2 },
    { academicYear: '2024', registered: 380, placed: 252, placementRate: 66.3 },
    { academicYear: '2025', registered: 405, placed: 271, placementRate: 66.9 },
    { academicYear: '2026', registered: 420, placed: 278, placementRate: 66.2 },
  ],
  monthlyApplicationsTrend: [
    { month: '2025-11', applications: 145, selected: 22 },
    { month: '2025-12', applications: 210, selected: 38 },
    { month: '2026-01', applications: 295, selected: 56 },
    { month: '2026-02', applications: 340, selected: 71 },
    { month: '2026-03', applications: 280, selected: 54 },
    { month: '2026-04', applications: 190, selected: 37 },
  ],
  companyWiseRecruitment: [
    { companyId: 'demo-1', companyName: 'TCS Digital', drivesCount: 3, applicationsCount: 165, selectedCount: 48, avgCtc: 7.0 },
    { companyId: 'demo-2', companyName: 'Infosys', drivesCount: 2, applicationsCount: 148, selectedCount: 42, avgCtc: 5.5 },
    { companyId: 'demo-3', companyName: 'Wipro Technologies', drivesCount: 2, applicationsCount: 120, selectedCount: 34, avgCtc: 4.8 },
    { companyId: 'demo-4', companyName: 'eInfochips (Arrow)', drivesCount: 2, applicationsCount: 95, selectedCount: 29, avgCtc: 6.2 },
    { companyId: 'demo-5', companyName: 'TatvaSoft', drivesCount: 2, applicationsCount: 84, selectedCount: 25, avgCtc: 5.2 },
    { companyId: 'demo-6', companyName: 'Crest Data', drivesCount: 1, applicationsCount: 72, selectedCount: 21, avgCtc: 6.8 },
  ],
  filterOptions: {
    academicYears: [2026, 2025, 2024, 2023],
    courses: ['MCA', 'BCA', 'M.Sc (CS)', 'MBA', 'B.Sc (IT)'],
    companies: [
      { id: 'demo-1', name: 'TCS Digital' },
      { id: 'demo-2', name: 'Infosys' },
      { id: 'demo-3', name: 'Wipro Technologies' },
      { id: 'demo-4', name: 'eInfochips (Arrow)' },
    ],
  },
  demoData: true,
  dataSource: 'DEMO_DATA',
};

function DonutChart({ items }) {
  const total = items.reduce((sum, item) => sum + (item.count || 0), 0);
  const colors = [PALETTE.placed, PALETTE.shortlisted, PALETTE.applied, PALETTE.notPlaced];

  if (total === 0) {
    return <EmptyChartState message="No student status records match the selected filters." />;
  }

  const radius = 64;
  const circumference = 2 * Math.PI * radius;
  let cumulativePercent = 0;

  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'center', gap: '24px', padding: '8px 0' }}>
      <div style={{ position: 'relative', width: '180px', height: '180px', flexShrink: 0 }}>
        <svg viewBox="0 0 180 180" width="180" height="180" role="img" aria-label="Placement Status Distribution">
          {items.map((item, idx) => {
            const pct = item.count / total;
            const dashLength = pct * circumference;
            const dashOffset = -cumulativePercent * circumference;
            cumulativePercent += pct;
            if (item.count === 0) return null;
            return (
              <circle
                key={item.label}
                cx="90"
                cy="90"
                r={radius}
                fill="transparent"
                stroke={colors[idx % colors.length]}
                strokeWidth="26"
                strokeDasharray={`${dashLength} ${circumference}`}
                strokeDashoffset={dashOffset}
                transform="rotate(-90 90 90)"
              >
                <title>{`${item.label}: ${item.count} (${Math.round(pct * 100)}%)`}</title>
              </circle>
            );
          })}
          <text x="90" y="86" textAnchor="middle" fontSize="22" fontWeight="700" fill="#563828">
            {total}
          </text>
          <text x="90" y="106" textAnchor="middle" fontSize="11" fill="#5A524D">
            Students
          </text>
        </svg>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', minWidth: '190px', flex: 1 }}>
        {items.map((item, idx) => {
          const pct = total > 0 ? ((item.count / total) * 100).toFixed(1) : '0.0';
          return (
            <div key={item.label} style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '10px', fontSize: '0.88rem' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <span style={{ width: '12px', height: '12px', borderRadius: '3px', backgroundColor: colors[idx % colors.length], display: 'inline-block' }} />
                <span style={{ color: 'var(--gv-text-main)', fontWeight: 500 }}>{item.label}</span>
              </div>
              <span style={{ fontWeight: 700, color: 'var(--gv-primary-brown)' }}>
                {item.count} <span style={{ fontWeight: 400, color: 'var(--gv-text-subtle)', fontSize: '0.78rem' }}>({pct}%)</span>
              </span>
            </div>
          );
        })}
      </div>
    </div>
  );
}

function GroupedBarChart({ data, labelKey, primaryKey, secondaryKey, primaryLabel, secondaryLabel, primaryColor, secondaryColor }) {
  if (!data || data.length === 0) {
    return <EmptyChartState message="No records available for the selected filters." />;
  }

  const maxVal = Math.max(1, ...data.map((d) => Math.max(d[primaryKey] || 0, d[secondaryKey] || 0)));
  const svgWidth = Math.max(460, data.length * 84);
  const svgHeight = 230;
  const padLeft = 40;
  const padBottom = 42;
  const padTop = 20;
  const plotHeight = svgHeight - padBottom - padTop;
  const plotWidth = svgWidth - padLeft - 20;
  const groupWidth = plotWidth / data.length;
  const barWidth = Math.min(24, Math.max(12, groupWidth * 0.28));

  return (
    <div>
      <div style={{ display: 'flex', gap: '16px', marginBottom: '10px', fontSize: '0.8rem', flexWrap: 'wrap' }}>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '12px', height: '12px', borderRadius: '2px', backgroundColor: primaryColor }} />
          {primaryLabel}
        </span>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '12px', height: '12px', borderRadius: '2px', backgroundColor: secondaryColor }} />
          {secondaryLabel}
        </span>
      </div>

      <div style={{ overflowX: 'auto' }}>
        <svg viewBox={`0 0 ${svgWidth} ${svgHeight}`} style={{ width: '100%', minWidth: '380px', height: 'auto' }}>
          {[0, 0.25, 0.5, 0.75, 1].map((step) => {
            const y = padTop + plotHeight * (1 - step);
            const val = Math.round(maxVal * step);
            return (
              <g key={step}>
                <line x1={padLeft} y1={y} x2={svgWidth - 10} y2={y} stroke="#E5DCD3" strokeDasharray="3 3" />
                <text x={padLeft - 6} y={y + 4} textAnchor="end" fontSize="10" fill="#8A7F78">
                  {val}
                </text>
              </g>
            );
          })}

          {data.map((d, idx) => {
            const cx = padLeft + idx * groupWidth + groupWidth / 2;
            const h1 = ((d[primaryKey] || 0) / maxVal) * plotHeight;
            const h2 = ((d[secondaryKey] || 0) / maxVal) * plotHeight;
            const label = String(d[labelKey] || '');
            const shortLabel = label.length > 12 ? `${label.slice(0, 11)}…` : label;

            return (
              <g key={label + idx}>
                <rect
                  x={cx - barWidth - 2}
                  y={padTop + plotHeight - h1}
                  width={barWidth}
                  height={Math.max(2, h1)}
                  rx="3"
                  fill={primaryColor}
                >
                  <title>{`${label} — ${primaryLabel}: ${d[primaryKey]}`}</title>
                </rect>
                <rect
                  x={cx + 2}
                  y={padTop + plotHeight - h2}
                  width={barWidth}
                  height={Math.max(2, h2)}
                  rx="3"
                  fill={secondaryColor}
                >
                  <title>{`${label} — ${secondaryLabel}: ${d[secondaryKey]}`}</title>
                </rect>
                <text x={cx} y={svgHeight - 18} textAnchor="middle" fontSize="11" fill="#5A524D" fontWeight="600">
                  {shortLabel}
                </text>
                {d.placementRate !== undefined && (
                  <text x={cx} y={svgHeight - 5} textAnchor="middle" fontSize="10" fill="#2E7D32" fontWeight="600">
                    {d.placementRate}%
                  </text>
                )}
              </g>
            );
          })}
        </svg>
      </div>
    </div>
  );
}

function LineTrendChart({ data }) {
  if (!data || data.length === 0) {
    return <EmptyChartState message="No monthly application records found." />;
  }

  const maxVal = Math.max(1, ...data.map((d) => Math.max(d.applications || 0, d.selected || 0)));
  const svgWidth = Math.max(460, data.length * 76);
  const svgHeight = 220;
  const padLeft = 42;
  const padRight = 24;
  const padTop = 20;
  const padBottom = 38;
  const plotW = svgWidth - padLeft - padRight;
  const plotH = svgHeight - padTop - padBottom;

  const getX = (idx) => (data.length === 1 ? padLeft + plotW / 2 : padLeft + (idx / (data.length - 1)) * plotW);
  const getY = (val) => padTop + plotH - (val / maxVal) * plotH;

  const appPoints = data.map((d, i) => `${getX(i)},${getY(d.applications || 0)}`).join(' ');
  const selPoints = data.map((d, i) => `${getX(i)},${getY(d.selected || 0)}`).join(' ');
  const areaPoints = `${getX(0)},${padTop + plotH} ${appPoints} ${getX(data.length - 1)},${padTop + plotH}`;

  return (
    <div>
      <div style={{ display: 'flex', gap: '16px', marginBottom: '10px', fontSize: '0.8rem', flexWrap: 'wrap' }}>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '14px', height: '3px', backgroundColor: PALETTE.cyan }} />
          Applications
        </span>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '14px', height: '3px', backgroundColor: PALETTE.placed }} />
          Selected
        </span>
      </div>

      <div style={{ overflowX: 'auto' }}>
        <svg viewBox={`0 0 ${svgWidth} ${svgHeight}`} style={{ width: '100%', minWidth: '380px', height: 'auto' }}>
          {[0, 0.25, 0.5, 0.75, 1].map((step) => {
            const y = padTop + plotH * (1 - step);
            return (
              <g key={step}>
                <line x1={padLeft} y1={y} x2={svgWidth - padRight} y2={y} stroke="#E5DCD3" strokeDasharray="3 3" />
                <text x={padLeft - 6} y={y + 4} textAnchor="end" fontSize="10" fill="#8A7F78">
                  {Math.round(maxVal * step)}
                </text>
              </g>
            );
          })}

          {data.length > 1 && <polygon points={areaPoints} fill="rgba(23, 162, 184, 0.12)" />}
          {data.length > 1 && <polyline fill="none" stroke={PALETTE.cyan} strokeWidth="2.5" points={appPoints} />}
          {data.length > 1 && <polyline fill="none" stroke={PALETTE.placed} strokeWidth="2.5" points={selPoints} />}

          {data.map((d, i) => {
            const x = getX(i);
            const yApp = getY(d.applications || 0);
            const ySel = getY(d.selected || 0);
            return (
              <g key={d.month}>
                <circle cx={x} cy={yApp} r="4.5" fill={PALETTE.cyan} stroke="#fff" strokeWidth="1.5">
                  <title>{`${d.month}: ${d.applications} Applications`}</title>
                </circle>
                <circle cx={x} cy={ySel} r="4.5" fill={PALETTE.placed} stroke="#fff" strokeWidth="1.5">
                  <title>{`${d.month}: ${d.selected} Selected`}</title>
                </circle>
                <text x={x} y={svgHeight - 12} textAnchor="middle" fontSize="10.5" fill="#5A524D" fontWeight="600">
                  {d.month}
                </text>
              </g>
            );
          })}
        </svg>
      </div>
    </div>
  );
}

function HorizontalCompanyChart({ data }) {
  if (!data || data.length === 0) {
    return <EmptyChartState message="No company recruitment records match the selected filters." />;
  }

  const maxApps = Math.max(1, ...data.map((c) => c.applicationsCount || 0));

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
      {data.map((item) => {
        const appWidth = ((item.applicationsCount || 0) / maxApps) * 100;
        const selWidth = ((item.selectedCount || 0) / maxApps) * 100;
        return (
          <div key={item.companyId || item.companyName} style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.85rem', gap: '8px', flexWrap: 'wrap' }}>
              <strong style={{ color: 'var(--gv-primary-brown)' }}>{item.companyName}</strong>
              <span style={{ color: 'var(--gv-text-muted)', fontSize: '0.8rem' }}>
                {item.selectedCount} selected / {item.applicationsCount} apps
                {item.avgCtc > 0 ? ` · ₹${item.avgCtc} LPA` : ''}
              </span>
            </div>
            <div style={{ position: 'relative', height: '14px', backgroundColor: '#EFE8DD', borderRadius: '999px', overflow: 'hidden' }}>
              <div
                style={{ width: `${Math.max(appWidth, item.applicationsCount > 0 ? 4 : 0)}%`, height: '100%', backgroundColor: '#9B9F73', borderRadius: '999px' }}
                title={`Applications: ${item.applicationsCount}`}
              />
              <div
                style={{ position: 'absolute', top: 0, left: 0, width: `${Math.max(selWidth, item.selectedCount > 0 ? 4 : 0)}%`, height: '100%', backgroundColor: PALETTE.brown, borderRadius: '999px' }}
                title={`Selected: ${item.selectedCount}`}
              />
            </div>
          </div>
        );
      })}
      <div style={{ display: 'flex', gap: '16px', marginTop: '4px', fontSize: '0.78rem', color: 'var(--gv-text-muted)' }}>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '10px', height: '10px', borderRadius: '2px', backgroundColor: PALETTE.brown }} />
          Selected Candidates
        </span>
        <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
          <span style={{ width: '10px', height: '10px', borderRadius: '2px', backgroundColor: '#9B9F73' }} />
          Total Applications
        </span>
      </div>
    </div>
  );
}

function EmptyChartState({ message }) {
  return (
    <div style={{ padding: '32px 16px', textAlign: 'center', color: 'var(--gv-text-subtle)', fontSize: '0.9rem' }}>
      {message}
    </div>
  );
}

function downloadDemoCsvWorkbook(data) {
  const lines = [
    ['PLACEMENT SETU - ACADEMIC ANALYTICS [DEMO DATA - NOT ACTUAL DATABASE RECORDS]'],
    [],
    ['EXECUTIVE SUMMARY (DEMO DATA)'],
    ['Metric', 'Value'],
    ['Registered Students', data.registeredStudents],
    ['Eligible Students', data.eligibleStudents],
    ['Placed Students', data.placedStudents],
    ['Not Placed Students', data.notPlacedStudents],
    ['Placement Percentage (%)', data.placementPercentage],
    ['Total Companies', data.totalCompanies],
    ['Active Placement Drives', data.activeDrives],
    ['Average Package (LPA)', data.averagePackage],
    [],
    ['COURSE ANALYTICS (DEMO DATA)'],
    ['Course', 'Registered', 'Eligible', 'Placed', 'Placement Rate (%)'],
    ...data.courseWisePlacement.map((c) => [c.course, c.registered, c.eligible, c.placed, c.placementRate]),
    [],
    ['COMPANY ANALYTICS (DEMO DATA)'],
    ['Company', 'Drives', 'Applications', 'Selected', 'Avg CTC (LPA)'],
    ...data.companyWiseRecruitment.map((c) => [c.companyName, c.drivesCount, c.applicationsCount, c.selectedCount, c.avgCtc]),
    [],
    ['ACADEMIC YEAR TRENDS (DEMO DATA)'],
    ['Academic Year', 'Registered', 'Placed', 'Placement Rate (%)'],
    ...data.academicYearTrend.map((y) => [y.academicYear, y.registered, y.placed, y.placementRate]),
  ];
  const csv = lines.map((row) => row.map((cell) => `"${String(cell).replace(/"/g, '""')}"`).join(',')).join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'PlacementSetu_Academic_Analytics_DEMO_DATA.csv';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}

export default function OfficerAnalytics() {
  const [analytics, setAnalytics] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [exporting, setExporting] = useState(false);
  const [useDemoMode, setUseDemoMode] = useState(false);

  const [filters, setFilters] = useState({
    academicYear: '',
    course: '',
    companyId: '',
  });

  const buildQueryParams = useCallback((f) => {
    const params = new URLSearchParams();
    if (f.academicYear) params.set('academicYear', f.academicYear);
    if (f.course) params.set('course', f.course);
    if (f.companyId) params.set('companyId', f.companyId);
    const str = params.toString();
    return str ? `?${str}` : '';
  }, []);

  const loadAnalytics = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const res = await api.officer.getAnalytics(buildQueryParams(filters));
      if (res?.data) {
        setAnalytics(res.data);
      }
    } catch (err) {
      setError(err.message || 'Failed to load academic analytics from server.');
    } finally {
      setLoading(false);
    }
  }, [filters, buildQueryParams]);

  useEffect(() => {
    if (!useDemoMode) {
      loadAnalytics();
    }
  }, [loadAnalytics, useDemoMode]);

  const handleExportExcel = async () => {
    if (useDemoMode) {
      downloadDemoCsvWorkbook(DEMO_ANALYTICS);
      return;
    }

    try {
      setExporting(true);
      const blob = await api.officer.exportAnalyticsExcel(buildQueryParams(filters));
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = 'PlacementSetu_Academic_Analytics.xlsx';
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message || 'Unable to export Excel workbook.');
    } finally {
      setExporting(false);
    }
  };

  const activeData = useDemoMode ? DEMO_ANALYTICS : analytics;
  const filterOptions = activeData?.filterOptions || { academicYears: [], courses: [], companies: [] };
  const isEmptyLiveDb = !useDemoMode && !loading && analytics && analytics.registeredStudents === 0 && analytics.totalCompanies === 0;

  return (
    <DashboardLayout
      title="Academic &amp; Placement Analytics"
      breadcrumbs={[{ label: 'Officer Desk', to: '/officer/dashboard' }, { label: 'Academic Analytics' }]}
    >
      {/* Top Action & Data Source Banner */}
      <div
        style={{
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '12px',
          marginBottom: '20px',
          padding: '14px 18px',
          backgroundColor: useDemoMode ? '#FFF3E0' : '#FFFFFF',
          border: `1px solid ${useDemoMode ? '#ED6C02' : 'var(--gv-border)'}`,
          borderRadius: '10px',
          boxShadow: 'var(--shadow-sm)',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <Badge variant={useDemoMode ? 'warning' : 'success'}>
            {useDemoMode ? 'DEMO DATA' : 'LIVE DATABASE'}
          </Badge>
          <span style={{ fontSize: '0.88rem', color: 'var(--gv-text-muted)' }}>
            {useDemoMode
              ? 'Showing labelled Demo Data for presentation. Switch back to Live Database for actual records.'
              : 'Displaying real-time institutional records from PlacementSetu database.'}
          </span>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="gv-btn gv-btn--outline gv-btn--sm"
            onClick={() => setUseDemoMode((prev) => !prev)}
          >
            {useDemoMode ? 'Switch to Live Database' : 'Preview Demo Data'}
          </button>

          <button
            type="button"
            className="gv-btn gv-btn--sage gv-btn--sm"
            onClick={handleExportExcel}
            disabled={exporting || (!useDemoMode && loading)}
          >
            {exporting ? 'Exporting...' : useDemoMode ? 'Export Demo Report' : 'Export Excel (.xlsx)'}
          </button>
        </div>
      </div>

      {error && !useDemoMode && (
        <div
          style={{
            marginBottom: '20px',
            padding: '14px 18px',
            borderRadius: '8px',
            backgroundColor: 'var(--gv-status-error-bg)',
            color: 'var(--gv-status-error)',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: '12px',
          }}
        >
          <span>{error}</span>
          <button type="button" className="gv-btn gv-btn--sm gv-btn--outline" onClick={() => setUseDemoMode(true)}>
            Load Demo Data Instead
          </button>
        </div>
      )}

      {isEmptyLiveDb && (
        <div
          style={{
            marginBottom: '20px',
            padding: '14px 18px',
            borderRadius: '8px',
            backgroundColor: 'var(--gv-status-info-bg)',
            color: 'var(--gv-status-info)',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: '12px',
          }}
        >
          <span>The live database currently has 0 student/company records. You can preview the dashboard with clearly labelled Demo Data.</span>
          <button type="button" className="gv-btn gv-btn--sm gv-btn--primary" onClick={() => setUseDemoMode(true)}>
            Show Demo Data
          </button>
        </div>
      )}

      {/* Filters Card */}
      <Card title="Analytics Filters" className="gv-mb-20" badge={useDemoMode ? <Badge variant="warning">Demo Mode</Badge> : null}>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '14px', alignItems: 'end' }}>
          <div>
            <label htmlFor="filter-year" style={{ display: 'block', fontSize: '0.8rem', fontWeight: 600, color: 'var(--gv-text-muted)', marginBottom: '6px' }}>
              Academic Year
            </label>
            <select
              id="filter-year"
              className="gv-input"
              value={filters.academicYear}
              onChange={(e) => setFilters((f) => ({ ...f, academicYear: e.target.value }))}
              disabled={useDemoMode}
              style={{ width: '100%', padding: '8px 10px', borderRadius: '6px', border: '1px solid var(--gv-border-strong)', backgroundColor: '#fff' }}
            >
              <option value="">All Academic Years</option>
              {filterOptions.academicYears.map((yr) => (
                <option key={yr} value={yr}>{yr}</option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="filter-course" style={{ display: 'block', fontSize: '0.8rem', fontWeight: 600, color: 'var(--gv-text-muted)', marginBottom: '6px' }}>
              Course / Program
            </label>
            <select
              id="filter-course"
              className="gv-input"
              value={filters.course}
              onChange={(e) => setFilters((f) => ({ ...f, course: e.target.value }))}
              disabled={useDemoMode}
              style={{ width: '100%', padding: '8px 10px', borderRadius: '6px', border: '1px solid var(--gv-border-strong)', backgroundColor: '#fff' }}
            >
              <option value="">All Courses</option>
              {filterOptions.courses.map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="filter-company" style={{ display: 'block', fontSize: '0.8rem', fontWeight: 600, color: 'var(--gv-text-muted)', marginBottom: '6px' }}>
              Company
            </label>
            <select
              id="filter-company"
              className="gv-input"
              value={filters.companyId}
              onChange={(e) => setFilters((f) => ({ ...f, companyId: e.target.value }))}
              disabled={useDemoMode}
              style={{ width: '100%', padding: '8px 10px', borderRadius: '6px', border: '1px solid var(--gv-border-strong)', backgroundColor: '#fff' }}
            >
              <option value="">All Companies</option>
              {filterOptions.companies.map((comp) => (
                <option key={comp.id} value={comp.id}>{comp.name}</option>
              ))}
            </select>
          </div>

          <div>
            <button
              type="button"
              className="gv-btn gv-btn--outline gv-btn--sm"
              style={{ width: '100%', padding: '9px 12px' }}
              onClick={() => setFilters({ academicYear: '', course: '', companyId: '' })}
              disabled={useDemoMode || (!filters.academicYear && !filters.course && !filters.companyId)}
            >
              Reset Filters
            </button>
          </div>
        </div>
      </Card>

      {loading && !useDemoMode && !analytics ? (
        <Card>
          <div style={{ padding: '40px', textAlign: 'center', color: 'var(--gv-text-muted)' }}>
            Loading Academic Analytics...
          </div>
        </Card>
      ) : activeData ? (
        <>
          {/* 8 KPI Metric Cards */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(210px, 1fr))', gap: '18px', margin: '20px 0 24px' }}>
            <StatCard label="Registered Students" value={activeData.registeredStudents} subtext="Total student profiles" color="var(--gv-primary-brown)" />
            <StatCard label="Eligible Students" value={activeData.eligibleStudents} subtext="KYC approved profiles" color="var(--gv-portal-cyan)" />
            <StatCard label="Placed Students" value={activeData.placedStudents} subtext="Selected in campus drives" color="var(--gv-status-success)" />
            <StatCard label="Not Placed Students" value={activeData.notPlacedStudents} subtext="Remaining registered cohort" color="var(--gv-warm-taupe)" />
            <StatCard label="Placement Percentage" value={`${activeData.placementPercentage}%`} subtext="Of eligible / registered cohort" color="var(--gv-sage-green)" />
            <StatCard label="Total Companies" value={activeData.totalCompanies} subtext="Registered corporate partners" color="var(--gv-primary-brown)" />
            <StatCard label="Active Placement Drives" value={activeData.activeDrives} subtext="Currently published drives" color="var(--gv-portal-cyan)" />
            <StatCard label="Average Package" value={`₹${Number(activeData.averagePackage || 0).toFixed(2)} LPA`} subtext="Mean CTC offered" color="var(--gv-portal-gold-dark)" />
          </div>

          {/* Row 1: Donut + Course-wise Bar */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(340px, 1fr))', gap: '20px', marginBottom: '20px' }}>
            <Card title="Placement Status Distribution" watermark>
              <DonutChart items={activeData.placementStatusDistribution || []} />
            </Card>

            <Card title="Course-wise Placement">
              <GroupedBarChart
                data={activeData.courseWisePlacement || []}
                labelKey="course"
                primaryKey="registered"
                secondaryKey="placed"
                primaryLabel="Registered"
                secondaryLabel="Placed"
                primaryColor={PALETTE.taupe}
                secondaryColor={PALETTE.placed}
              />
            </Card>
          </div>

          {/* Row 2: Academic Year Trend + Monthly Applications Trend */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(340px, 1fr))', gap: '20px', marginBottom: '20px' }}>
            <Card title="Academic Year-wise Placement Trend">
              <GroupedBarChart
                data={activeData.academicYearTrend || []}
                labelKey="academicYear"
                primaryKey="registered"
                secondaryKey="placed"
                primaryLabel="Registered"
                secondaryLabel="Placed"
                primaryColor={PALETTE.gold}
                secondaryColor={PALETTE.brown}
              />
            </Card>

            <Card title="Monthly Applications Trend">
              <LineTrendChart data={activeData.monthlyApplicationsTrend || []} />
            </Card>
          </div>

          {/* Row 3: Company-wise Recruitment */}
          <Card title="Company-wise Recruitment (Top Recruiters)">
            <HorizontalCompanyChart data={activeData.companyWiseRecruitment || []} />
          </Card>
        </>
      ) : null}
    </DashboardLayout>
  );
}
