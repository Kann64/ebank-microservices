import {Component, inject, signal} from '@angular/core';
import {DatePipe, DecimalPipe} from '@angular/common';
import {HttpErrorResponse} from '@angular/common/http';
import {FormControl, FormGroup, ReactiveFormsModule, Validators} from '@angular/forms';
import {ActivatedRoute, RouterLink} from '@angular/router';
import {forkJoin} from 'rxjs';
import {Account, AccountOperation, NewOperation, OperationType} from '../../model/account.model';
import {AccountsService} from '../../services/accounts';
import {apiErrorMessage} from '../../services/api-error';

@Component({
  selector: 'app-account-detail',
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, RouterLink],
  templateUrl: './account-detail.html',
})
export class AccountDetail {
  private accounts = inject(AccountsService);
  private id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  account = signal<Account | null>(null);
  operations = signal<AccountOperation[]>([]);
  loadError = signal('');
  sending = signal(false);
  sendError = signal('');
  recorded = signal<AccountOperation | null>(null);

  form = new FormGroup({
    type: new FormControl<OperationType>('CREDIT', {nonNullable: true}),
    amount: new FormControl<number | null>(null, [
      Validators.required, Validators.min(0.01), Validators.max(1000000), Validators.pattern(/^\d+(\.\d{1,2})?$/)
    ]),
    description: new FormControl('', {nonNullable: true, validators: Validators.maxLength(100)})
  });

  constructor() {
    this.load();
  }

  protected record() {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.sending()) {
      return;
    }
    this.sending.set(true);
    this.sendError.set('');
    this.recorded.set(null);
    this.accounts.record(this.id, this.form.getRawValue() as NewOperation).subscribe({
      next: operation => {
        this.sending.set(false);
        this.recorded.set(operation);
        this.form.reset({type: operation.type});
        this.load();
      },
      error: err => {
        this.sending.set(false);
        this.sendError.set(this.message(err));
      }
    });
  }

  private load() {
    forkJoin([this.accounts.find(this.id), this.accounts.operations(this.id)]).subscribe({
      next: ([account, operations]) => {
        this.loadError.set('');
        this.account.set(account);
        this.operations.set(operations);
      },
      error: err => this.loadError.set(this.message(err))
    });
  }

  protected showAmountError() {
    const amount = this.form.controls.amount;
    return amount.invalid && amount.touched;
  }

  private message(err: HttpErrorResponse) {
    return apiErrorMessage(err, 'account service');
  }
}
