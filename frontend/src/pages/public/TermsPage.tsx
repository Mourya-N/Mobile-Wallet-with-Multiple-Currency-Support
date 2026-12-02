import React from 'react';
import { BRAND } from '../../config/brand';

export const TermsPage: React.FC = () => (
  <div className="mx-auto max-w-3xl px-4 py-16 sm:px-6 lg:px-8 space-y-6">
    <h1 className="text-3xl font-bold text-slate-900 dark:text-white">Terms & Conditions</h1>
    <p className="text-sm text-slate-500">Effective Date: January 1, {BRAND.copyrightYear}</p>
    <p className="text-slate-700 dark:text-slate-300 leading-relaxed">
      By creating an account with {BRAND.name}, you agree to abide by applicable transaction limits, single-user ownership rules, and acceptable use policies. All posted ledger transactions are immutable; eligible corrections or failed withdrawals are handled through compensating reversal entries.
    </p>
  </div>
);
