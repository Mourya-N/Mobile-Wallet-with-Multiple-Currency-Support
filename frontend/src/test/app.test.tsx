import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LandingPage } from '../pages/public/LandingPage';
import { LoginPage } from '../pages/public/LoginPage';
import { formatCurrency } from '../utils/format';

function renderWithProviders(ui: React.ReactElement) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>
  );
}

describe('NOVAPAY Frontend Suite', () => {
  it('formats currencies according to ISO decimal precision', () => {
    expect(formatCurrency(1234.5, 'USD')).toBe('$1,234.50');
    expect(formatCurrency(15000, 'JPY')).toBe('¥15,000');
    expect(formatCurrency(8345.25, 'INR')).toContain('8,345.25');
  });

  it('renders landing page with NOVAPAY value proposition', () => {
    renderWithProviders(<LandingPage />);
    expect(screen.getByText(/Double-Entry Ledger Architecture/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Create Free Account/i })).toBeInTheDocument();
  });

  it('validates login form inputs before submission', async () => {
    renderWithProviders(<LoginPage />);
    const submitBtn = screen.getByRole('button', { name: /Sign In/i });
    fireEvent.click(submitBtn);
    await waitFor(() => {
      expect(screen.getByText(/Enter a valid email address/i)).toBeInTheDocument();
      expect(screen.getByText(/Password is required/i)).toBeInTheDocument();
    });
  });

  it('fills development demo credentials when demo button clicked', () => {
    renderWithProviders(<LoginPage />);
    fireEvent.click(screen.getByRole('button', { name: /Fill Standard User/i }));
    const emailInput = screen.getByLabelText(/Email address/i) as HTMLInputElement;
    expect(emailInput.value).toBe('alex@novapay.dev');
  });
});
