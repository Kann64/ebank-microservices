import {inject, Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Observable} from 'rxjs';

export type StatsPeriod = 'LAST_24_HOURS' | 'LAST_7_DAYS' | 'LAST_30_DAYS';

export interface OperationTotals {
  operations: number;
  debits: number;
  credits: number;
}

export interface StatsStep {
  /** Start of the hour (24 hours) or of the day (7 and 30 days) */
  start: string;
  stats: OperationTotals;
}

export interface OperationStats {
  total: OperationTotals;
  steps: StatsStep[];
  accounts: {accountId: string, stats: OperationTotals}[];
}

@Injectable({
  providedIn: 'root',
})
export class OperationStatsService {
  private http = inject(HttpClient);

  /** Up to now. accountId only limits the total and the steps; empty for all accounts. */
  public find(period: StatsPeriod, accountId: string): Observable<OperationStats> {
    return this.http.get<OperationStats>('http://localhost:9999/ANALYTICS-SERVICE/operation-stats', {
      params: {starts: stepStarts(period, new Date()).map(d => d.toISOString()).join(','), ...(accountId && {accountId})}
    });
  }
}

/** Start of each hour or day of the period in the user's time zone, the current one last. */
export function stepStarts(period: StatsPeriod, now: Date): Date[] {
  if (period === 'LAST_24_HOURS') {
    const hour = new Date(now).setMinutes(0, 0, 0);
    return Array.from({length: 24}, (_, i) => new Date(hour - (23 - i) * 3600000));
  }
  const days = period === 'LAST_7_DAYS' ? 7 : 30;
  // The Date constructor accepts day 0 or -5: they are in the previous month
  return Array.from({length: days}, (_, i) =>
    new Date(now.getFullYear(), now.getMonth(), now.getDate() - (days - 1 - i)));
}
