import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { Plus, Send, Trash2 } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, Beneficiary } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { EmptyState } from '../../components/ui/States';
import { useToast } from '../../app/ToastContext';

export const BeneficiariesPage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Beneficiary | null>(null);
  const [nickname, setNickname] = useState('');
  const [email, setEmail] = useState('');
  const [preferredCurrency, setPreferredCurrency] = useState('USD');

  const { data: list = [] } = useQuery({
    queryKey: ['beneficiaries', search],
    queryFn: async () =>
      (await apiClient.get<ApiResponse<Beneficiary[]>>(`/beneficiaries?search=${encodeURIComponent(search)}`)).data.data,
  });

  const saveMutation = useMutation({
    mutationFn: async () => {
      if (editing) {
        return (await apiClient.put(`/beneficiaries/${editing.id}`, { nickname, email, preferredCurrency })).data;
      }
      return (await apiClient.post('/beneficiaries', { nickname, email, preferredCurrency })).data;
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['beneficiaries'] });
      setModalOpen(false);
      setEditing(null);
      showToast('Beneficiary saved', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const deleteMutation = useMutation({
    mutationFn: async (id: string) => apiClient.delete(`/beneficiaries/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['beneficiaries'] });
      showToast('Beneficiary removed', 'info');
    },
  });

  const openNew = () => {
    setEditing(null);
    setNickname('');
    setEmail('');
    setPreferredCurrency('USD');
    setModalOpen(true);
  };

  const openEdit = (b: Beneficiary) => {
    setEditing(b);
    setNickname(b.nickname);
    setEmail(b.email);
    setPreferredCurrency(b.preferredCurrency);
    setModalOpen(true);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Beneficiaries</h1>
          <p className="text-sm text-slate-500">Manage trusted recipients for quick transfers.</p>
        </div>
        <Button onClick={openNew}><Plus className="h-4 w-4" /> Add Beneficiary</Button>
      </div>

      <Input placeholder="Search beneficiaries by name or email..." value={search} onChange={(e) => setSearch(e.target.value)} />

      {list.length === 0 ? (
        <EmptyState title="No beneficiaries yet" description="Save frequent recipients for one-click transfers." />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {list.map((b) => (
            <Card key={b.id} className="flex flex-col justify-between p-5">
              <div>
                <p className="font-semibold text-slate-900 dark:text-white">{b.nickname}</p>
                <p className="text-sm text-slate-500">{b.email}</p>
                <p className="mt-2 text-xs text-slate-400">Preferred: {b.preferredCurrency}</p>
              </div>
              <div className="mt-4 flex items-center gap-2">
                <Link
                  to={`/app/send?to=${encodeURIComponent(b.email)}&currency=${b.preferredCurrency}`}
                  className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg bg-brand-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-brand-700"
                >
                  <Send className="h-3.5 w-3.5" /> Send
                </Link>
                <Button variant="outline" size="sm" onClick={() => openEdit(b)}>Edit</Button>
                <Button variant="ghost" size="sm" aria-label="Delete beneficiary" onClick={() => deleteMutation.mutate(b.id)}>
                  <Trash2 className="h-4 w-4 text-rose-500" />
                </Button>
              </div>
            </Card>
          ))}
        </div>
      )}

      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title={editing ? 'Edit Beneficiary' : 'Add Beneficiary'}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            saveMutation.mutate();
          }}
          className="space-y-4"
        >
          <Input label="Nickname" value={nickname} onChange={(e) => setNickname(e.target.value)} required />
          <Input label="Email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          <Select
            label="Preferred Currency"
            value={preferredCurrency}
            onChange={(e) => setPreferredCurrency(e.target.value)}
            options={SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))}
          />
          <div className="flex justify-end gap-3">
            <Button variant="outline" onClick={() => setModalOpen(false)}>Cancel</Button>
            <Button type="submit" loading={saveMutation.isPending}>Save</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
