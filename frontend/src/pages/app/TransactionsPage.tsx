import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download, Search } from 'lucide-react';
import { apiClient } from '../../services/apiClient';
import { ApiResponse, FinancialTransaction, PageResponse } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { downloadTextReceipt, formatCurrency, formatDateTime } from '../../utils/format';
import { Badge, Card, statusBadgeVariant } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { EmptyState, Skeleton } from '../../components/ui/States';

export const TransactionsPage: React.FC = () => {
  const [search, setSearch] = useState('');
  const [type, setType] = useState('');
  const [status, setStatus] = useState('');
  const [currency, setCurrency] = useState('');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<FinancialTransaction | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ['transactions', { search, type, status, currency, page }],
    queryFn: async () => {
      const params = new URLSearchParams({ page: String(page), size: '15' });
      if (search) params.set('search', search);
      if (type) params.set('type', type);
      if (status) params.set('status', status);
      if (currency) params.set('currency', currency);
      return (await apiClient.get<ApiResponse<PageResponse<FinancialTransaction>>>(`/transactions?${params}`)).data.data;
    },
  });

  const txs = data?.content || [];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Transactions</h1>
        <p className="text-sm text-slate-500">Search, filter, and download receipts for all wallet activity.</p>
      </div>

      <Card className="p-4">
        <div className="grid gap-3 sm:grid-cols-4">
          <div className="relative">
            <Search className="absolute left-3 top-3 h-4 w-4 text-slate-400" />
            <Input
              placeholder="Search reference or description..."
              value={search}
              onChange={(e) => { setSearch(e.target.value); setPage(0); }}
              className="pl-9"
            />
          </div>
          <Select
            value={type}
            onChange={(e) => { setType(e.target.value); setPage(0); }}
            options={[
              { value: '', label: 'All Types' },
              { value: 'DEPOSIT', label: 'Deposit' },
              { value: 'WITHDRAWAL', label: 'Withdrawal' },
              { value: 'TRANSFER_OUT', label: 'Transfer Sent' },
              { value: 'TRANSFER_IN', label: 'Transfer Received' },
              { value: 'EXCHANGE', label: 'Exchange' },
            ]}
          />
          <Select
            value={status}
            onChange={(e) => { setStatus(e.target.value); setPage(0); }}
            options={[
              { value: '', label: 'All Statuses' },
              { value: 'COMPLETED', label: 'Completed' },
              { value: 'PENDING', label: 'Pending' },
              { value: 'PROCESSING', label: 'Processing' },
              { value: 'FAILED', label: 'Failed' },
              { value: 'REVERSED', label: 'Reversed' },
            ]}
          />
          <Select
            value={currency}
            onChange={(e) => { setCurrency(e.target.value); setPage(0); }}
            options={[{ value: '', label: 'All Currencies' }, ...SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))]}
          />
        </div>
      </Card>

      <Card className="overflow-hidden">
        {isLoading ? (
          <div className="p-6 space-y-3">
            <Skeleton className="h-10" />
            <Skeleton className="h-10" />
            <Skeleton className="h-10" />
          </div>
        ) : txs.length === 0 ? (
          <div className="p-6">
            <EmptyState title="No matching transactions" description="Try adjusting your search or filter criteria." />
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-950">
                <tr>
                  <th className="px-4 py-3">Reference</th>
                  <th className="px-4 py-3">Type</th>
                  <th className="px-4 py-3">Description</th>
                  <th className="px-4 py-3">Amount</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Date</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {txs.map((tx) => (
                  <tr
                    key={tx.id}
                    onClick={() => setSelected(tx)}
                    className="cursor-pointer hover:bg-slate-50 dark:hover:bg-slate-800/50"
                  >
                    <td className="px-4 py-3 font-mono text-xs">{tx.reference}</td>
                    <td className="px-4 py-3 font-medium">{tx.type}</td>
                    <td className="px-4 py-3 text-slate-600 dark:text-slate-400">{tx.description || '—'}</td>
                    <td className="px-4 py-3 font-semibold tabular-nums">{formatCurrency(tx.amount, tx.currency)}</td>
                    <td className="px-4 py-3"><Badge variant={statusBadgeVariant(tx.status)}>{tx.status}</Badge></td>
                    <td className="px-4 py-3 text-xs text-slate-500">{formatDateTime(tx.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {data && data.totalPages > 1 && (
          <div className="flex items-center justify-between border-t border-slate-200 px-4 py-3 text-sm dark:border-slate-800">
            <span className="text-slate-500">Page {data.page + 1} of {data.totalPages}</span>
            <div className="flex gap-2">
              <Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                Previous
              </Button>
              <Button variant="outline" size="sm" disabled={data.last} onClick={() => setPage((p) => p + 1)}>
                Next
              </Button>
            </div>
          </div>
        )}
      </Card>

      <Modal open={!!selected} onClose={() => setSelected(null)} title="Transaction Receipt">
        {selected && (
          <div className="space-y-3 text-sm">
            <div className="flex justify-between"><span className="text-slate-500">Reference</span><span className="font-mono">{selected.reference}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">Type</span><span>{selected.type}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">Status</span><Badge variant={statusBadgeVariant(selected.status)}>{selected.status}</Badge></div>
            <div className="flex justify-between"><span className="text-slate-500">Amount</span><span className="font-semibold tabular-nums">{formatCurrency(selected.amount, selected.currency)}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">Fee</span><span className="tabular-nums">{formatCurrency(selected.feeAmount, selected.currency)}</span></div>
            {selected.targetCurrency && (
              <div className="flex justify-between"><span className="text-slate-500">Converted To</span><span className="font-semibold">{formatCurrency(selected.targetAmount, selected.targetCurrency)}</span></div>
            )}
            <div className="flex justify-between"><span className="text-slate-500">Timestamp</span><span>{formatDateTime(selected.createdAt)}</span></div>
            <Button
              variant="outline"
              className="mt-4 w-full"
              onClick={() =>
                downloadTextReceipt(
                  `novapay-${selected.reference}.txt`,
                  `NOVAPAY RECEIPT\nReference: ${selected.reference}\nType: ${selected.type}\nStatus: ${selected.status}\nAmount: ${selected.amount} ${selected.currency}\nFee: ${selected.feeAmount} ${selected.currency}\nDate: ${formatDateTime(selected.createdAt)}\n`
                )
              }
            >
              <Download className="h-4 w-4" /> Download Receipt
            </Button>
          </div>
        )}
      </Modal>
    </div>
  );
};
