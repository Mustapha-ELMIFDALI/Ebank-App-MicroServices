export type CreditStatus = 'PENDING' | 'ACCEPTED' | 'REFUSED';
export type Channel = 'ANGULAR' | 'TELEGRAM';
export type Decision = 'ACCEPTED' | 'REFUSED';

export interface CreditRequest {
  id: number;
  reference: string;
  clientId: string;
  clientName: string | null;
  clientEmail: string | null;
  amount: number;
  durationMonths: number;
  status: CreditStatus;
  channel: Channel;
  reason: string | null;
  decidedBy: string | null;
  createdAt: string;
  decidedAt: string | null;
}

export interface CreditStats {
  from: string | null;
  to: string | null;
  pending: number;
  accepted: number;
  refused: number;
  total: number;
  averageDecisionSeconds: number | null;
}

export interface Period {
  from?: string;
  to?: string;
  status?: CreditStatus | '';
}

export interface BankNotification {
  id: number;
  eventId: string;
  reference: string;
  status: CreditStatus;
  reason: string | null;
  message: string;
  createdAt: string;
  seen: boolean;
}

export const statusLabel: Record<CreditStatus, string> = { PENDING: 'Pending', ACCEPTED: 'Accepted', REFUSED: 'Refused' };
export const statusClass: Record<CreditStatus, string> = {
  PENDING: 'text-bg-warning',
  ACCEPTED: 'text-bg-success',
  REFUSED: 'text-bg-danger',
};
export const channelLabel: Record<Channel, string> = { ANGULAR: 'Web', TELEGRAM: 'Telegram' };

// 90 → "1 min 30 s", 93600 → "1 d 2 h"
export function durationLabel(seconds: number | null): string {
  if (seconds === null) return '—';
  if (seconds < 60) return `${seconds} s`;
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days) return hours ? `${days} d ${hours} h` : `${days} d`;
  if (hours) return minutes ? `${hours} h ${minutes} min` : `${hours} h`;
  const rest = seconds % 60;
  return rest ? `${minutes} min ${rest} s` : `${minutes} min`;
}

export interface TelegramLinkCode {
  code: string;
  expiresAt: string;
  botUsername: string;
}

export interface TelegramLinkStatus {
  linked: boolean;
  linkedAt: string | null;
  botUsername: string;
}
