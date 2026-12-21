import {Component, computed, input, signal} from '@angular/core';
import {DatePipe, DecimalPipe} from '@angular/common';
import {StatsStep} from '../../services/operation-stats';

const compact = new Intl.NumberFormat('en', {notation: 'compact'});
const plain = new Intl.NumberFormat('en');

/** Credits and debits side by side for each hour or day. */
@Component({
  selector: 'app-amounts-chart',
  imports: [DatePipe, DecimalPipe],
  templateUrl: './amounts-chart.html',
  styleUrl: './amounts-chart.css',
})
export class AmountsChart {
  steps = input.required<StatsStep[]>();
  hourly = input.required<boolean>();

  hovered = signal<number | null>(null);

  tooltip = computed(() => {
    const index = this.hovered();
    const step = index === null ? undefined : this.steps()[index];
    // Kept inside the chart at both ends
    return step && {step, left: Math.min(85, Math.max(15, (index! + 0.5) / this.steps().length * 100))};
  });

  ticks = computed(() => {
    const highest = Math.max(1, ...this.steps().flatMap(s => [s.stats.credits, s.stats.debits]));
    // The smallest of 1, 2, 5, 10, 20, 50... that covers the highest bar in 4 steps
    const magnitude = 10 ** Math.floor(Math.log10(highest / 4));
    const size = [1, 2, 5, 10].map(n => n * magnitude).find(n => n * 4 >= highest)!;
    const format = size * 4 >= 10000 ? compact : plain;
    return [0, 1, 2, 3, 4].map(n => ({value: n * size, label: format.format(n * size)}));
  });

  /** Room for about 6 labels, whatever the number of steps; the current hour or day always has one. */
  labelEvery = computed(() => Math.ceil(this.steps().length / 7));

  dateFormat = computed(() => this.hourly() ? 'HH:mm' : 'd MMM');
  longDateFormat = computed(() => this.hourly() ? 'd MMM, HH:mm' : 'EEEE d MMMM');

  protected percent(amount: number) {
    return amount / this.ticks()[4].value * 100;
  }
}
