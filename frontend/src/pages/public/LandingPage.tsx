import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, Globe2, Lock, RefreshCw, ShieldCheck, Zap, CheckCircle2 } from 'lucide-react';
import { BRAND } from '../../config/brand';

export const LandingPage: React.FC = () => (
  <div>
    {/* Hero */}
    <section className="relative overflow-hidden border-b border-slate-200 bg-white py-20 sm:py-28 dark:border-slate-800 dark:bg-slate-950">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="grid items-center gap-12 lg:grid-cols-2">
          <div>
            <div className="inline-flex items-center gap-2 rounded-full border border-brand-200 bg-brand-50 px-3.5 py-1 text-xs font-semibold text-brand-700 dark:border-brand-900 dark:bg-brand-950/60 dark:text-brand-300">
              <ShieldCheck className="h-3.5 w-3.5" />
              Double-Entry Ledger Architecture
            </div>
            <h1 className="mt-5 text-4xl font-bold tracking-tight text-slate-900 sm:text-5xl dark:text-white">
              Global multi-currency money, engineered for precision.
            </h1>
            <p className="mt-5 max-w-xl text-lg leading-relaxed text-slate-600 dark:text-slate-300">
              Hold USD, EUR, GBP, INR, and JPY in one unified digital wallet. Send instant transfers, convert currencies with transparent quotes, and track every cent on an immutable double-entry ledger.
            </p>
            <div className="mt-8 flex flex-wrap gap-4">
              <Link
                to="/register"
                className="inline-flex items-center gap-2 rounded-xl bg-brand-600 px-6 py-3.5 text-sm font-semibold text-white shadow-sm hover:bg-brand-700"
              >
                Create Free Account <ArrowRight className="h-4 w-4" />
              </Link>
              <Link
                to="/features"
                className="inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-6 py-3.5 text-sm font-semibold text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
              >
                Explore Platform
              </Link>
            </div>
            <div className="mt-8 flex flex-wrap items-center gap-6 text-xs font-medium text-slate-500">
              <span className="flex items-center gap-1.5"><CheckCircle2 className="h-4 w-4 text-emerald-600" /> TOTP 2FA Protection</span>
              <span className="flex items-center gap-1.5"><CheckCircle2 className="h-4 w-4 text-emerald-600" /> Idempotent Transfers</span>
              <span className="flex items-center gap-1.5"><CheckCircle2 className="h-4 w-4 text-emerald-600" /> 5 Major Currencies</span>
            </div>
          </div>

          {/* Restrained FinTech Preview Card */}
          <div className="rounded-2xl border border-slate-200 bg-slate-50/70 p-6 shadow-sm dark:border-slate-800 dark:bg-slate-900">
            <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs dark:border-slate-800 dark:bg-slate-950">
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-xs font-medium uppercase tracking-wider text-slate-500">Total Portfolio</p>
                  <p className="mt-1 text-3xl font-bold tabular-nums text-slate-900 dark:text-white">$24,850.00</p>
                </div>
                <span className="rounded-lg bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300">
                  Ledger Verified
                </span>
              </div>
              <div className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-3">
                {[
                  { c: 'USD', sym: '$', val: '12,400.00', label: 'US Dollar' },
                  { c: 'EUR', sym: '€', val: '6,250.00', label: 'Euro' },
                  { c: 'GBP', sym: '£', val: '3,100.00', label: 'Pound' },
                  { c: 'INR', sym: '₹', val: '145,000.00', label: 'Rupee' },
                  { c: 'JPY', sym: '¥', val: '280,000', label: 'Yen' },
                ].map((w) => (
                  <div key={w.c} className="rounded-lg border border-slate-200/80 bg-slate-50 p-3 dark:border-slate-800 dark:bg-slate-900">
                    <p className="text-xs font-semibold text-slate-500">{w.c}</p>
                    <p className="mt-1 text-sm font-bold tabular-nums text-slate-900 dark:text-white">{w.sym}{w.val}</p>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    {/* Pillars */}
    <section className="py-20">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="max-w-2xl">
          <h2 className="text-2xl font-bold text-slate-900 sm:text-3xl dark:text-white">
            Built with institutional-grade financial controls
          </h2>
          <p className="mt-3 text-slate-600 dark:text-slate-400">
            Every operation in {BRAND.name} is backed by ACID database transactions, pessimistic row locking, and balanced double-entry journal postings.
          </p>
        </div>

        <div className="mt-12 grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
          {[
            { icon: Lock, title: 'Double-Entry Ledger', desc: 'Balances are never arbitrary numbers—every cent is derived from immutable debits and credits.' },
            { icon: Globe2, title: '5 Global Currencies', desc: 'Hold, send, and convert across USD, EUR, GBP, INR, and JPY with currency-specific precision.' },
            { icon: RefreshCw, title: 'Locked FX Quotes', desc: 'Preview exact fees and rates with time-bound conversion quotes before committing funds.' },
            { icon: Zap, title: 'Idempotent APIs', desc: 'Safe retries with idempotency keys ensure network hiccups never duplicate a payment.' },
          ].map((item) => {
            const Icon = item.icon;
            return (
              <div key={item.title} className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs dark:border-slate-800 dark:bg-slate-900">
                <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-950/60 dark:text-brand-400">
                  <Icon className="h-5 w-5" />
                </div>
                <h3 className="mt-4 text-base font-semibold text-slate-900 dark:text-white">{item.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-400">{item.desc}</p>
              </div>
            );
          })}
        </div>
      </div>
    </section>
  </div>
);
