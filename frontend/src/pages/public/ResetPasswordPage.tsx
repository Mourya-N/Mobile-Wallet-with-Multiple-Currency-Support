import React, { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Button } from '../../components/ui/Button';
import { apiClient, extractErrorMessage } from '../../services/apiClient';

const schema = z.object({
  token: z.string().min(1, 'Reset token is required'),
  newPassword: z.string().min(8, 'Password must be at least 8 characters'),
});

export const ResetPasswordPage: React.FC = () => {
  const [params] = useSearchParams();
  const [done, setDone] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema),
    defaultValues: { token: params.get('token') || '' },
  });

  const onSubmit = async (values: z.infer<typeof schema>) => {
    setError(null);
    try {
      await apiClient.post('/auth/reset-password', values);
      setDone(true);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  return (
    <div className="flex min-h-[calc(100vh-10rem)] items-center justify-center px-4 py-12">
      <Card className="w-full max-w-md p-8">
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Set a new password</h1>
        {error && <p className="mt-3 text-sm text-rose-600">{error}</p>}
        {done ? (
          <div className="mt-6 space-y-4">
            <div className="rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
              Your password has been reset successfully.
            </div>
            <Link to="/login" className="block text-center text-sm font-semibold text-brand-600 hover:underline">
              Sign in with your new password →
            </Link>
          </div>
        ) : (
          <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4">
            <Input label="Reset Token" error={errors.token?.message} {...register('token')} />
            <Input label="New Password" type="password" error={errors.newPassword?.message} {...register('newPassword')} />
            <Button type="submit" loading={isSubmitting} className="w-full">
              Reset Password
            </Button>
          </form>
        )}
      </Card>
    </div>
  );
};
