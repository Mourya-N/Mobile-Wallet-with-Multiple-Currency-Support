import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, RefreshCw, ShieldAlert } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import {
  ApiResponse,
  AuditLogItem,
  FinancialTransaction,
  PageResponse,
  ReconciliationReport,
  SystemConfigItem,
  Withdrawal,
} from '../../types/api';
import { formatCurrency, formatDateTime } from '../../utils/format';
import { Badge, Card, statusBadgeVariant } from '../../components/ui/Card';
import { Button } from '../../components/ui/Button';
import { useToast } from '../../app/ToastContext';

type TabKey = 'reconciliation' | 'withdrawals' | 'users' | 'transactions' | 'audit' | 'config';

export const AdminPage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [tab, setTab] = useState<TabKey>('reconciliation');

  const { data: recon, refetch: runRecon, isFetching: reconLoading } = useQuery({
    queryKey: ['admin-recon'],
    queryFn: async () => (await apiClient.get<ApiResponse<ReconciliationReport>>('/admin/reconciliation')).data.data,
  });

  const { data: usersPage } = useQuery({
    queryKey: ['admin-users'],
    enabled: tab === 'users',
    queryFn: async () =>
      (await apiClient.get<ApiResponse<PageResponse<{ id: string; email: string; fullName: string; status: string; roles: string[] }>>>('/admin/users')).data.data,
  });

  const { data: withdrawalsPage } = useQuery({
    queryKey: ['admin-withdrawals'],
    enabled: tab === 'withdrawals',
    queryFn: async () => (await apiClient.get<ApiResponse<PageResponse<Withdrawal>>>('/admin/withdrawals')).data.data,
  });

  const { data: txPage } = useQuery({
    queryKey: ['admin-txs'],
    enabled: tab === 'transactions',
    queryFn: async () => (await apiClient.get<ApiResponse<PageResponse<FinancialTransaction>>>('/admin/transactions')).data.data,
  });

  const { data: auditPage } = useQuery({
    queryKey: ['admin-audit'],
    enabled: tab === 'audit',
    queryFn: async () => (await apiClient.get<ApiResponse<PageResponse<AuditLogItem>>>('/admin/audit-logs')).data.data,
  });

  const { data: configs = [] } = useQuery({
    queryKey: ['admin-configs'],
    enabled: tab === 'config',
    queryFn: async () => (await apiClient.get<ApiResponse<SystemConfigItem[]>>('/admin/configs')).data.data,
  });

  const approveWithdrawal = useMutation({
    mutationFn: async (id: string) => apiClient.post(`/admin/withdrawals/${id}/approve`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-withdrawals'] });
      showToast('Withdrawal settled', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const rejectWithdrawal = useMutation({
    mutationFn: async (id: string) =>
      apiClient.post(`/admin/withdrawals/${id}/reject`, { reason: 'Rejected by operations review' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-withdrawals'] });
      showToast('Withdrawal rejected and funds restored', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const toggleUserStatus = useMutation({
    mutationFn: async ({ id, status }: { id: string; status: string }) =>
      apiClient.patch(`/admin/users/${id}/status`, { status }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-users'] });
      showToast('User status updated', 'success');
    },
  });

  return (
    <div className="space-y-6">
      <div className="flex items-center gap-3">
        <ShieldAlert className="h-6 w-6 text-amber-600" />
        <div>
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Administration & Governance</h1>
          <p className="text-sm text-slate-500">Ledger reconciliation, withdrawal review, user governance, and system configuration.</p>
        </div>
      </div>

      <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3 dark:border-slate-800">
        {(
          [
            ['reconciliation', 'Ledger Reconciliation'],
            ['withdrawals', 'Withdrawals'],
            ['users', 'Users'],
            ['transactions', 'All Transactions'],
            ['audit', 'Audit Logs'],
            ['config', 'Limits & Fees'],
          ] as [TabKey, string][]
        ).map(([k, label]) => (
          <button
            key={k}
            type="button"
            onClick={() => setTab(k)}
            className={`rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
              tab === k
                ? 'bg-brand-600 text-white'
                : 'bg-white text-slate-600 hover:bg-slate-100 dark:bg-slate-900 dark:text-slate-300'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'reconciliation' && (
        <Card className="p-6 space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-lg font-semibold text-slate-900 dark:text-white">Double-Entry Ledger Health</h2>
            <Button variant="outline" size="sm" loading={reconLoading} onClick={() => runRecon()}>
              <RefreshCw className="h-4 w-4" /> Run Reconciliation
            </Button>
          </div>
          {recon && (
            <div className="grid gap-4 sm:grid-cols-3">
              <div className="rounded-lg border border-slate-200 p-4 dark:border-slate-800">
                <p className="text-xs text-slate-500">Status</p>
                <p className="mt-1 flex items-center gap-1.5 text-lg font-bold text-emerald-600">
                  <CheckCircle2 className="h-5 w-5" /> {recon.balanced ? 'BALANCED' : 'DISCREPANCY'}
                </p>
              </div>
              <div className="rounded-lg border border-slate-200 p-4 dark:border-slate-800">
                <p className="text-xs text-slate-500">Journal Transactions</p>
                <p className="mt-1 text-lg font-bold tabular-nums">{recon.totalJournalTransactions}</p>
              </div>
              <div className="rounded-lg border border-slate-200 p-4 dark:border-slate-800">
                <p className="text-xs text-slate-500">Imbalanced / Negative Accounts</p>
                <p className="mt-1 text-lg font-bold tabular-nums">
                  {recon.imbalancedTransactionCount} / {recon.negativeUserAccountCount}
                </p>
              </div>
            </div>
          )}
        </Card>
      )}

      {tab === 'withdrawals' && (
        <Card className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-950">
              <tr>
                <th className="px-4 py-3">Reference</th>
                <th className="px-4 py-3">Amount</th>
                <th className="px-4 py-3">Destination</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(withdrawalsPage?.content || []).map((w) => (
                <tr key={w.id}>
                  <td className="px-4 py-3 font-mono text-xs">{w.reference}</td>
                  <td className="px-4 py-3 font-semibold">{formatCurrency(w.amount, w.currency)}</td>
                  <td className="px-4 py-3">{w.destinationMasked}</td>
                  <td className="px-4 py-3"><Badge variant={statusBadgeVariant(w.status)}>{w.status}</Badge></td>
                  <td className="px-4 py-3 space-x-2">
                    {(w.status === 'PENDING' || w.status === 'PROCESSING') && (
                      <>
                        <Button size="sm" onClick={() => approveWithdrawal.mutate(w.id)}>Approve</Button>
                        <Button size="sm" variant="danger" onClick={() => rejectWithdrawal.mutate(w.id)}>Reject & Reverse</Button>
                      </>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      {tab === 'users' && (
        <Card className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-950">
              <tr>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Email</th>
                <th className="px-4 py-3">Roles</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(usersPage?.content || []).map((u) => (
                <tr key={u.id}>
                  <td className="px-4 py-3 font-medium">{u.fullName}</td>
                  <td className="px-4 py-3">{u.email}</td>
                  <td className="px-4 py-3 text-xs">{u.roles.join(', ')}</td>
                  <td className="px-4 py-3"><Badge variant={statusBadgeVariant(u.status)}>{u.status}</Badge></td>
                  <td className="px-4 py-3">
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => toggleUserStatus.mutate({ id: u.id, status: u.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE' })}
                    >
                      {u.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      {tab === 'transactions' && (
        <Card className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-950">
              <tr>
                <th className="px-4 py-3">Reference</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Amount</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Date</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(txPage?.content || []).map((t) => (
                <tr key={t.id}>
                  <td className="px-4 py-3 font-mono text-xs">{t.reference}</td>
                  <td className="px-4 py-3">{t.type}</td>
                  <td className="px-4 py-3 font-semibold">{formatCurrency(t.amount, t.currency)}</td>
                  <td className="px-4 py-3"><Badge variant={statusBadgeVariant(t.status)}>{t.status}</Badge></td>
                  <td className="px-4 py-3 text-xs text-slate-500">{formatDateTime(t.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      {tab === 'audit' && (
        <Card className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-950">
              <tr>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Actor</th>
                <th className="px-4 py-3">Details</th>
                <th className="px-4 py-3">Time</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(auditPage?.content || []).map((a) => (
                <tr key={a.id}>
                  <td className="px-4 py-3 font-mono text-xs font-semibold">{a.action}</td>
                  <td className="px-4 py-3 text-xs">{a.actorEmail || a.actorUserId || 'System'}</td>
                  <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-400">{a.details}</td>
                  <td className="px-4 py-3 text-xs text-slate-500">{formatDateTime(a.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      {tab === 'config' && (
        <Card className="p-6">
          <h2 className="mb-4 text-base font-semibold">System Limits & Fee Rates</h2>
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {configs.map((c) => (
              <div key={c.configKey} className="flex items-center justify-between py-3 text-sm">
                <div>
                  <p className="font-mono text-xs font-semibold">{c.configKey}</p>
                  <p className="text-xs text-slate-500">{c.description}</p>
                </div>
                <span className="font-mono font-semibold">{c.configValue}</span>
              </div>
            ))}
          </div>
        </Card>
      )}
    </div>
  );
};
