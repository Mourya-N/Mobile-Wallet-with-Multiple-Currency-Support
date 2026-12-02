import React, { useEffect, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Clock, RefreshCw } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, ExchangeConversion, ExchangeQuote } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { formatCurrency, newIdempotencyKey } from '../../utils/format';
import { Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { useToast } from '../../app/ToastContext';

export const ExchangePage: React.FC = () => {
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const [sourceCurrency, setSourceCurrency] = useState('USD');
  const [targetCurrency, setTargetCurrency] = useState('EUR');
  const [sourceAmount, setSourceAmount] = useState('100');
  const [quote, setQuote] = useState<ExchangeQuote | null>(null);
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [conversion, setConversion] = useState<ExchangeConversion | null>(null);
  const [idemKey, setIdemKey] = useState(() => newIdempotencyKey());

  useEffect(() => {
    if (!quote) return;
    const updateCountdown = () => {
      const diff = Math.max(0, Math.floor((new Date(quote.expiresAt).getTime() - Date.now()) / 1000));
      setSecondsLeft(diff);
    };
    updateCountdown();
    const timer = setInterval(updateCountdown, 1000);
    return () => clearInterval(timer);
  }, [quote]);

  const quoteMutation = useMutation({
    mutationFn: async () =>
      (
        await apiClient.post<ApiResponse<ExchangeQuote>>('/exchange/quotes', {
          sourceCurrency,
          targetCurrency,
          sourceAmount: Number(sourceAmount),
        })
      ).data.data,
    onSuccess: (q) => {
      setQuote(q);
      setConversion(null);
      setIdemKey(newIdempotencyKey());
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const convertMutation = useMutation({
    mutationFn: async (quoteId: string) =>
      (
        await apiClient.post<ApiResponse<ExchangeConversion>>(
          '/exchange/convert',
          { quoteId },
          { headers: { 'Idempotency-Key': idemKey } }
        )
      ).data.data,
    onSuccess: (conv) => {
      setConversion(conv);
      setQuote(null);
      queryClient.invalidateQueries({ queryKey: ['wallets'] });
      queryClient.invalidateQueries({ queryKey: ['transactions'] });
      showToast('Currency conversion completed!', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Currency Exchange</h1>
        <p className="text-sm text-slate-500">Lock in a real-time conversion quote with transparent fees before converting.</p>
      </div>

      {conversion ? (
        <Card className="p-8 text-center space-y-4">
          <CheckCircle2 className="mx-auto h-12 w-12 text-emerald-600" />
          <h2 className="text-xl font-bold text-slate-900 dark:text-white">Conversion Completed</h2>
          <p className="text-sm text-slate-500 font-mono">{conversion.reference}</p>
          <p className="text-lg font-semibold text-slate-900 dark:text-white">
            {formatCurrency(conversion.sourceAmount, conversion.sourceCurrency)} →{' '}
            {formatCurrency(conversion.targetAmount, conversion.targetCurrency)}
          </p>
          <p className="text-xs text-slate-500">
            Rate: 1 {conversion.sourceCurrency} = {Number(conversion.exchangeRate).toFixed(4)} {conversion.targetCurrency} · Fee: {formatCurrency(conversion.feeAmount, conversion.sourceCurrency)}
          </p>
          <Button onClick={() => setConversion(null)}>New Conversion</Button>
        </Card>
      ) : (
        <Card className="p-6 space-y-5">
          <form
            onSubmit={(e) => {
              e.preventDefault();
              quoteMutation.mutate();
            }}
            className="space-y-4"
          >
            <div className="grid gap-4 sm:grid-cols-3">
              <Select
                label="From"
                value={sourceCurrency}
                onChange={(e) => { setSourceCurrency(e.target.value); setQuote(null); }}
                options={SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))}
              />
              <Select
                label="To"
                value={targetCurrency}
                onChange={(e) => { setTargetCurrency(e.target.value); setQuote(null); }}
                options={SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))}
              />
              <Input
                label="Amount"
                type="number"
                step="0.01"
                min="0.01"
                value={sourceAmount}
                onChange={(e) => { setSourceAmount(e.target.value); setQuote(null); }}
                required
              />
            </div>

            <Button type="submit" variant="outline" loading={quoteMutation.isPending} className="w-full">
              <RefreshCw className="h-4 w-4" /> Get Live Exchange Quote
            </Button>
          </form>

          {quote && (
            <div className="rounded-xl border border-brand-200 bg-brand-50/50 p-5 space-y-3 dark:border-brand-900 dark:bg-brand-950/30">
              <div className="flex items-center justify-between text-xs font-medium">
                <span className="text-slate-600 dark:text-slate-300">Rate Source: {quote.rateSource}</span>
                <span className={`flex items-center gap-1 font-mono ${secondsLeft === 0 ? 'text-rose-600' : 'text-brand-700 dark:text-brand-300'}`}>
                  <Clock className="h-3.5 w-3.5" />
                  {secondsLeft > 0 ? `Expires in ${secondsLeft}s` : 'Quote Expired'}
                </span>
              </div>

              <div className="space-y-1.5 text-sm">
                <div className="flex justify-between">
                  <span className="text-slate-500">Exchange Rate</span>
                  <span className="font-mono font-medium">
                    1 {quote.sourceCurrency} = {Number(quote.exchangeRate).toFixed(4)} {quote.targetCurrency}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">Conversion Fee (0.50%)</span>
                  <span className="font-mono">{formatCurrency(quote.feeAmount, quote.sourceCurrency)}</span>
                </div>
                <div className="flex justify-between border-t border-brand-200/70 pt-2 text-base font-bold text-slate-900 dark:border-brand-800 dark:text-white">
                  <span>You Receive</span>
                  <span className="tabular-nums">{formatCurrency(quote.targetAmount, quote.targetCurrency)}</span>
                </div>
              </div>

              <Button
                className="w-full"
                disabled={secondsLeft === 0}
                loading={convertMutation.isPending}
                onClick={() => convertMutation.mutate(quote.id)}
              >
                {secondsLeft === 0 ? 'Quote Expired — Request New Quote' : 'Confirm & Convert'}
              </Button>
            </div>
          )}
        </Card>
      )}
    </div>
  );
};
