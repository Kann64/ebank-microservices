import {Component, inject, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule} from '@angular/forms';
import {catchError, EMPTY, Subject, switchMap} from 'rxjs';
import {CreditStats} from '../../model/credit.model';
import {creditErrorMessage, CreditsService} from '../../services/credits';
import {DurationPipe} from './duration.pipe';

@Component({
  selector: 'app-dashboard',
  imports: [FormsModule, DurationPipe],
  templateUrl: './dashboard.html',
})
export class Dashboard {
  private credits = inject(CreditsService);
  private reload$ = new Subject<void>();

  from = signal('');
  to = signal('');
  stats = signal<CreditStats | null>(null);
  error = signal('');

  constructor() {
    this.reload$.pipe(
      switchMap(() => {
        // yyyy-MM-dd strings sort like dates
        if (this.from() && this.to() && this.from() > this.to()) {
          this.fail('The start date must be before the end date.');
          return EMPTY;
        }
        return this.credits.stats(this.from(), this.to()).pipe(
          catchError(err => {
            this.fail(creditErrorMessage(err));
            return EMPTY;
          })
        );
      }),
      takeUntilDestroyed()
    ).subscribe(stats => {
      this.error.set('');
      this.stats.set(stats);
    });
    this.reload$.next();
  }

  protected setPeriod(from: string, to: string) {
    this.from.set(from);
    this.to.set(to);
    this.reload$.next();
  }

  private fail(message: string) {
    this.stats.set(null);
    this.error.set(message);
  }
}
