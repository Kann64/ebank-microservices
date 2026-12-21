export type CreditStatus = 'PENDING' | 'ACCEPTED' | 'REFUSED';
export type Decision = 'ACCEPTED' | 'REFUSED';

export interface CreditApplication {
  amount: number;
  durationMonths: number;
}

export interface CreditRequest extends CreditApplication {
  reference: string;
  customerName: string;
  channel: 'ANGULAR' | 'TELEGRAM';
  status: CreditStatus;
  createdAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
}

export interface CreditStats {
  pending: number;
  accepted: number;
  refused: number;
  /** null when no request of the period has been decided */
  averageDecisionSeconds: number | null;
}

/** Same limits as credit-service, which has the final word. */
export const CREDIT_LIMITS = {
  minAmount: 1000,
  maxAmount: 1000000,
  minMonths: 6,
  maxMonths: 360
};
