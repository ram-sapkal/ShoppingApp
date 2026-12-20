import { useState, FormEvent } from 'react';
import { Lock, ShieldCheck, ScanBarcode, Eye, EyeOff, ArrowRight } from 'lucide-react';
import { catalogApi } from '../services/catalogApi';
import type { UserProfile } from '../types/api';

interface AuthScreenProps {
  onAuthenticated: (user: UserProfile) => void;
  configError: string | null;
}

export function AuthScreen({ onAuthenticated, configError }: AuthScreenProps) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPwd, setShowPwd] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const user =
        mode === 'register'
          ? await catalogApi.registerClient(fullName, email, password)
          : await catalogApi.login(email, password);
      onAuthenticated(user);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="auth-layout">
      <div className="auth-hero">
        <div className="auth-hero-brand">
          <div className="logo-mark">
            <ScanBarcode size={22} />
          </div>
          <span>Barcode Shop</span>
        </div>
        <div className="auth-hero-content">
          <span className="eyebrow-pill">
            <ShieldCheck size={14} /> End-to-End AES-256-GCM Protected
          </span>
          <h1>Discover curated brands, live sales, and instant barcode lookup.</h1>
          <p>
            Browse real-time pricing with automatic best-discount calculation across brand-wide sales
            and exclusive product deals.
          </p>
          <div className="hero-stats">
            <div>
              <strong>AES-256</strong>
              <span>Encrypted Payloads</span>
            </div>
            <div>
              <strong>Live</strong>
              <span>Brand Sales</span>
            </div>
            <div>
              <strong>Instant</strong>
              <span>Barcode Search</span>
            </div>
          </div>
        </div>
      </div>

      <div className="auth-panel">
        <div className="auth-card">
          <div className="auth-tabs" role="tablist">
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'login'}
              className={mode === 'login' ? 'active' : ''}
              onClick={() => {
                setMode('login');
                setError(null);
              }}
            >
              Sign In
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === 'register'}
              className={mode === 'register' ? 'active' : ''}
              onClick={() => {
                setMode('register');
                setError(null);
              }}
            >
              Create Account
            </button>
          </div>

          <h2>{mode === 'login' ? 'Welcome back' : 'Join Barcode Shop'}</h2>
          <p className="auth-sub">
            {mode === 'login'
              ? 'Sign in with your client or admin account to browse the storefront.'
              : 'Register a free Client Viewer account (12+ char password required).'}
          </p>

          {configError && <div className="alert-error">{configError}</div>}
          {error && <div className="alert-error">{error}</div>}

          <form onSubmit={handleSubmit} className="auth-form">
            {mode === 'register' && (
              <label>
                <span>Full Name</span>
                <input
                  type="text"
                  required
                  minLength={2}
                  placeholder="Aarav Sharma"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                />
              </label>
            )}

            <label>
              <span>Email Address</span>
              <input
                type="email"
                required
                placeholder="you@example.com"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                autoComplete="email"
              />
            </label>

            <label>
              <span>Password</span>
              <div className="password-field">
                <input
                  type={showPwd ? 'text' : 'password'}
                  required
                  minLength={mode === 'register' ? 12 : 1}
                  placeholder={mode === 'register' ? 'Minimum 12 characters' : 'Enter password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
                />
                <button
                  type="button"
                  className="icon-btn"
                  aria-label={showPwd ? 'Hide password' : 'Show password'}
                  onClick={() => setShowPwd((v) => !v)}
                >
                  {showPwd ? <EyeOff size={18} /> : <Eye size={18} />}
                </button>
              </div>
            </label>

            <button type="submit" className="btn-primary btn-full" disabled={loading || Boolean(configError)}>
              {loading ? (
                'Encrypting & Signing In...'
              ) : (
                <>
                  {mode === 'login' ? 'Sign In to Store' : 'Create Viewer Account'}
                  <ArrowRight size={17} />
                </>
              )}
            </button>
          </form>

          <div className="auth-footer-note">
            <Lock size={13} />
            <span>Every request and response is authenticated with AES-256-GCM.</span>
          </div>
        </div>
      </div>
    </div>
  );
}
