export const BRAND = {
  name: 'NOVAPAY',
  tagline: 'Global Multi-Currency Digital Wallet',
  supportEmail: 'support@novapay.dev',
  copyrightYear: 2026,
} as const;

export const SUPPORTED_CURRENCIES = ['USD', 'EUR', 'GBP', 'INR', 'JPY'] as const;
export type CurrencyCode = (typeof SUPPORTED_CURRENCIES)[number];

export const CURRENCY_META: Record<CurrencyCode, { symbol: string; name: string; decimals: number; flag: string }> = {
  USD: { symbol: '$', name: 'US Dollar', decimals: 2, flag: '🇺🇸' },
  EUR: { symbol: '€', name: 'Euro', decimals: 2, flag: '🇪🇺' },
  GBP: { symbol: '£', name: 'British Pound', decimals: 2, flag: '🇬🇧' },
  INR: { symbol: '₹', name: 'Indian Rupee', decimals: 2, flag: '🇮🇳' },
  JPY: { symbol: '¥', name: 'Japanese Yen', decimals: 0, flag: '🇯🇵' },
};
