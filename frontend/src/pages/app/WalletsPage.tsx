import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Wallet as WalletIcon } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, Wallet } from '../../types/api';
import { CURRENCY_META, CurrencyCode, SUPPORTED_CURRENCIES } from '../../config/brand';
import { formatCurrency, formatDateTime } from '../../utils/format';
import { Badge, Card } from '../../components/ui/Card';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { Select } from '../../components/ui/Select';
import { Skeleton } from '../../components/ui/States';
import { useToast } from '../../app/ToastContext';

export const WalletsPage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [selectedCurrency, setSelectedCurrency] = useState<string>('EUR');
  const [detailWallet, setDetailWallet] = useState<Wallet | null>(null);

  const { data: wallets = [], isLoading } = useQuery({
    queryKey: ['wallets'],
    queryFn: async () => (await apiClient.get<ApiResponse<Wallet[]>>('/wallets')).data.data,
  });

  const createMutation = useMutation({
    mutationFn: async (currency: string) =>
      (await apiClient.post<ApiResponse<Wallet>>('/wallets', { currency })).data.data,
    onSuccess: (w) => {
      queryClient.invalidateQueries({ queryKey: ['wallets'] });
      showToast(`${w.currency} wallet is active`, 'success');
      setCreateOpen(false);
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const missingCurrencies = SUPPORTED_CURRENCIES.filter((c) => !wallets.some((w) => w.currency === c));

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Multi-Currency Wallets</h1>
          <p className="text-sm text-slate-500">All balances are computed directly from immutable double-entry ledger accounts.</p>
        </div>
        {missingCurrencies.length > 0 && (
          <Button onClick={() => { setSelectedCurrency(missingCurrencies[0]); setCreateOpen(true); }}>
            <Plus className="h-4 w-4" /> Activate Wallet
          </Button>
        )}
      </div>

      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <Skeleton className="h-44" />
          <Skeleton className="h-44" />
        </div>
      ) : (
        <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {wallets.map((w) => {
            const meta = CURRENCY_META[w.currency as CurrencyCode];
            return (
              <Card key={w.id} className="flex flex-col justify-between p-6">
                <div>
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <span className="text-xl">{meta?.flag}</span>
                      <div>
                        <p className="font-semibold text-slate-900 dark:text-white">{w.currency}</p>
                        <p className="text-xs text-slate-500">{meta?.name}</p>
                      </div>
                    </div>
                    <Badge variant="success">{w.status}</Badge>
                  </div>

                  <div className="mt-5 space-y-2">
                    <div>
                      <p className="text-xs text-slate-500">Available balance</p>
                      <p className="text-2xl font-bold tabular-nums text-slate-900 dark:text-white">
                        {formatCurrency(w.availableBalance, w.currency)}
                      </p>
                    </div>
                    <div className="flex justify-between text-xs text-slate-500 pt-1">
                      <span>Pending balance</span>
                      <span className="font-medium tabular-nums">{formatCurrency(w.pendingBalance, w.currency)}</span>
                    </div>
                  </div>
                </div>

                <Button variant="outline" size="sm" className="mt-5 w-full" onClick={() => setDetailWallet(w)}>
                  <WalletIcon className="h-3.5 w-3.5" /> View Ledger Details
                </Button>
              </Card>
            );
          })}
        </div>
      )}

      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Activate Currency Wallet">
        <div className="space-y-4">
          <Select
            label="Select Currency"
            value={selectedCurrency}
            onChange={(e) => setSelectedCurrency(e.target.value)}
            options={missingCurrencies.map((c) => ({ value: c, label: `${c} — ${CURRENCY_META[c].name}` }))}
          />
          <div className="flex justify-end gap-3">
            <Button variant="outline" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button loading={createMutation.isPending} onClick={() => createMutation.mutate(selectedCurrency)}>
              Activate Wallet
            </Button>
          </div>
        </div>
      </Modal>

      <Modal open={!!detailWallet} onClose={() => setDetailWallet(null)} title={`${detailWallet?.currency || ''} Wallet Details`}>
        {detailWallet && (
          <div className="space-y-3 text-sm">
            <div className="flex justify-between py-1 border-b border-slate-100 dark:border-slate-800">
              <span className="text-slate-500">Wallet ID</span>
              <span className="font-mono text-xs">{detailWallet.id}</span>
            </div>
            <div className="flex justify-between py-1 border-b border-slate-100 dark:border-slate-800">
              <span className="text-slate-500">Available Balance</span>
              <span className="font-semibold tabular-nums">{formatCurrency(detailWallet.availableBalance, detailWallet.currency)}</span>
            </div>
            <div className="flex justify-between py-1 border-b border-slate-100 dark:border-slate-800">
              <span className="text-slate-500">Pending Balance</span>
              <span className="font-semibold tabular-nums">{formatCurrency(detailWallet.pendingBalance, detailWallet.currency)}</span>
            </div>
            <div className="flex justify-between py-1 border-b border-slate-100 dark:border-slate-800">
              <span className="text-slate-500">Total Balance</span>
              <span className="font-semibold tabular-nums">{formatCurrency(detailWallet.totalBalance, detailWallet.currency)}</span>
            </div>
            <div className="flex justify-between py-1">
              <span className="text-slate-500">Created</span>
              <span>{formatDateTime(detailWallet.createdAt)}</span>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};
