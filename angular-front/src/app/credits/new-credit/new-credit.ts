import {Component, inject, signal} from '@angular/core';
import {DecimalPipe} from '@angular/common';
import {FormControl, FormGroup, ReactiveFormsModule, Validators} from '@angular/forms';
import {RouterLink} from '@angular/router';
import {CREDIT_LIMITS, CreditApplication, CreditRequest} from '../../model/credit.model';
import {creditErrorMessage, CreditsService} from '../../services/credits';

@Component({
  selector: 'app-new-credit',
  imports: [ReactiveFormsModule, DecimalPipe, RouterLink],
  templateUrl: './new-credit.html',
})
export class NewCredit {
  private credits = inject(CreditsService);

  protected readonly limits = CREDIT_LIMITS;
  form = new FormGroup({
    amount: new FormControl<number | null>(null, [
      Validators.required, Validators.min(CREDIT_LIMITS.minAmount), Validators.max(CREDIT_LIMITS.maxAmount),
      Validators.pattern(/^\d+(\.\d{1,2})?$/)
    ]),
    durationMonths: new FormControl<number | null>(null, [
      Validators.required, Validators.min(CREDIT_LIMITS.minMonths), Validators.max(CREDIT_LIMITS.maxMonths),
      Validators.pattern(/^\d+$/)
    ])
  });

  /** Set once the form is valid: the client then checks the summary before anything is sent. */
  toConfirm = signal<CreditApplication | null>(null);
  sending = signal(false);
  error = signal('');
  created = signal<CreditRequest | null>(null);

  protected review() {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.error.set('');
    this.toConfirm.set(this.form.getRawValue() as CreditApplication);
  }

  protected edit() {
    this.toConfirm.set(null);
  }

  protected confirm() {
    const application = this.toConfirm();
    if (!application || this.sending()) {
      return;
    }
    this.sending.set(true);
    this.error.set('');
    this.credits.submit(application).subscribe({
      next: request => {
        this.created.set(request);
        this.sending.set(false);
      },
      error: err => {
        this.error.set(creditErrorMessage(err));
        this.sending.set(false);
      }
    });
  }

  protected showError(field: 'amount' | 'durationMonths') {
    const control = this.form.controls[field];
    return control.invalid && control.touched;
  }
}
