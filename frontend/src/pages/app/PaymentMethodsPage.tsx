import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CreditCard, Plus, Trash2 } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, PaymentMethod } from '../../types/api';
import { Badge, Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { EmptyState } from '../../components/ui/States';
import { useToast } from '../../app/ToastContext';

export const PaymentMethodsPage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [methodType, setMethodType] = useState('CARD');
  const [provider, setProvider] = useState('Visa');
  const [label, setLabel] = useState('');
  const [lastFourDigits, setLastFourDigits] = useState('');
  const [expiryMonth, setExpiryMonth] = useState('12');
  const [expiryYear, setExpiryYear] = useState('2028');
  const [isDefault, setIsDefault] = useState(true);

  const { data: list = [] } = useQuery({
    queryKey: ['payment-methods'],
    queryFn: async () => (await apiClient.get<ApiResponse<PaymentMethod[]>>('/payment-methods')).data.data,
  });

  const addMutation = useMutation({
    mutationFn: async () =>
      (
        await apiClient.post('/payment-methods', {
          methodType,
          provider,
          label,
          lastFourDigits,
          expiryMonth: methodType === 'CARD' ? Number(expiryMonth) : null,
          expiryYear: methodType === 'CARD' ? Number(expiryYear) : null,
          isDefault,
        })
      ).data,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['payment-methods'] });
      setOpen(false);
      setLabel('');
      setLastFourDigits('');
      showToast('Payment method added', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const removeMutation = useMutation({
    mutationFn: async (id: string) => apiClient.delete(`/payment-methods/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['payment-methods'] });
      showToast('Payment method removed', 'info');
    },
  });

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Payment Methods</h1>
          <p className="text-sm text-slate-500">Only masked identifiers are stored. Full card numbers and CVVs are never saved.</p>
        </div>
        <Button onClick={() => setOpen(true)}><Plus className="h-4 w-4" /> Add Method</Button>
      </div>

      {list.length === 0 ? (
        <EmptyState title="No payment methods" description="Add a masked card, bank account, or UPI reference." />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {list.map((pm) => (
            <Card key={pm.id} className="p-5 space-y-3">
              <div className="flex items-center justify-between">
                <span className="flex items-center gap-2 font-semibold text-slate-900 dark:text-white">
                  <CreditCard className="h-4 w-4 text-brand-600" /> {pm.label}
                </span>
                {pm.isDefault && <Badge variant="info">Default</Badge>}
              </div>
              <p className="font-mono text-sm text-slate-700 dark:text-slate-300">{pm.maskedIdentifier}</p>
              <div className="flex items-center justify-between text-xs text-slate-500">
                <span>{pm.provider} · {pm.methodType}</span>
                {pm.expiryMonth && pm.expiryYear && <span>Exp {pm.expiryMonth}/{pm.expiryYear}</span>}
              </div>
              <Button variant="ghost" size="sm" className="text-rose-600" onClick={() => removeMutation.mutate(pm.id)}>
                <Trash2 className="h-3.5 w-3.5" /> Remove
              </Button>
            </Card>
          ))}
        </div>
      )}

      <Modal open={open} onClose={() => setOpen(false)} title="Add Masked Payment Method">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            addMutation.mutate();
          }}
          className="space-y-4"
        >
          <Select
            label="Type"
            value={methodType}
            onChange={(e) => setMethodType(e.target.value)}
            options={[
              { value: 'CARD', label: 'Card (Last 4 digits only)' },
              { value: 'BANK_ACCOUNT', label: 'Bank Account (Last 4 digits only)' },
              { value: 'UPI', label: 'UPI Handle' },
            ]}
          />
          <Input label="Provider" value={provider} onChange={(e) => setProvider(e.target.value)} required />
          <Input label="Label" placeholder="Personal Visa" value={label} onChange={(e) => setLabel(e.target.value)} required />
          <Input
            label="Last 4 Digits"
            maxLength={4}
            pattern="\d{4}"
            placeholder="4242"
            value={lastFourDigits}
            onChange={(e) => setLastFourDigits(e.target.value)}
            required
          />
          {methodType === 'CARD' && (
            <div className="grid grid-cols-2 gap-3">
              <Input label="Expiry Month" type="number" min={1} max={12} value={expiryMonth} onChange={(e) => setExpiryMonth(e.target.value)} />
              <Input label="Expiry Year" type="number" min={2024} max={2050} value={expiryYear} onChange={(e) => setExpiryYear(e.target.value)} />
            </div>
          )}
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" checked={isDefault} onChange={(e) => setIsDefault(e.target.checked)} />
            Set as default payment method
          </label>
          <div className="flex justify-end gap-3">
            <Button variant="outline" onClick={() => setOpen(false)}>Cancel</Button>
            <Button type="submit" loading={addMutation.isPending}>Save Method</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
