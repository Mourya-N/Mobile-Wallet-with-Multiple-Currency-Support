import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Button } from '../../components/ui/Button';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse } from '../../types/api';

const schema = z.object({ email: z.string().email('Enter a valid email address') });

export const ForgotPasswordPage: React.FC = () => {
  const [submitted, setSubmitted] = useState(false);
  const [devToken, setDevToken] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema),
  });

  const onSubmit = async (values: z.infer<typeof schema>) => {
    setError(null);
    try {
      const res = await apiClient.post<ApiResponse<{ devResetToken?: string }>>('/auth/forgot-password', values);
      setSubmitted(true);
      if (res.data.data?.devResetToken) {
        setDevToken(res.data.data.devResetToken);
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  return (
    <div className="flex min-h-[calc(100vh-10rem)] items-center justify-center px-4 py-12">
      <Card className="w-full max-w-md p-8">
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Reset your password</h1>
        <p className="mt-1 text-sm text-slate-500">Enter your email to receive a password reset token.</p>

        {error && <p className="mt-4 text-sm text-rose-600">{error}</p>}

        {submitted ? (
          <div className="mt-6 space-y-4">
            <div className="rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
              If an account exists for that email, reset instructions have been issued.
            </div>
            {devToken && (
              <div className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900 break-all">
                <p className="font-semibold">Development Reset Token:</p>
                <p className="mt-1 font-mono">{devToken}</p>
                <Link to={`/reset-password?token=${encodeURIComponent(devToken)}`} className="mt-2 inline-block font-semibold text-brand-700 underline">
                  Proceed to Reset Password →
                </Link>
              </div>
            )}
          </div>
        ) : (
          <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4">
            <Input label="Email address" type="email" error={errors.email?.message} {...register('email')} />
            <Button type="submit" loading={isSubmitting} className="w-full">
              Send Reset Instructions
            </Button>
          </form>
        )}

        <p className="mt-6 text-center text-sm">
          <Link to="/login" className="text-brand-600 hover:underline">Back to sign in</Link>
        </p>
      </Card>
    </div>
  );
};
