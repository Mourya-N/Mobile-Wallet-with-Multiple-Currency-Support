import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowUpFromLine } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, PageResponse, Withdrawal } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { formatCurrency, formatDateTime, newIdempotencyKey } from '../../utils/format';
import { Badge, Card, statusBadgeVariant } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Modal';
import { EmptyState } from '../../components/ui/States';
import { useToast } from '../../app/ToastContext';

export const WithdrawPage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [currency, setCurrency] = useState('USD');
  const [amount, setAmount] = useState('');
  const [destinationType, setDestinationType] = useState('BANK_ACCOUNT');
  const [destinationMasked, setDestinationMasked] = useState('ACCT •••• 4242');
  const [autoSettleDev, setAutoSettleDev] = useState(true);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [idemKey, setIdemKey] = useState(() => newIdempotencyKey());

  const { data: withdrawalsPage } = useQuery({
    queryKey: ['withdrawals'],
    queryFn: async () =>
      (await apiClient.get<ApiResponse<PageResponse<Withdrawal>>>('/withdrawals?page=0&size=10')).data.data,
  });

  const withdrawMutation = useMutation({
    mutationFn: async () =>
      (
        await apiClient.post<ApiResponse<Withdrawal>>(
          '/withdrawals',
          {
            currency,
            amount: Number(amount),
            destinationType,
            destinationMasked,
            autoSettleDev,
          },
          { headers: { 'Idempotency-Key': idemKey } }
        )
      ).data.data,
    onSuccess: (w) => {
      setConfirmOpen(false);
      setAmount('');
      setIdemKey(newIdempotencyKey());
      queryClient.invalidateQueries({ queryKey: ['wallets'] });
      queryClient.invalidateQueries({ queryKey: ['withdrawals'] });
      queryClient.invalidateQueries({ queryKey: ['transactions'] });
      showToast(`Withdrawal ${w.reference} is ${w.status}`, 'success');
    },
    onError: (err) => {
      setConfirmOpen(false);
      showToast(extractErrorMessage(err), 'error');
    },
  });

  const numAmount = Number(amount || 0);
  const estimatedFee = Number((numAmount * 0.0025).toFixed(2));
  const totalDebit = numAmount + estimatedFee;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Withdraw Funds</h1>
        <p className="text-sm text-slate-500">Funds are safely reserved in your pending ledger until payout settlement.</p>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card className="p-6">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (numAmount <= 0) {
                showToast('Enter a positive amount', 'error');
                return;
              }
              setConfirmOpen(true);
            }}
            className="space-y-4"
          >
            <div className="grid gap-4 sm:grid-cols-2">
              <Select
                label="Currency"
                value={currency}
                onChange={(e) => setCurrency(e.target.value)}
                options={SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))}
              />
              <Input
                label="Amount"
                type="number"
                step="0.01"
                min="0.01"
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
                required
              />
            </div>

            <Select
              label="Destination Type"
              value={destinationType}
              onChange={(e) => setDestinationType(e.target.value)}
              options={[
                { value: 'BANK_ACCOUNT', label: 'Bank Account (ACH / Wire / IMPS)' },
                { value: 'UPI', label: 'UPI Transfer' },
                { value: 'CARD', label: 'Debit Card Payout' },
              ]}
            />

            <Input
              label="Destination Account (Masked)"
              value={destinationMasked}
              onChange={(e) => setDestinationMasked(e.target.value)}
              required
            />

            <label className="flex items-center gap-2 text-xs text-slate-600 dark:text-slate-400">
              <input
                type="checkbox"
                checked={autoSettleDev}
                onChange={(e) => setAutoSettleDev(e.target.checked)}
                className="rounded border-slate-300"
              />
              Auto-settle immediately (Development Sandbox mode)
            </label>

            <div className="rounded-lg bg-slate-50 p-3 text-xs space-y-1 dark:bg-slate-950">
              <div className="flex justify-between">
                <span className="text-slate-500">Estimated Fee (0.25%)</span>
                <span className="font-mono">{formatCurrency(estimatedFee, currency)}</span>
              </div>
              <div className="flex justify-between font-semibold text-slate-900 dark:text-white">
                <span>Total Debit</span>
                <span className="font-mono">{formatCurrency(totalDebit, currency)}</span>
              </div>
            </div>

            <Button type="submit" className="w-full">
              <ArrowUpFromLine className="h-4 w-4" /> Review Withdrawal
            </Button>
          </form>
        </Card>

        <Card className="p-6">
          <h2 className="mb-4 text-base font-semibold text-slate-900 dark:text-white">Withdrawal History</h2>
          {(withdrawalsPage?.content || []).length === 0 ? (
            <EmptyState title="No withdrawals yet" description="Your withdrawal requests and status updates appear here." />
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {withdrawalsPage!.content.map((w) => (
                <div key={w.id} className="flex items-center justify-between py-3 text-sm">
                  <div>
                    <p className="font-medium text-slate-900 dark:text-white">{w.destinationMasked}</p>
                    <p className="text-xs text-slate-500">{w.reference} · {formatDateTime(w.createdAt)}</p>
                  </div>
                  <div className="text-right">
                    <p className="font-semibold tabular-nums">{formatCurrency(w.amount, w.currency)}</p>
                    <Badge variant={statusBadgeVariant(w.status)}>{w.status}</Badge>
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        onConfirm={() => withdrawMutation.mutate()}
        loading={withdrawMutation.isPending}
        title="Confirm Withdrawal"
        description={`Withdraw ${formatCurrency(numAmount, currency)} to ${destinationMasked}? Total debit including fee: ${formatCurrency(totalDebit, currency)}.`}
        confirmLabel="Confirm Withdrawal"
      />
    </div>
  );
};
