import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { CheckCircle2, Download, Send } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, Beneficiary, Transfer } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { downloadTextReceipt, formatCurrency, formatDateTime, newIdempotencyKey } from '../../utils/format';
import { Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Modal';
import { useToast } from '../../app/ToastContext';

export const SendMoneyPage: React.FC = () => {
  const [params] = useSearchParams();
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [recipientEmail, setRecipientEmail] = useState(params.get('to') || '');
  const [currency, setCurrency] = useState(params.get('currency') || 'USD');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [receipt, setReceipt] = useState<Transfer | null>(null);
  const [idemKey, setIdemKey] = useState(() => newIdempotencyKey());

  const { data: beneficiaries = [] } = useQuery({
    queryKey: ['beneficiaries'],
    queryFn: async () => (await apiClient.get<ApiResponse<Beneficiary[]>>('/beneficiaries')).data.data,
  });

  const transferMutation = useMutation({
    mutationFn: async () => {
      const res = await apiClient.post<ApiResponse<Transfer>>(
        '/transfers',
        { recipientEmail, currency, amount: Number(amount), description },
        { headers: { 'Idempotency-Key': idemKey } }
      );
      return res.data.data;
    },
    onSuccess: (data) => {
      queryClient.invalidateQueries({ queryKey: ['wallets'] });
      queryClient.invalidateQueries({ queryKey: ['transactions'] });
      setConfirmOpen(false);
      setReceipt(data);
      setIdemKey(newIdempotencyKey());
      showToast('Transfer completed successfully', 'success');
    },
    onError: (err) => {
      setConfirmOpen(false);
      showToast(extractErrorMessage(err, 'Transfer failed'), 'error');
    },
  });

  const handleReview = (e: React.FormEvent) => {
    e.preventDefault();
    if (!recipientEmail || !amount || Number(amount) <= 0) {
      showToast('Enter a valid recipient email and positive amount', 'error');
      return;
    }
    setConfirmOpen(true);
  };

  if (receipt) {
    return (
      <div className="mx-auto max-w-lg space-y-6">
        <Card className="p-8 text-center">
          <CheckCircle2 className="mx-auto h-12 w-12 text-emerald-600" />
          <h1 className="mt-4 text-2xl font-bold text-slate-900 dark:text-white">Transfer Sent</h1>
          <p className="mt-1 text-sm text-slate-500">Reference: <span className="font-mono">{receipt.reference}</span></p>
          <p className="mt-4 text-3xl font-bold tabular-nums text-slate-900 dark:text-white">
            {formatCurrency(receipt.amount, receipt.currency)}
          </p>
          <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">
            To {receipt.recipientName} ({receipt.recipientEmail})
          </p>
          <div className="mt-6 flex justify-center gap-3">
            <Button
              variant="outline"
              onClick={() =>
                downloadTextReceipt(
                  `receipt-${receipt.reference}.txt`,
                  `NOVAPAY TRANSFER RECEIPT\nReference: ${receipt.reference}\nRecipient: ${receipt.recipientName} (${receipt.recipientEmail})\nAmount: ${receipt.amount} ${receipt.currency}\nFee: ${receipt.feeAmount} ${receipt.currency}\nStatus: ${receipt.status}\nDate: ${formatDateTime(receipt.createdAt)}\n`
                )
              }
            >
              <Download className="h-4 w-4" /> Download Receipt
            </Button>
            <Button onClick={() => { setReceipt(null); setAmount(''); setDescription(''); }}>
              Send Another
            </Button>
          </div>
        </Card>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Send Money</h1>
        <p className="text-sm text-slate-500">Instant same-currency transfers to any registered NOVAPAY user.</p>
      </div>

      {beneficiaries.length > 0 && (
        <Card className="p-4">
          <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-500">Saved Beneficiaries</p>
          <div className="flex flex-wrap gap-2">
            {beneficiaries.map((b) => (
              <button
                key={b.id}
                type="button"
                onClick={() => { setRecipientEmail(b.email); setCurrency(b.preferredCurrency); }}
                className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-700 hover:border-brand-500 hover:bg-brand-50 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-200"
              >
                {b.nickname} ({b.email})
              </button>
            ))}
          </div>
        </Card>
      )}

      <Card className="p-6">
        <form onSubmit={handleReview} className="space-y-4">
          <Input
            label="Recipient Email"
            type="email"
            placeholder="recipient@novapay.dev"
            value={recipientEmail}
            onChange={(e) => setRecipientEmail(e.target.value)}
            required
          />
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
              placeholder="100.00"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              required
            />
          </div>
          <Input
            label="Description (optional)"
            placeholder="Invoice #402 or dinner split"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
          <Button type="submit" className="w-full">
            <Send className="h-4 w-4" /> Review Transfer
          </Button>
        </form>
      </Card>

      <ConfirmDialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        onConfirm={() => transferMutation.mutate()}
        loading={transferMutation.isPending}
        title="Confirm Transfer"
        description={`Send ${formatCurrency(Number(amount || 0), currency)} to ${recipientEmail}? Transfers settle immediately on the ledger.`}
        confirmLabel="Confirm & Send"
      />
    </div>
  );
};
