import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {provideHttpClient} from '@angular/common/http';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {provideRouter} from '@angular/router';
import {OperationTotals, StatsPeriod, stepStarts} from '../services/operation-stats';
import {OperationStatsPage} from './operation-stats';

const URL = 'http://localhost:9999/ANALYTICS-SERVICE/operation-stats';
const NONE: OperationTotals = {operations: 0, debits: 0, credits: 0};

describe('OperationStatsPage', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<OperationStatsPage>;
  let page: HTMLElement;

  function expectRequest(period: StatsPeriod, accountId: string | null = null) {
    const request = http.expectOne(r => r.url === URL);
    expect(request.request.params.get('starts')!.split(',').length).toBe(stepStarts(period, new Date()).length);
    expect(request.request.params.get('accountId')).toBe(accountId);
    return request;
  }

  async function answer(period: StatsPeriod, total: OperationTotals, accountId: string | null = null) {
    expectRequest(period, accountId).flush({
      total,
      steps: [{start: '2026-12-21T10:00:00Z', stats: NONE}, {start: '2026-12-21T11:00:00Z', stats: total}],
      accounts: total.operations ? [{accountId: 'A', stats: total}] : []
    });
    await fixture.whenStable();
  }

  async function select(selector: string, value: string) {
    const field = page.querySelector<HTMLSelectElement>(selector)!;
    field.value = value;
    field.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    vi.advanceTimersByTime(0);
  }

  const tiles = () => [...page.querySelectorAll('.fs-2')].map(tile => tile.textContent);
  const heights = () => [...page.querySelectorAll<HTMLElement>('.bar')].map(bar => bar.style.height);

  beforeEach(async () => {
    vi.useFakeTimers({toFake: ['setTimeout', 'clearTimeout', 'setInterval', 'clearInterval', 'Date'], shouldAdvanceTime: true});
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OperationStatsPage);
    page = fixture.nativeElement;
    await fixture.whenStable();
    vi.advanceTimersByTime(0);
  });

  afterEach(() => {
    fixture.destroy();
    vi.useRealTimers();
    http.verify();
  });

  it('shows new operations without any action', async () => {
    await answer('LAST_24_HOURS', NONE);
    expect(page.textContent).toContain('No operation in this period');

    vi.advanceTimersByTime(2000);
    await answer('LAST_24_HOURS', {operations: 2, debits: 1500, credits: 4000});
    expect(tiles()).toEqual(['2', '4,000.00', '1,500.00']);
    expect(heights()).toEqual(['0%', '0%', '100%', '37.5%']);
    expect(page.querySelector('tbody a')?.getAttribute('href')).toBe('/accounts/A');
  });

  it('filters on the period and the account', async () => {
    await answer('LAST_24_HOURS', {operations: 1, debits: 5, credits: 0});
    await select('#period', 'LAST_7_DAYS');
    await answer('LAST_7_DAYS', {operations: 1, debits: 5, credits: 0});
    expect(page.textContent).toContain('Amounts per day');

    await select('#account', 'A');
    await answer('LAST_7_DAYS', NONE, 'A');
    expect(page.querySelector<HTMLSelectElement>('#account')!.value).toBe('A');
  });

  it('keeps the last figures during an outage, then goes on', async () => {
    await answer('LAST_24_HOURS', {operations: 1, debits: 5, credits: 0});
    vi.advanceTimersByTime(2000);
    expectRequest('LAST_24_HOURS').flush(null, {status: 503, statusText: 'Service Unavailable'});
    await fixture.whenStable();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('The analytics service is unavailable');
    expect(tiles()[0]).toBe('1');

    vi.advanceTimersByTime(2000);
    await answer('LAST_24_HOURS', {operations: 3, debits: 5, credits: 0});
    expect(page.querySelector('[role=alert]')).toBeNull();
    expect(tiles()[0]).toBe('3');
  });

  it('starts hours and days in the time zone of the user', async () => {
    await answer('LAST_24_HOURS', NONE);
    const now = new Date(2026, 11, 3, 14, 25);
    const hours = stepStarts('LAST_24_HOURS', now), month = stepStarts('LAST_30_DAYS', now);
    expect([hours.length, hours[0], hours[23]]).toEqual([24, new Date(2026, 11, 2, 15), new Date(2026, 11, 3, 14)]);
    expect([month.length, month[0], month[29]]).toEqual([30, new Date(2026, 10, 4), new Date(2026, 11, 3)]);
  });

  it('waits for a slow answer instead of piling up requests', async () => {
    vi.advanceTimersByTime(8000);
    await answer('LAST_24_HOURS', NONE);
  });
});
