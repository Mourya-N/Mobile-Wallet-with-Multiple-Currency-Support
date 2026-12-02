import React from 'react';
import { Link, Outlet } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import { BRAND } from '../config/brand';
import { useAuth } from '../app/AuthContext';

export const PublicLayout: React.FC = () => {
  const { user } = useAuth();

  return (
    <div className="flex min-h-screen flex-col bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100">
      <header className="sticky top-0 z-30 border-b border-slate-200/80 bg-white/90 backdrop-blur-md dark:border-slate-800 dark:bg-slate-950/90">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
          <Link to="/" className="flex items-center gap-2.5 font-bold tracking-tight text-slate-900 dark:text-white">
            <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-600 text-white shadow-sm">
              <ShieldCheck className="h-5 w-5" />
            </span>
            <span className="text-lg">{BRAND.name}</span>
          </Link>

          <nav aria-label="Primary navigation" className="hidden items-center gap-7 text-sm font-medium text-slate-600 md:flex dark:text-slate-300">
            <Link to="/features" className="hover:text-brand-600">Features</Link>
            <Link to="/pricing" className="hover:text-brand-600">Pricing & Fees</Link>
            <Link to="/privacy" className="hover:text-brand-600">Security & Privacy</Link>
          </nav>

          <div className="flex items-center gap-3">
            {user ? (
              <Link
                to="/app/dashboard"
                className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-brand-700"
              >
                Open Wallet
              </Link>
            ) : (
              <>
                <Link
                  to="/login"
                  className="rounded-lg px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800"
                >
                  Log in
                </Link>
                <Link
                  to="/register"
                  className="rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-brand-700"
                >
                  Get Started
                </Link>
              </>
            )}
          </div>
        </div>
      </header>

      <main className="flex-1">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 bg-white py-10 dark:border-slate-800 dark:bg-slate-950">
        <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-4 px-4 text-sm text-slate-500 sm:flex-row sm:px-6 lg:px-8">
          <div className="flex items-center gap-2 font-semibold text-slate-800 dark:text-slate-200">
            <ShieldCheck className="h-4 w-4 text-brand-600" />
            <span>{BRAND.name}</span>
            <span className="font-normal text-slate-400">· {BRAND.tagline}</span>
          </div>
          <div className="flex flex-wrap gap-6">
            <Link to="/features" className="hover:text-slate-900 dark:hover:text-white">Features</Link>
            <Link to="/pricing" className="hover:text-slate-900 dark:hover:text-white">Fees</Link>
            <Link to="/privacy" className="hover:text-slate-900 dark:hover:text-white">Privacy Policy</Link>
            <Link to="/terms" className="hover:text-slate-900 dark:hover:text-white">Terms of Service</Link>
          </div>
          <p>© {BRAND.copyrightYear} {BRAND.name}. All rights reserved.</p>
        </div>
      </footer>
    </div>
  );
};
