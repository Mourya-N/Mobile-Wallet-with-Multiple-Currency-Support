import React from 'react';
import { Link } from 'react-router-dom';
import { Check } from 'lucide-react';
import { BRAND } from '../../config/brand';

export const PricingPage: React.FC = () => (
  <div className="mx-auto max-w-5xl px-4 py-16 sm:px-6 lg:px-8">
    <div className="text-center">
      <h1 className="text-3xl font-bold text-slate-900 dark:text-white">Transparent, predictable fees</h1>
      <p className="mt-3 text-slate-600 dark:text-slate-400">
        {BRAND.name} shows every fee before you confirm. No hidden markups.
      </p>
    </div>

    <div className="mt-12 grid gap-6 md:grid-cols-3">
      {[
        { title: 'Deposits & Transfers', price: '0.00%', desc: 'Zero platform fee on wallet deposits and internal P2P transfers.', items: ['Instant internal P2P settlement', 'Razorpay sandbox / card funding', 'Downloadable transaction receipts'] },
        { title: 'Currency Exchange', price: '0.50%', desc: 'Low flat conversion fee locked into every 120-second FX quote.', items: ['USD, EUR, GBP, INR, JPY', 'Quote expiration protection', 'Atomic multi-currency ledger'] },
        { title: 'Withdrawals', price: '0.25%', desc: 'Small processing fee on external bank/UPI withdrawals.', items: ['Safe pending-balance reservation', 'Automatic reversal if payout fails', 'Real-time status tracking'] },
      ].map((tier) => (
        <div key={tier.title} className="flex flex-col rounded-2xl border border-slate-200 bg-white p-6 shadow-xs dark:border-slate-800 dark:bg-slate-900">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-white">{tier.title}</h2>
          <p className="mt-3 text-3xl font-bold text-brand-600 tabular-nums">{tier.price}</p>
          <p className="mt-2 text-sm text-slate-600 dark:text-slate-400">{tier.desc}</p>
          <ul className="mt-6 flex-1 space-y-2.5 text-sm text-slate-700 dark:text-slate-300">
            {tier.items.map((item) => (
              <li key={item} className="flex items-center gap-2">
                <Check className="h-4 w-4 text-emerald-600" />
                {item}
              </li>
            ))}
          </ul>
          <Link
            to="/register"
            className="mt-6 block rounded-lg bg-slate-900 py-2.5 text-center text-sm font-medium text-white hover:bg-slate-800 dark:bg-brand-600 dark:hover:bg-brand-700"
          >
            Get Started
          </Link>
        </div>
      ))}
    </div>
  </div>
);
