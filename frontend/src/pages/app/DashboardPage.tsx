import React, { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  RefreshCw,
  Send,
  TrendingUp,
  Bell,
  Clock,
} from 'lucide-react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
} from 'recharts';
import { apiClient } from '../../services/apiClient';
import { ApiResponse, ExchangeRate, FinancialTransaction, NotificationItem, PageResponse, Wallet } from '../../types/api';
import { useAuth } from '../../app/AuthContext';
import { CURRENCY_META, CurrencyCode } from '../../config/brand';
import { formatCurrency, formatDateTime } from '../../utils/format';
import { Badge, Card, statusBadgeVariant } from '../../components/ui/Card';
import { Skeleton, EmptyState } from '../../components/ui/States';

export const DashboardPage: React.FC = () => {
  const { user } = useAuth();
  const baseCurrency = user?.preferredCurrency || 'USD';

  const { data: wallets = [], isLoading: walletsLoading } = useQuery({
    queryKey: ['wallets'],
    queryFn: async () => (await apiClient.get<ApiResponse<Wallet[]>>('/wallets')).data.data,
  });

  const { data: rates = [] } = useQuery({
    queryKey: ['exchange-rates', baseCurrency],
    queryFn: async () =>
      (await apiClient.get<ApiResponse<ExchangeRate[]>>(`/exchange/rates?base=${baseCurrency}`)).data.data,
  });

  const { data: txPage, isLoading: txLoading } = useQuery({
    queryKey: ['transactions', 'recent'],
    queryFn: async () =>
      (await apiClient.get<ApiResponse<PageResponse<FinancialTransaction>>>('/transactions?page=0&size=8')).data.data,
  });

  const { data: notifPage } = useQuery({
    queryKey: ['notifications', 'recent'],
    queryFn: async () =>
      (await apiClient.get<ApiResponse<PageResponse<NotificationItem>>>('/notifications?page=0&size=4')).data.data,
  });

  const { portfolioValue, rateTimestamp, rateSource } = useMemo(() => {
    let total = 0;
    let latestTs = '';
    let source = 'IDENTITY';
    for (const w of wallets) {
      if (w.currency === baseCurrency) {
        total += Number(w.totalBalance);
      } else {
        const rateEntry = rates.find((r) => r.targetCurrency === w.currency);
        if (rateEntry && Number(rateEntry.rate) > 0) {
          total += Number(w.totalBalance) / Number(rateEntry.rate);
          latestTs = rateEntry.fetchedAt;
          source = rateEntry.source;
        }
      }
    }
    return { portfolioValue: total, rateTimestamp: latestTs, rateSource: source };
  }, [wallets, rates, baseCurrency]);

  const recentTxs = txPage?.content || [];
  const pendingTxs = recentTxs.filter((t) => t.status === 'PENDING' || t.status === 'PROCESSING');

  const chartData = useMemo(() => {
    const grouped: Record<string, { name: string; inflow: number; outflow: number }> = {};
    for (const tx of recentTxs) {
      const day = new Date(tx.createdAt).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
      if (!grouped[day]) grouped[day] = { name: day, inflow: 0, outflow: 0 };
      if (tx.type === 'DEPOSIT' || tx.type === 'TRANSFER_IN') {
        grouped[day].inflow += Number(tx.amount);
      } else {
        grouped[day].outflow += Number(tx.amount);
      }
    }
    return Object.values(grouped).reverse();
  }, [recentTxs]);

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">
            Welcome back, {user?.fullName?.split(' ')[0]}
          </h1>
          <p className="text-sm text-slate-500">Overview of your ledger-verified multi-currency balances.</p>
        </div>
        <div className="flex flex-wrap gap-2.5">
          <Link
            to="/app/deposit"
            className="inline-flex items-center gap-1.5 rounded-lg bg-brand-600 px-3.5 py-2 text-sm font-medium text-white hover:bg-brand-700"
          >
            <ArrowDownToLine className="h-4 w-4" /> Deposit
          </Link>
          <Link
            to="/app/send"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
          >
            <Send className="h-4 w-4" /> Send
          </Link>
          <Link
            to="/app/exchange"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
          >
            <RefreshCw className="h-4 w-4" /> Convert
          </Link>
          <Link
            to="/app/withdraw"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200"
          >
            <ArrowUpFromLine className="h-4 w-4" /> Withdraw
          </Link>
        </div>
      </div>

      {/* Portfolio & Wallets */}
      <div className="grid gap-6 lg:grid-cols-3">
        <Card className="p-6 lg:col-span-1">
          <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
            Total Portfolio Value ({baseCurrency})
          </p>
          {walletsLoading ? (
            <Skeleton className="mt-3 h-10 w-44" />
          ) : (
            <p className="mt-2 text-3xl font-bold tabular-nums text-slate-900 dark:text-white">
              {formatCurrency(portfolioValue, baseCurrency)}
            </p>
          )}
          <p className="mt-2 text-xs text-slate-500">
            Base: {baseCurrency} · Source: {rateSource}
            {rateTimestamp ? ` · Updated ${formatDateTime(rateTimestamp)}` : ''}
          </p>
          <div className="mt-5 grid grid-cols-2 gap-3 border-t border-slate-100 pt-4 dark:border-slate-800">
            <div>
              <p className="text-xs text-slate-500">Active Wallets</p>
              <p className="text-lg font-semibold text-slate-900 dark:text-white">{wallets.length}</p>
            </div>
            <div>
              <p className="text-xs text-slate-500">Pending Items</p>
              <p className="text-lg font-semibold text-amber-600">{pendingTxs.length}</p>
            </div>
          </div>
        </Card>

        <div className="grid gap-4 sm:grid-cols-2 lg:col-span-2">
          {walletsLoading ? (
            <>
              <Skeleton className="h-32" />
              <Skeleton className="h-32" />
            </>
          ) : wallets.length === 0 ? (
            <Card className="p-6 sm:col-span-2">
              <EmptyState title="No wallets yet" description="Activate a currency wallet to start transacting." />
            </Card>
          ) : (
            wallets.map((w) => {
              const meta = CURRENCY_META[w.currency as CurrencyCode];
              return (
                <Card key={w.id} className="p-5">
                  <div className="flex items-center justify-between">
                    <span className="text-sm font-semibold text-slate-700 dark:text-slate-200">
                      {meta?.flag} {w.currency}
                    </span>
                    <Badge variant="success">{w.status}</Badge>
                  </div>
                  <p className="mt-3 text-2xl font-bold tabular-nums text-slate-900 dark:text-white">
                    {formatCurrency(w.availableBalance, w.currency)}
                  </p>
                  <div className="mt-2 flex items-center justify-between text-xs text-slate-500">
                    <span>Available balance</span>
                    {Number(w.pendingBalance) > 0 && (
                      <span className="text-amber-600 font-medium">
                        Pending: {formatCurrency(w.pendingBalance, w.currency)}
                      </span>
                    )}
                  </div>
                </Card>
              );
            })
          )}
        </div>
      </div>

      {/* Activity Chart & FX Rates */}
      <div className="grid gap-6 lg:grid-cols-3">
        <Card className="p-6 lg:col-span-2">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">Recent Activity</h2>
            <Link to="/app/transactions" className="text-xs font-medium text-brand-600 hover:underline">
              View all →
            </Link>
          </div>
          {chartData.length === 0 ? (
            <EmptyState
              title="No activity yet"
              description="Make your first deposit or transfer to see financial activity here."
            />
          ) : (
            <div className="h-60 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={chartData}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                  <YAxis tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Bar dataKey="inflow" name="Inflow" fill="#0284c7" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="outflow" name="Outflow" fill="#64748b" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>

        <Card className="p-6">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
              <TrendingUp className="h-4 w-4 text-brand-600" />
              FX Rates ({baseCurrency})
            </h2>
            <Link to="/app/exchange" className="text-xs font-medium text-brand-600 hover:underline">
              Convert
            </Link>
          </div>
          <div className="space-y-3">
            {rates
              .filter((r) => r.targetCurrency !== baseCurrency)
              .map((r) => (
                <div
                  key={r.targetCurrency}
                  className="flex items-center justify-between rounded-lg border border-slate-100 bg-slate-50/70 px-3.5 py-2.5 text-sm dark:border-slate-800 dark:bg-slate-950"
                >
                  <span className="font-medium text-slate-700 dark:text-slate-200">
                    1 {baseCurrency} → {r.targetCurrency}
                  </span>
                  <span className="font-mono font-semibold tabular-nums text-slate-900 dark:text-white">
                    {Number(r.rate).toFixed(4)}
                  </span>
                </div>
              ))}
          </div>
        </Card>
      </div>

      {/* Recent Transactions & Notifications */}
      <div className="grid gap-6 lg:grid-cols-3">
        <Card className="p-6 lg:col-span-2">
          <h2 className="mb-4 text-base font-semibold text-slate-900 dark:text-white">Recent Transactions</h2>
          {txLoading ? (
            <Skeleton className="h-32" />
          ) : recentTxs.length === 0 ? (
            <EmptyState title="No transactions yet" description="Your completed and pending transactions will appear here." />
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {recentTxs.slice(0, 5).map((tx) => (
                <div key={tx.id} className="flex items-center justify-between py-3">
                  <div>
                    <p className="text-sm font-medium text-slate-900 dark:text-slate-100">
                      {tx.description || tx.type}
                    </p>
                    <p className="text-xs text-slate-500">
                      {tx.reference} · {formatDateTime(tx.createdAt)}
                    </p>
                  </div>
                  <div className="text-right">
                    <p className="text-sm font-semibold tabular-nums text-slate-900 dark:text-white">
                      {formatCurrency(tx.amount, tx.currency)}
                    </p>
                    <Badge variant={statusBadgeVariant(tx.status)}>{tx.status}</Badge>
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>

        <Card className="p-6">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
              <Bell className="h-4 w-4 text-brand-600" />
              Notifications
            </h2>
            <Link to="/app/notifications" className="text-xs font-medium text-brand-600 hover:underline">
              All
            </Link>
          </div>
          {(notifPage?.content || []).length === 0 ? (
            <div className="flex items-center gap-2 text-sm text-slate-500">
              <Clock className="h-4 w-4" /> No recent alerts.
            </div>
          ) : (
            <div className="space-y-3">
              {notifPage!.content.map((n) => (
                <div key={n.id} className="rounded-lg border border-slate-100 p-3 text-xs dark:border-slate-800">
                  <p className="font-semibold text-slate-900 dark:text-white">{n.title}</p>
                  <p className="mt-1 text-slate-600 dark:text-slate-400">{n.message}</p>
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>
    </div>
  );
};
