import { Component , inject } from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {AsyncPipe, DecimalPipe} from '@angular/common';
import {RouterLink} from '@angular/router';
import {Account, AccountListState, RequestStatus} from '../model/account.model';
import {catchError, map, Observable, of} from 'rxjs';
import {LoadingService} from '../services/loading';


@Component({
  selector: 'app-accounts',
  imports: [
    AsyncPipe,
    DecimalPipe,
    RouterLink
  ],
  templateUrl: './accounts.html',
  styleUrl: './accounts.css',
})
export class Accounts {
  private http = inject(HttpClient);
  public loadService = inject(LoadingService);
  accounts$ : Observable<AccountListState> = this.http.get<Account[]>
  ("http://localhost:9999/EBANK-SERVICE/accounts")
    .pipe(
      map(resp => {
        return {
          accounts: resp, status: RequestStatus.SUCCESS
        }

      } ),
      catchError((err,caught) => {
        return of ({status: RequestStatus.ERROR , errorMessage: err.statusText})
      } )
    )
  protected readonly RequestStatus = RequestStatus;
}
