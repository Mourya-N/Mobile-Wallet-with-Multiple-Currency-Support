import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowDownToLine, CheckCircle2, ShieldAlert } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, DepositOrder, PaymentMethod } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { formatCurrency, newIdempotencyKey } from '../../utils/format';
import { Badge, Card, statusBadgeVariant } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { useToast } from '../../app/ToastContext';

export const DepositPage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [currency, setCurrency] = useState('USD');
  const [amount, setAmount] = useState('500');
  const [paymentMethodId, setPaymentMethodId] = useState('');
  const [order, setOrder] = useState<DepositOrder | null>(null);
  const [idemKey, setIdemKey] = useState(() => newIdempotencyKey());

  const { data: methods = [] } = useQuery({
    queryKey: ['payment-methods'],
    queryFn: async () => (await apiClient.get<ApiResponse<PaymentMethod[]>>('/payment-methods')).data.data,
  });

  const initiateMutation = useMutation({
    mutationFn: async () => {
      const res = await apiClient.post<ApiResponse<DepositOrder>>(
        '/deposits',
        {
          currency,
          amount: Number(amount),
          paymentMethodId: paymentMethodId || null,
        },
        { headers: { 'Idempotency-Key': idemKey } }
      );
      return res.data.data;
    },
    onSuccess: (data) => {
      setOrder(data);
      setIdemKey(newIdempotencyKey());
      showToast('Payment order created', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const verifyDevMutation = useMutation({
    mutationFn: async (depositId: string) => {
      const res = await apiClient.post<ApiResponse<DepositOrder>>('/deposits/verify', {
        depositId,
        simulateDevPayment: true,
      });
      return res.data.data;
    },
    onSuccess: (data) => {
      setOrder(data);
      queryClient.invalidateQueries({ queryKey: ['wallets'] });
      queryClient.invalidateQueries({ queryKey: ['transactions'] });
      showToast('Deposit verified and credited to your wallet!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Deposit Funds</h1>
        <p className="text-sm text-slate-500">Add funds to your multi-currency wallet via verified payment order.</p>
      </div>

      {!order ? (
        <Card className="p-6">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              initiateMutation.mutate();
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

            {methods.length > 0 && (
              <Select
                label="Saved Payment Method (optional)"
                value={paymentMethodId}
                onChange={(e) => setPaymentMethodId(e.target.value)}
                options={[
                  { value: '', label: 'Select a payment method or use checkout' },
                  ...methods.map((m) => ({ value: m.id, label: `${m.label} (${m.maskedIdentifier})` })),
                ]}
              />
            )}

            <Button type="submit" loading={initiateMutation.isPending} className="w-full">
              <ArrowDownToLine className="h-4 w-4" /> Create Deposit Order
            </Button>
          </form>
        </Card>
      ) : (
        <Card className="p-6 space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-xs font-semibold uppercase text-slate-500">Deposit Order</p>
              <p className="font-mono text-sm font-medium text-slate-900 dark:text-white">{order.reference}</p>
            </div>
            <Badge variant={statusBadgeVariant(order.status)}>{order.status}</Badge>
          </div>

          <div className="rounded-lg bg-slate-50 p-4 dark:bg-slate-950">
            <p className="text-xs text-slate-500">Amount</p>
            <p className="text-2xl font-bold tabular-nums text-slate-900 dark:text-white">
              {formatCurrency(order.amount, order.currency)}
            </p>
            <p className="mt-1 text-xs text-slate-500">
              Provider: {order.provider} · Gateway Order: <span className="font-mono">{order.externalOrderId}</span>
            </p>
          </div>

          {order.status === 'PENDING' && order.provider === 'DEV_SIMULATOR' && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 dark:border-amber-900 dark:bg-amber-950/40">
              <div className="flex items-start gap-2.5 text-xs text-amber-900 dark:text-amber-200">
                <ShieldAlert className="h-4 w-4 shrink-0 mt-0.5" />
                <div>
                  <p className="font-semibold">Development Payment Simulator</p>
                  <p className="mt-0.5">
                    Razorpay API credentials are not configured in this environment. Completing this simulated checkout executes the exact same backend ledger settlement service.
                  </p>
                </div>
              </div>
              <Button
                className="mt-4 w-full"
                loading={verifyDevMutation.isPending}
                onClick={() => verifyDevMutation.mutate(order.id)}
              >
                Complete Simulated Sandbox Payment
              </Button>
            </div>
          )}

          {order.status === 'COMPLETED' && (
            <div className="flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
              <CheckCircle2 className="h-5 w-5 text-emerald-600" />
              <span>Funds credited to your {order.currency} wallet!</span>
            </div>
          )}

          <Button variant="outline" className="w-full" onClick={() => setOrder(null)}>
            Start Another Deposit
          </Button>
        </Card>
      )}
    </div>
  );
};
