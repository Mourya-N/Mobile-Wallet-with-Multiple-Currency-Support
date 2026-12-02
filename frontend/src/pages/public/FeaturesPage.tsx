import React from 'react';
import { Shield, Repeat, Send, Wallet, FileText, Bell } from 'lucide-react';
import { BRAND } from '../../config/brand';

const features = [
  { icon: Wallet, title: 'Multi-Currency Wallets', desc: 'Separate available and pending balances for USD, EUR, GBP, INR, and JPY, derived directly from the ledger.' },
  { icon: Send, title: 'Instant P2P Transfers', desc: 'Send money to other NOVAPAY users by email or saved beneficiary with instant settlement and receipts.' },
  { icon: Repeat, title: 'Transparent FX Exchange', desc: 'Time-locked quotes with clear conversion fees, Fixer rate integration, and atomic dual-currency posting.' },
  { icon: Shield, title: 'Bank-Grade Security', desc: 'BCrypt hashing, short-lived JWTs, HttpOnly refresh-token rotation with reuse detection, and TOTP 2FA.' },
  { icon: FileText, title: 'Audit & Receipts', desc: 'Filterable transaction history, downloadable receipts, and full administrative ledger reconciliation.' },
  { icon: Bell, title: 'Real-Time Notifications', desc: 'Immediate alerts for deposits, incoming transfers, withdrawal status transitions, and security events.' },
];

export const FeaturesPage: React.FC = () => (
  <div className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8">
    <div className="max-w-2xl">
      <h1 className="text-3xl font-bold text-slate-900 dark:text-white">Everything inside {BRAND.name}</h1>
      <p className="mt-3 text-slate-600 dark:text-slate-400">
        Designed from the ground up for correctness, clarity, and speed across international currencies.
      </p>
    </div>
    <div className="mt-12 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
      {features.map((f) => {
        const Icon = f.icon;
        return (
          <div key={f.title} className="rounded-xl border border-slate-200 bg-white p-6 shadow-xs dark:border-slate-800 dark:bg-slate-900">
            <Icon className="h-6 w-6 text-brand-600" />
            <h2 className="mt-4 text-lg font-semibold text-slate-900 dark:text-white">{f.title}</h2>
            <p className="mt-2 text-sm leading-relaxed text-slate-600 dark:text-slate-400">{f.desc}</p>
          </div>
        );
      })}
    </div>
  </div>
);
