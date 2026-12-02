import React, { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Button } from '../../components/ui/Button';
import { apiClient, extractErrorMessage } from '../../services/apiClient';

export const VerifyEmailPage: React.FC = () => {
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') || '');
  const [verified, setVerified] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      await apiClient.post('/auth/verify-email', { token });
      setVerified(true);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex min-h-[calc(100vh-10rem)] items-center justify-center px-4 py-12">
      <Card className="w-full max-w-md p-8">
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Verify your email</h1>
        {error && <p className="mt-3 text-sm text-rose-600">{error}</p>}
        {verified ? (
          <div className="mt-6 space-y-4">
            <div className="rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
              Email verified successfully!
            </div>
            <Link to="/app/dashboard" className="block text-center text-sm font-semibold text-brand-600 hover:underline">
              Go to Dashboard →
            </Link>
          </div>
        ) : (
          <form onSubmit={handleVerify} className="mt-6 space-y-4">
            <Input
              label="Verification Token"
              value={token}
              onChange={(e) => setToken(e.target.value)}
              placeholder="Paste verification token"
              required
            />
            <Button type="submit" loading={loading} className="w-full">
              Verify Email
            </Button>
          </form>
        )}
      </Card>
    </div>
  );
};
