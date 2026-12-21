import {Component, inject, signal} from '@angular/core';
import {DatePipe, DecimalPipe} from '@angular/common';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {RouterLink} from '@angular/router';
import {CreditRequest} from '../../model/credit.model';
import {creditErrorMessage, CreditsService} from '../../services/credits';
import {CreditStatusBadge} from '../credit-status/credit-status';

@Component({
  selector: 'app-my-credits',
  imports: [DatePipe, DecimalPipe, RouterLink, CreditStatusBadge],
  templateUrl: './my-credits.html',
})
export class MyCredits {
  requests = signal<CreditRequest[] | null>(null);
  error = signal('');

  constructor() {
    inject(CreditsService).findMine().pipe(takeUntilDestroyed()).subscribe({
      next: requests => this.requests.set(requests),
      error: err => this.error.set(creditErrorMessage(err))
    });
  }
}
