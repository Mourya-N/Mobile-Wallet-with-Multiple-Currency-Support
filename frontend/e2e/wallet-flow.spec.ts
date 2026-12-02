import { test, expect } from '@playwright/test';

test('complete multi-currency wallet lifecycle', async ({ page }) => {
  const uniqueEmail = `e2e.${Date.now()}@novapay.dev`;

  // 1. Register a user
  await page.goto('/register');
  await page.getByLabel('Full name').fill('E2E Tester');
  await page.getByLabel('Email address').fill(uniqueEmail);
  await page.getByLabel('Password').fill('E2eStrongPass1!');
  await page.getByRole('button', { name: 'Create Account' }).click();

  await expect(page).toHaveURL(/\/app\/dashboard/);

  // 2. View wallets
  await page.goto('/app/wallets');
  await expect(page.getByText('USD')).toBeVisible();

  // 3. Deposit funds in development mode
  await page.goto('/app/deposit');
  await page.getByRole('button', { name: 'Create Deposit Order' }).click();
  await page.getByRole('button', { name: 'Complete Simulated Sandbox Payment' }).click();
  await expect(page.getByText(/Funds credited to your USD wallet/i)).toBeVisible();

  // 4. Transfer funds to demo user alex@novapay.dev
  await page.goto('/app/send');
  await page.getByLabel('Recipient Email').fill('alex@novapay.dev');
  await page.getByLabel('Amount').fill('50');
  await page.getByRole('button', { name: 'Review Transfer' }).click();
  await page.getByRole('button', { name: 'Confirm & Send' }).click();
  await expect(page.getByText('Transfer Sent')).toBeVisible();

  // 5. Convert currency USD -> EUR
  await page.goto('/app/exchange');
  await page.getByRole('button', { name: 'Get Live Exchange Quote' }).click();
  await page.getByRole('button', { name: 'Confirm & Convert' }).click();
  await expect(page.getByText('Conversion Completed')).toBeVisible();

  // 6. Withdraw funds
  await page.goto('/app/withdraw');
  await page.getByLabel('Amount').fill('25');
  await page.getByRole('button', { name: 'Review Withdrawal' }).click();
  await page.getByRole('button', { name: 'Confirm Withdrawal' }).click();

  // 7. View transaction history
  await page.goto('/app/transactions');
  await expect(page.getByText('DEPOSIT')).toBeVisible();

  // 8. Log out
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
});
