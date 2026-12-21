export interface Account {
  id?: String;
  balance?: number;
  createdAt?: Date;
  type?: String;
  customerId?: number;
  customer?: {name: string} | null;
}
export type OperationType = 'DEBIT' | 'CREDIT';
export interface NewOperation {
  type: OperationType;
  amount: number;
  description: string;
}
export interface AccountOperation {
  id: number;
  type: OperationType;
  amount: number;
  description: string | null;
  date: string;
}
export enum RequestStatus {
  SUCCESS,
  ERROR
}
export interface AccountListState {
  accounts?: Account[],
  errorMessage?: String,
  status?: RequestStatus
}
