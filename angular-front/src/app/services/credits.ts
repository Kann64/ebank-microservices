import {inject, Injectable} from '@angular/core';
import {HttpClient, HttpErrorResponse} from '@angular/common/http';
import {Observable} from 'rxjs';
import {CreditApplication, CreditRequest, CreditStats, CreditStatus, Decision} from '../model/credit.model';

@Injectable({
  providedIn: 'root',
})
export class CreditsService {
  private http = inject(HttpClient);
  private url = 'http://localhost:9999/CREDIT-SERVICE/credits';

  public submit(application: CreditApplication): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(this.url, application);
  }

  public findMine(): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(this.url + '/mine');
  }

  public findAll(status: CreditStatus | ''): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(this.url, {params: status ? {status} : {}});
  }

  public decide(reference: string, decision: Decision, reason: string): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(`${this.url}/${reference}/decision`, {decision, reason});
  }

  /** Days as yyyy-MM-dd, both included; an empty string leaves that side open. */
  public stats(from: string, to: string): Observable<CreditStats> {
    return this.http.get<CreditStats>(this.url + '/stats', {
      params: {...(from && {from}), ...(to && {to})}
    });
  }
}

/** credit-service explains its refusals in "detail"; the other failures get a readable message. */
export function creditErrorMessage(err: HttpErrorResponse): string {
  if (err.status === 401) {
    return 'Your session has expired. Please log in again.';
  }
  if (err.status === 0 || err.status >= 500) {
    return 'The credit service is unavailable. Please try again in a moment.';
  }
  return err.error?.detail ?? 'Something went wrong. Please try again.';
}
