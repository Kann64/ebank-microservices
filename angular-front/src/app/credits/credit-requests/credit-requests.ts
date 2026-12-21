import {Component, inject, signal} from '@angular/core';
import {DatePipe, DecimalPipe} from '@angular/common';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule} from '@angular/forms';
import {catchError, EMPTY, Subject, switchMap} from 'rxjs';
import {CreditRequest, CreditStatus, Decision} from '../../model/credit.model';
import {creditErrorMessage, CreditsService} from '../../services/credits';
import {CreditStatusBadge} from '../credit-status/credit-status';

@Component({
  selector: 'app-credit-requests',
  imports: [DatePipe, DecimalPipe, FormsModule, CreditStatusBadge],
  templateUrl: './credit-requests.html',
})
export class CreditRequests {
  private credits = inject(CreditsService);
  private reload$ = new Subject<void>();

  status = signal<CreditStatus | ''>('PENDING');
  requests = signal<CreditRequest[] | null>(null);
  loadError = signal('');

  /** Reference of the request being reviewed; one at a time. */
  reviewed = signal('');
  reason = signal('');
  sending = signal(false);
  decisionError = signal('');
  lastDecision = signal<CreditRequest | null>(null);

  constructor() {
    // switchMap drops the answer of a filter the adviser has already changed
    this.reload$.pipe(
      switchMap(() => this.credits.findAll(this.status()).pipe(
        catchError(err => {
          this.requests.set(null);
          this.loadError.set(creditErrorMessage(err));
          return EMPTY;
        })
      )),
      takeUntilDestroyed()
    ).subscribe(requests => {
      this.loadError.set('');
      this.requests.set(requests);
    });
    this.reload$.next();
  }

  protected filter(status: CreditStatus | '') {
    this.status.set(status);
    this.closeReview();
    this.lastDecision.set(null);
    this.reload$.next();
  }

  protected review(reference: string) {
    this.reviewed.set(reference);
    this.reason.set('');
    this.decisionError.set('');
    this.lastDecision.set(null);
  }

  protected closeReview() {
    this.reviewed.set('');
    this.decisionError.set('');
  }

  protected decide(decision: Decision) {
    const reason = this.reason().trim();
    if (!reason || this.sending()) {
      return;
    }
    this.sending.set(true);
    this.credits.decide(this.reviewed(), decision, reason).subscribe({
      next: request => {
        this.sending.set(false);
        this.lastDecision.set(request);
        this.closeReview();
        this.reload$.next();
      },
      error: err => {
        this.sending.set(false);
        this.decisionError.set(creditErrorMessage(err));
        if (err.status === 409) {
          // Someone else decided first: show the list as it is now
          this.loadError.set('');
          this.reload$.next();
        }
      }
    });
  }
}
