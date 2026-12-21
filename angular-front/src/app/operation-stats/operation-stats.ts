import {Component, computed, inject, signal} from '@angular/core';
import {DatePipe, DecimalPipe} from '@angular/common';
import {takeUntilDestroyed, toObservable} from '@angular/core/rxjs-interop';
import {FormsModule} from '@angular/forms';
import {RouterLink} from '@angular/router';
import {catchError, EMPTY, exhaustMap, map, switchMap, timer} from 'rxjs';
import {OperationStats, OperationStatsService, StatsPeriod} from '../services/operation-stats';
import {apiErrorMessage} from '../services/api-error';
import {AmountsChart} from './amounts-chart/amounts-chart';

const REFRESH_EVERY_MS = 2000;

@Component({
  selector: 'app-operation-stats',
  imports: [DatePipe, DecimalPipe, FormsModule, RouterLink, AmountsChart],
  templateUrl: './operation-stats.html',
})
export class OperationStatsPage {
  private service = inject(OperationStatsService);

  filter = signal<{period: StatsPeriod, accountId: string}>({period: 'LAST_24_HOURS', accountId: ''});
  /** The last answer, with the period it is about */
  result = signal<{stats: OperationStats, period: StatsPeriod} | null>(null);
  updatedAt = signal<Date | null>(null);
  error = signal('');

  /** Keeps the selected account in the list, also when it has no operation in the period. */
  accountIds = computed(() => {
    const ids = this.result()?.stats.accounts.map(a => a.accountId) ?? [];
    const selected = this.filter().accountId;
    return (selected && !ids.includes(selected) ? [...ids, selected] : ids).sort();
  });

  constructor() {
    toObservable(this.filter).pipe(
      switchMap(({period, accountId}) => timer(0, REFRESH_EVERY_MS).pipe(
        // A slow answer is waited for instead of piling up requests
        exhaustMap(() => this.service.find(period, accountId).pipe(
          map(stats => ({stats, period})),
          catchError(err => {
            this.error.set(apiErrorMessage(err, 'analytics service'));
            return EMPTY;
          })
        ))
      )),
      takeUntilDestroyed()
    ).subscribe(result => {
      this.error.set('');
      this.updatedAt.set(new Date());
      this.result.set(result);
    });
  }

  protected setPeriod(period: StatsPeriod) {
    this.filter.update(filter => ({...filter, period}));
  }

  protected setAccount(accountId: string) {
    this.filter.update(filter => ({...filter, accountId}));
  }
}
