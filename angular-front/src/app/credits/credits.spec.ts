import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {provideHttpClient} from '@angular/common/http';
import {Type} from '@angular/core';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {provideRouter} from '@angular/router';
import {CreditRequest} from '../model/credit.model';
import {CreditRequests} from './credit-requests/credit-requests';
import {Dashboard} from './dashboard/dashboard';
import {DurationPipe} from './dashboard/duration.pipe';
import {MyCredits} from './my-credits/my-credits';
import {NewCredit} from './new-credit/new-credit';

const URL = 'http://localhost:9999/CREDIT-SERVICE/credits';
const PENDING: CreditRequest = {
  reference: 'CR-2026-AAAAAAAA', customerName: 'imane', amount: 50000, durationMonths: 48, channel: 'TELEGRAM',
  status: 'PENDING', createdAt: '2026-12-01T10:00:00Z', decidedAt: null, decisionReason: null
};

describe('Credit screens', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<unknown>;
  let page: HTMLElement;

  async function open(component: Type<unknown>) {
    fixture = TestBed.createComponent(component);
    page = fixture.nativeElement;
    await fixture.whenStable();
  }

  async function type(selector: string, value: string) {
    const field = page.querySelector<HTMLInputElement>(selector)!;
    field.value = value;
    field.dispatchEvent(new Event(field.tagName === 'SELECT' ? 'change' : 'input'));
    await fixture.whenStable();
  }

  function button(label: string) {
    return [...page.querySelectorAll('button')].find(b => b.textContent?.trim() === label)!;
  }

  async function click(label: string) {
    button(label).click();
    await fixture.whenStable();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  describe('new request', () => {
    beforeEach(() => open(NewCredit));

    it('sends nothing before the confirmation, then shows the reference', async () => {
      await type('#amount', '50000');
      await type('#duration', '48');
      await click('Continue');
      expect(page.textContent).toContain('50,000');
      expect(page.textContent).toContain('48 months');
      http.expectNone(URL);

      await click('Submit request');
      const request = http.expectOne({method: 'POST', url: URL});
      expect(request.request.body).toEqual({amount: 50000, durationMonths: 48});
      request.flush(PENDING);
      await fixture.whenStable();
      expect(page.textContent).toContain('CR-2026-AAAAAAAA');
    });

    it.each([['999', '48'], ['1000001', '48'], ['5000.123', '48'], ['50000', '5'], ['50000', '12.5'], ['', '']])(
      'stops on invalid values (%s, %s)', async (amount, duration) => {
        await type('#amount', amount);
        await type('#duration', duration);
        await click('Continue');
        expect(page.querySelector('.is-invalid')).toBeTruthy();
        expect(button('Submit request')).toBeUndefined();
      });

    it('keeps the request and allows another try when the service is down', async () => {
      await type('#amount', '50000');
      await type('#duration', '48');
      await click('Continue');
      await click('Submit request');
      http.expectOne(URL).flush(null, {status: 503, statusText: 'Service Unavailable'});
      await fixture.whenStable();
      expect(page.textContent).toContain('unavailable');
      expect(button('Submit request').disabled).toBe(false);
    });
  });

  it('shows the client the status and the reason of each decision', async () => {
    await open(MyCredits);
    http.expectOne(URL + '/mine').flush([PENDING, {
      ...PENDING, reference: 'CR-2026-BBBBBBBB', status: 'REFUSED', decidedAt: '2026-12-02T10:00:00Z',
      decisionReason: 'Income too low'
    }]);
    await fixture.whenStable();
    expect(page.textContent).toContain('Pending');
    expect(page.textContent).toContain('Telegram');
    expect(page.textContent).toContain('Refused');
    expect(page.textContent).toContain('Income too low');
  });

  describe('adviser list', () => {
    beforeEach(async () => {
      await open(CreditRequests);
      http.expectOne(URL + '?status=PENDING').flush([PENDING]);
      await fixture.whenStable();
      await click('Review');
    });

    it('needs a reason, then sends the decision and reloads', async () => {
      expect(button('Accept').disabled).toBe(true);
      await type('#reason', '   ');
      expect(button('Accept').disabled).toBe(true);
      await type('#reason', ' Good file ');
      await click('Accept');

      const decision = http.expectOne(`${URL}/CR-2026-AAAAAAAA/decision`);
      expect(decision.request.body).toEqual({decision: 'ACCEPTED', reason: 'Good file'});
      decision.flush({...PENDING, status: 'ACCEPTED'});
      http.expectOne(URL + '?status=PENDING').flush([]);
      await fixture.whenStable();
      expect(page.textContent).toContain('CR-2026-AAAAAAAA has been accepted');
      expect(page.textContent).toContain('No request is waiting');
    });

    it('explains when another adviser was faster', async () => {
      await type('#reason', 'Good file');
      await click('Refuse');
      http.expectOne(`${URL}/CR-2026-AAAAAAAA/decision`).flush(
        {detail: 'Credit request CR-2026-AAAAAAAA has already been decided'}, {status: 409, statusText: 'Conflict'});
      http.expectOne(URL + '?status=PENDING').flush([]);
      await fixture.whenStable();
      expect(page.textContent).toContain('has already been decided');
    });

    it('filters by status', async () => {
      await type('#status', '');
      http.expectOne(URL).flush([]);
      await fixture.whenStable();
      expect(page.textContent).toContain('No request to show');
    });
  });

  describe('dashboard', () => {
    beforeEach(async () => {
      await open(Dashboard);
      http.expectOne(URL + '/stats').flush({pending: 3, accepted: 5, refused: 2, averageDecisionSeconds: 5400});
      await fixture.whenStable();
    });

    it('shows the four indicators', () => {
      const values = [...page.querySelectorAll('.fs-2')].map(e => e.textContent?.trim());
      expect(values).toEqual(['3', '5', '2', '1 h 30 min']);
    });

    it('filters on the submission period', async () => {
      await type('#from', '2026-12-01');
      http.expectOne(URL + '/stats?from=2026-12-01').flush({pending: 0, accepted: 0, refused: 0, averageDecisionSeconds: null});
      await fixture.whenStable();
      expect(page.textContent).toContain('No decision in this period');

      await type('#to', '2026-11-01');
      expect(page.textContent).toContain('must be before');
    });
  });

  it.each([[45, '45 s'], [59.7, '1 min'], [60, '1 min'], [3599, '1 h'], [5400, '1 h 30 min'], [86400, '1 d'], [100000, '1 d 3 h']])(
    'formats %s seconds as %s', (seconds, text) => {
      expect(new DurationPipe().transform(seconds)).toBe(text);
    });
});
