import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';
import { Card } from '../../components/ui/Card';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, AuthResponse } from '../../types/api';
import { useAuth } from '../../app/AuthContext';
import { useToast } from '../../app/ToastContext';
import { BRAND, SUPPORTED_CURRENCIES } from '../../config/brand';

const registerSchema = z.object({
  fullName: z.string().min(2, 'Full name must be at least 2 characters'),
  email: z.string().email('Enter a valid email address'),
  phoneNumber: z.string().optional(),
  preferredCurrency: z.enum(SUPPORTED_CURRENCIES),
  password: z.string().min(8, 'Password must be at least 8 characters'),
});

type RegisterForm = z.infer<typeof registerSchema>;

export const RegisterPage: React.FC = () => {
  const { setSession } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<RegisterForm>({
    resolver: zodResolver(registerSchema),
    defaultValues: { preferredCurrency: 'USD' },
  });

  const onSubmit = async (values: RegisterForm) => {
    setServerError(null);
    try {
      const res = await apiClient.post<ApiResponse<AuthResponse>>('/auth/register', values);
      setSession(res.data.data);
      showToast('Account created! Welcome to ' + BRAND.name, 'success');
      navigate('/app/dashboard');
    } catch (err) {
      setServerError(extractErrorMessage(err, 'Registration failed'));
    }
  };

  return (
    <div className="flex min-h-[calc(100vh-10rem)] items-center justify-center px-4 py-12">
      <Card className="w-full max-w-md p-8">
        <div className="mb-6 text-center">
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Create your {BRAND.name} account</h1>
          <p className="mt-1 text-sm text-slate-500">Start holding and converting global currencies</p>
        </div>

        {serverError && (
          <div role="alert" className="mb-4 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-300">
            {serverError}
          </div>
        )}

        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4" noValidate>
          <Input
            label="Full name"
            placeholder="Alex Mercer"
            error={errors.fullName?.message}
            {...register('fullName')}
          />
          <Input
            label="Email address"
            type="email"
            placeholder="alex@example.com"
            error={errors.email?.message}
            {...register('email')}
          />
          <Input
            label="Phone number (optional)"
            placeholder="+1 555 010 9900"
            error={errors.phoneNumber?.message}
            {...register('phoneNumber')}
          />
          <Select
            label="Primary wallet currency"
            options={SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))}
            error={errors.preferredCurrency?.message}
            {...register('preferredCurrency')}
          />
          <Input
            label="Password"
            type="password"
            placeholder="Minimum 8 characters"
            error={errors.password?.message}
            {...register('password')}
          />

          <Button type="submit" loading={isSubmitting} className="w-full">
            Create Account
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-slate-600 dark:text-slate-400">
          Already have an account?{' '}
          <Link to="/login" className="font-semibold text-brand-600 hover:underline">
            Sign in
          </Link>
        </p>
      </Card>
    </div>
  );
};
