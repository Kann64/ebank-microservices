import {inject, Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable} from 'rxjs';
import {Account, AccountOperation, NewOperation} from '../model/account.model';

@Injectable({
  providedIn: 'root',
})
export class AccountsService {
  private http = inject(HttpClient);
  private url = 'http://localhost:9999/EBANK-SERVICE/accounts';

  public find(id: string): Observable<Account> {
    return this.http.get<Account>(`${this.url}/${id}`);
  }

  /** Latest first. */
  public operations(id: string): Observable<AccountOperation[]> {
    return this.http.get<AccountOperation[]>(`${this.url}/${id}/operations`);
  }

  public record(id: string, operation: NewOperation): Observable<AccountOperation> {
    return this.http.post<AccountOperation>(`${this.url}/${id}/operations`, operation);
  }
}
