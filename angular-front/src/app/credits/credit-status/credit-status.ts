import {Component, computed, input} from '@angular/core';
import {CreditStatus} from '../../model/credit.model';

const DISPLAY = {
  PENDING: {label: 'Pending', icon: 'bi-hourglass-split', color: 'text-bg-warning'},
  ACCEPTED: {label: 'Accepted', icon: 'bi-check-circle', color: 'text-bg-success'},
  REFUSED: {label: 'Refused', icon: 'bi-x-circle', color: 'text-bg-danger'}
};

@Component({
  selector: 'app-credit-status',
  imports: [],
  template: `<span class="badge {{display().color}}"><i class="bi {{display().icon}}" aria-hidden="true"></i> {{display().label}}</span>`,
})
export class CreditStatusBadge {
  status = input.required<CreditStatus>();
  display = computed(() => DISPLAY[this.status()]);
}
