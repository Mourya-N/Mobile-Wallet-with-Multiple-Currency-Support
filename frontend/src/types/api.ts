export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  errorCode?: string;
  timestamp: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface AuthUser {
  id: string;
  email: string;
  fullName: string;
  preferredCurrency: string;
  emailVerified: boolean;
  mfaEnabled: boolean;
  themePreference: 'light' | 'dark';
  roles: string[];
}

export interface AuthResponse {
  accessToken: string | null;
  expiresInSeconds: number;
  mfaRequired: boolean;
  user: AuthUser | null;
  devVerificationToken?: string;
}

export interface UserProfile extends AuthUser {
  phoneNumber?: string;
  status: string;
  profilePhotoUrl?: string;
  notifyTransactions: boolean;
  notifySecurity: boolean;
  createdAt: string;
}

export interface Wallet {
  id: string;
  userId: string;
  currency: string;
  symbol: string;
  availableBalance: number;
  pendingBalance: number;
  totalBalance: number;
  status: string;
  createdAt: string;
}

export interface FinancialTransaction {
  id: string;
  reference: string;
  type: 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER_OUT' | 'TRANSFER_IN' | 'EXCHANGE';
  status: 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED' | 'REVERSED';
  currency: string;
  amount: number;
  feeAmount: number;
  netAmount: number;
  targetCurrency?: string;
  targetAmount?: number;
  exchangeRate?: number;
  description?: string;
  journalTransactionId?: string;
  createdAt: string;
  updatedAt: string;
}

export interface DepositOrder {
  id: string;
  reference: string;
  currency: string;
  amount: number;
  feeAmount: number;
  provider: string;
  externalOrderId: string;
  externalPaymentId?: string;
  status: string;
  failureReason?: string;
  createdAt: string;
}

export interface Withdrawal {
  id: string;
  reference: string;
  currency: string;
  amount: number;
  feeAmount: number;
  totalDebit: number;
  destinationType: string;
  destinationMasked: string;
  status: string;
  failureReason?: string;
  createdAt: string;
}

export interface Transfer {
  id: string;
  reference: string;
  senderUserId: string;
  recipientUserId: string;
  recipientEmail: string;
  recipientName: string;
  currency: string;
  amount: number;
  feeAmount: number;
  description?: string;
  status: string;
  createdAt: string;
}

export interface ExchangeRate {
  baseCurrency: string;
  targetCurrency: string;
  rate: number;
  source: string;
  fetchedAt: string;
}

export interface ExchangeQuote {
  id: string;
  sourceCurrency: string;
  targetCurrency: string;
  sourceAmount: number;
  feeAmount: number;
  netSourceAmount: number;
  exchangeRate: number;
  targetAmount: number;
  rateSource: string;
  expiresAt: string;
  status: string;
}

export interface ExchangeConversion {
  id: string;
  reference: string;
  quoteId: string;
  sourceCurrency: string;
  targetCurrency: string;
  sourceAmount: number;
  feeAmount: number;
  exchangeRate: number;
  targetAmount: number;
  status: string;
  createdAt: string;
}

export interface Beneficiary {
  id: string;
  nickname: string;
  email: string;
  preferredCurrency: string;
  registeredUser: boolean;
  createdAt: string;
}

export interface PaymentMethod {
  id: string;
  methodType: string;
  provider: string;
  label: string;
  maskedIdentifier: string;
  expiryMonth?: number;
  expiryYear?: number;
  isDefault: boolean;
  createdAt: string;
}

export interface NotificationItem {
  id: string;
  category: string;
  title: string;
  message: string;
  read: boolean;
  referenceId?: string;
  createdAt: string;
}

export interface SessionItem {
  id: string;
  userAgent?: string;
  ipAddress?: string;
  createdAt: string;
  expiresAt: string;
}

export interface ReconciliationReport {
  balanced: boolean;
  totalJournalTransactions: number;
  imbalancedTransactionCount: number;
  negativeUserAccountCount: number;
  discrepancies: string[];
  checkedAt: string;
}

export interface AuditLogItem {
  id: string;
  actorUserId?: string;
  actorEmail?: string;
  action: string;
  targetType?: string;
  targetId?: string;
  details?: string;
  status: string;
  createdAt: string;
}

export interface SystemConfigItem {
  configKey: string;
  configValue: string;
  description?: string;
  updatedAt: string;
}
