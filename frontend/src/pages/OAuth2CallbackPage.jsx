import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/layout/AuthLayout';
import { useAuth } from '../context/AuthContext';
import { ROUTES, ROLE_DEFAULT_ROUTES } from '../lib/routes';

export default function OAuth2CallbackPage() {
  const { completeOAuth2Login } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState('');
  const processedRef = useRef(false);

  useEffect(() => {
    if (processedRef.current) return;
    processedRef.current = true;

    async function handleOAuth2Redirect() {
      const rawHash = window.location.hash.startsWith('#')
        ? window.location.hash.slice(1)
        : window.location.hash;
      const params = new URLSearchParams(rawHash);
      const accessToken = params.get('accessToken');
      const refreshToken = params.get('refreshToken');

      // Clear tokens from browser address bar immediately
      if (window.location.hash) {
        window.history.replaceState(null, '', window.location.pathname);
      }

      if (!accessToken) {
        setError('Google sign-in did not return an access token. Please try again.');
        return;
      }

      try {
        const user = await completeOAuth2Login({ accessToken, refreshToken });
        const targetRoute = ROLE_DEFAULT_ROUTES[user.role] || ROUTES.STUDENT_DASHBOARD;
        navigate(targetRoute, { replace: true });
      } catch (err) {
        setError(err.message || 'Unable to complete Google sign-in.');
      }
    }

    handleOAuth2Redirect();
  }, [completeOAuth2Login, navigate]);

  return (
    <AuthLayout
      title="Completing Google Sign-In"
      subtitle="Redirecting you to your PlacementSetu portal..."
    >
      {error ? (
        <div style={{ textAlign: 'center', padding: '16px 0' }}>
          <div
            role="alert"
            style={{
              backgroundColor: '#FFEBEE',
              border: '1px solid #EF5350',
              color: '#C62828',
              padding: '12px 14px',
              borderRadius: '4px',
              marginBottom: '18px',
              fontSize: '0.9rem',
            }}
          >
            {error}
          </div>
          <Link to={ROUTES.LOGIN} className="gv-btn gv-btn--primary">
            Back to Sign In
          </Link>
        </div>
      ) : (
        <div style={{ textAlign: 'center', padding: '24px 0', color: 'var(--gv-text-muted)' }}>
          Verifying your PlacementSetu role and loading your dashboard...
        </div>
      )}
    </AuthLayout>
  );
}
