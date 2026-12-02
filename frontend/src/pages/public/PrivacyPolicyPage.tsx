import React from 'react';
import { BRAND } from '../../config/brand';

export const PrivacyPolicyPage: React.FC = () => (
  <div className="mx-auto max-w-3xl px-4 py-16 sm:px-6 lg:px-8 space-y-6">
    <h1 className="text-3xl font-bold text-slate-900 dark:text-white">Privacy Policy</h1>
    <p className="text-sm text-slate-500">Effective Date: January 1, {BRAND.copyrightYear}</p>
    <p className="text-slate-700 dark:text-slate-300 leading-relaxed">
      {BRAND.name} collects only the account, identity, and financial ledger data required to operate your multi-currency digital wallet securely. Passwords are hashed with BCrypt, MFA secrets are encrypted at rest using AES-256-GCM, and full payment card numbers or CVVs are never stored.
    </p>
    <h2 className="text-xl font-semibold text-slate-900 dark:text-white">Session & Token Security</h2>
    <p className="text-slate-700 dark:text-slate-300 leading-relaxed">
      Long-lived refresh tokens are stored in HttpOnly cookies with rotation and reuse detection. Access tokens remain short-lived in memory.
    </p>
  </div>
);
