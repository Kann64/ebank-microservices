export interface Account {
  id?: String;
  balance?: number;
  createdAt?: Date;
  type?: String;
  customerId?: number;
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
