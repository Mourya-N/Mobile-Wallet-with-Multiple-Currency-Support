import React from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck } from 'lucide-react';
import { apiClient } from '../../services/apiClient';
import { ApiResponse, NotificationItem, PageResponse } from '../../types/api';
import { formatDateTime } from '../../utils/format';
import { Badge, Card } from '../../components/ui/Card';
import { Button } from '../../components/ui/Button';
import { EmptyState } from '../../components/ui/States';

export const NotificationsPage: React.FC = () => {
  const queryClient = useQueryClient();

  const { data } = useQuery({
    queryKey: ['notifications', 'all'],
    queryFn: async () => (await apiClient.get<ApiResponse<PageResponse<NotificationItem>>>('/notifications?page=0&size=50')).data.data,
  });

  const markRead = useMutation({
    mutationFn: async (id: string) => apiClient.post(`/notifications/${id}/read`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
      queryClient.invalidateQueries({ queryKey: ['unread-notifications'] });
    },
  });

  const markAllRead = useMutation({
    mutationFn: async () => apiClient.post('/notifications/read-all'),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['notifications'] });
      queryClient.invalidateQueries({ queryKey: ['unread-notifications'] });
    },
  });

  const list = data?.content || [];

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-slate-900 dark:text-white">Notifications</h1>
          <p className="text-sm text-slate-500">Transaction updates, payment confirmations, and security alerts.</p>
        </div>
        {list.some((n) => !n.read) && (
          <Button variant="outline" size="sm" onClick={() => markAllRead.mutate()}>
            <CheckCheck className="h-4 w-4" /> Mark All Read
          </Button>
        )}
      </div>

      {list.length === 0 ? (
        <EmptyState title="All caught up" description="You have no notifications right now." />
      ) : (
        <div className="space-y-3">
          {list.map((n) => (
            <Card key={n.id} className={`p-4 ${!n.read ? 'border-brand-300 bg-brand-50/30 dark:border-brand-800' : ''}`}>
              <div className="flex items-start justify-between gap-4">
                <div className="flex items-start gap-3">
                  <Bell className="mt-1 h-4 w-4 text-brand-600 shrink-0" />
                  <div>
                    <div className="flex items-center gap-2">
                      <p className="font-semibold text-slate-900 dark:text-white">{n.title}</p>
                      <Badge variant={n.read ? 'neutral' : 'info'}>{n.category}</Badge>
                    </div>
                    <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">{n.message}</p>
                    <p className="mt-1 text-xs text-slate-400">{formatDateTime(n.createdAt)}</p>
                  </div>
                </div>
                {!n.read && (
                  <Button variant="ghost" size="sm" onClick={() => markRead.mutate(n.id)}>
                    Mark read
                  </Button>
                )}
              </div>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
};
