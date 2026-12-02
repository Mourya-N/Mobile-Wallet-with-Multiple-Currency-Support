import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { KeyRound, Shield, Trash2 } from 'lucide-react';
import { apiClient, extractErrorMessage } from '../../services/apiClient';
import { ApiResponse, SessionItem, UserProfile } from '../../types/api';
import { SUPPORTED_CURRENCIES } from '../../config/brand';
import { formatDateTime } from '../../utils/format';
import { useAuth } from '../../app/AuthContext';
import { useToast } from '../../app/ToastContext';
import { Badge, Card } from '../../components/ui/Card';
import { Input } from '../../components/ui/Input';
import { Select } from '../../components/ui/Select';
import { Button } from '../../components/ui/Button';

export const SettingsPage: React.FC = () => {
  const { refreshUser } = useAuth();
  const { showToast } = useToast();
  const queryClient = useQueryClient();

  const { data: profile } = useQuery({
    queryKey: ['profile'],
    queryFn: async () => (await apiClient.get<ApiResponse<UserProfile>>('/users/me')).data.data,
  });

  const { data: sessions = [] } = useQuery({
    queryKey: ['sessions'],
    queryFn: async () => (await apiClient.get<ApiResponse<SessionItem[]>>('/auth/sessions')).data.data,
  });

  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [preferredCurrency, setPreferredCurrency] = useState('USD');
  const [themePreference, setThemePreference] = useState<'light' | 'dark'>('light');
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [mfaEnrollment, setMfaEnrollment] = useState<{ secret: string; otpAuthUri: string } | null>(null);
  const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null);
  const [totpCode, setTotpCode] = useState('');

  useEffect(() => {
    if (profile) {
      setFullName(profile.fullName);
      setPhoneNumber(profile.phoneNumber || '');
      setPreferredCurrency(profile.preferredCurrency);
      setThemePreference(profile.themePreference);
    }
  }, [profile]);

  const updateProfile = useMutation({
    mutationFn: async () => apiClient.put('/users/me', { fullName, phoneNumber }),
    onSuccess: async () => {
      await refreshUser();
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      showToast('Profile updated', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const updatePrefs = useMutation({
    mutationFn: async () =>
      apiClient.patch('/users/me/preferences', { preferredCurrency, themePreference }),
    onSuccess: async () => {
      await refreshUser();
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      showToast('Preferences saved', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const changePassword = useMutation({
    mutationFn: async () => apiClient.post('/users/me/password', { currentPassword, newPassword }),
    onSuccess: () => {
      setCurrentPassword('');
      setNewPassword('');
      showToast('Password updated', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const enrollMfa = useMutation({
    mutationFn: async () =>
      (await apiClient.post<ApiResponse<{ secret: string; otpAuthUri: string }>>('/auth/mfa/enroll')).data.data,
    onSuccess: (data) => setMfaEnrollment(data),
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const verifyMfa = useMutation({
    mutationFn: async () =>
      (await apiClient.post<ApiResponse<{ recoveryCodes: string[] }>>('/auth/mfa/verify', { code: totpCode })).data.data,
    onSuccess: async (data) => {
      setMfaEnrollment(null);
      setTotpCode('');
      setRecoveryCodes(data?.recoveryCodes || null);
      await refreshUser();
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      showToast('TOTP 2FA enabled! Save your recovery codes.', 'success');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const disableMfa = useMutation({
    mutationFn: async () => apiClient.post('/auth/mfa/disable', { code: totpCode }),
    onSuccess: async () => {
      setTotpCode('');
      await refreshUser();
      queryClient.invalidateQueries({ queryKey: ['profile'] });
      showToast('TOTP 2FA disabled', 'info');
    },
    onError: (err) => showToast(extractErrorMessage(err), 'error'),
  });

  const revokeSession = useMutation({
    mutationFn: async (id: string) => apiClient.delete(`/auth/sessions/${id}`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['sessions'] });
      showToast('Session revoked', 'info');
    },
  });

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Profile & Security Settings</h1>
        <p className="text-sm text-slate-500">Manage your identity, preferences, two-factor authentication, and active sessions.</p>
      </div>

      <div className="grid gap-6 md:grid-cols-2">
        <Card className="p-6 space-y-4">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Personal Information</h2>
          <Input label="Full Name" value={fullName} onChange={(e) => setFullName(e.target.value)} />
          <Input label="Phone Number" value={phoneNumber} onChange={(e) => setPhoneNumber(e.target.value)} />
          <Button onClick={() => updateProfile.mutate()} loading={updateProfile.isPending}>Save Profile</Button>
        </Card>

        <Card className="p-6 space-y-4">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Display & Currency Preferences</h2>
          <Select
            label="Preferred Portfolio Currency"
            value={preferredCurrency}
            onChange={(e) => setPreferredCurrency(e.target.value)}
            options={SUPPORTED_CURRENCIES.map((c) => ({ value: c, label: c }))}
          />
          <Select
            label="Theme"
            value={themePreference}
            onChange={(e) => setThemePreference(e.target.value as 'light' | 'dark')}
            options={[
              { value: 'light', label: 'Light (Default)' },
              { value: 'dark', label: 'Dark' },
            ]}
          />
          <Button onClick={() => updatePrefs.mutate()} loading={updatePrefs.isPending}>Save Preferences</Button>
        </Card>
      </div>

      <div className="grid gap-6 md:grid-cols-2">
        <Card className="p-6 space-y-4">
          <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
            <KeyRound className="h-4 w-4 text-brand-600" /> Change Password
          </h2>
          <Input label="Current Password" type="password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} />
          <Input label="New Password" type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} />
          <Button onClick={() => changePassword.mutate()} loading={changePassword.isPending}>Update Password</Button>
        </Card>

        <Card className="p-6 space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900 dark:text-white">
              <Shield className="h-4 w-4 text-brand-600" /> Two-Factor Authentication (TOTP)
            </h2>
            <Badge variant={profile?.mfaEnabled ? 'success' : 'neutral'}>
              {profile?.mfaEnabled ? 'Enabled' : 'Disabled'}
            </Badge>
          </div>

          {!profile?.mfaEnabled ? (
            !mfaEnrollment ? (
              <Button variant="outline" onClick={() => enrollMfa.mutate()} loading={enrollMfa.isPending}>
                Set Up Authenticator App
              </Button>
            ) : (
              <div className="space-y-3 text-xs">
                <p className="text-slate-600 dark:text-slate-300">Add this secret key to Google Authenticator or 1Password:</p>
                <p className="rounded bg-slate-100 p-2 font-mono font-semibold break-all dark:bg-slate-800">{mfaEnrollment.secret}</p>
                <Input label="6-Digit Verification Code" value={totpCode} onChange={(e) => setTotpCode(e.target.value)} maxLength={6} />
                <Button onClick={() => verifyMfa.mutate()} loading={verifyMfa.isPending}>Verify & Enable 2FA</Button>
              </div>
            )
          ) : (
            <div className="space-y-3">
              {recoveryCodes && (
                <div className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900 dark:border-amber-900 dark:bg-amber-950/40 dark:text-amber-200">
                  <p className="font-semibold">One-Time MFA Recovery Codes (save these securely now):</p>
                  <div className="mt-2 grid grid-cols-2 gap-1 font-mono">
                    {recoveryCodes.map((c) => <span key={c}>{c}</span>)}
                  </div>
                </div>
              )}
              <Input label="Enter 6-Digit Code to Disable 2FA" value={totpCode} onChange={(e) => setTotpCode(e.target.value)} maxLength={6} />
              <Button variant="danger" onClick={() => disableMfa.mutate()} loading={disableMfa.isPending}>Disable 2FA</Button>
            </div>
          )}
        </Card>
      </div>

      <Card className="p-6 space-y-4">
        <h2 className="text-base font-semibold text-slate-900 dark:text-white">Active Sessions</h2>
        <div className="divide-y divide-slate-100 dark:divide-slate-800">
          {sessions.map((s) => (
            <div key={s.id} className="flex items-center justify-between py-3 text-sm">
              <div>
                <p className="font-medium text-slate-900 dark:text-white truncate max-w-md">{s.userAgent || 'Unknown Browser'}</p>
                <p className="text-xs text-slate-500">IP: {s.ipAddress || '—'} · Created {formatDateTime(s.createdAt)}</p>
              </div>
              <Button variant="ghost" size="sm" onClick={() => revokeSession.mutate(s.id)}>
                <Trash2 className="h-4 w-4 text-rose-600" /> Revoke
              </Button>
            </div>
          ))}
        </div>
      </Card>
    </div>
  );
};
