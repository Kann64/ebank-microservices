import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {provideHttpClient} from '@angular/common/http';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {ActivatedRoute, convertToParamMap, provideRouter} from '@angular/router';
import {AccountOperation} from '../../model/account.model';
import {AccountDetail} from './account-detail';

const URL = 'http://localhost:9999/EBANK-SERVICE/accounts/A';
const DEBIT: AccountOperation = {
  id: 1, type: 'DEBIT', amount: 40.5, description: 'Rent', date: '2026-12-21T10:00:00Z'
};

describe('AccountDetail', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AccountDetail>;
  let page: HTMLElement;

  async function load(balance: number, operations: AccountOperation[]) {
    http.expectOne(URL).flush({id: 'A', type: 'CURRENT_ACCOUNT', balance, customerId: 1});
    http.expectOne({method: 'GET', url: URL + '/operations'}).flush(operations);
    await fixture.whenStable();
  }

  async function type(selector: string, value: string) {
    const field = page.querySelector<HTMLInputElement>(selector)!;
    field.value = value;
    field.dispatchEvent(new Event(field.tagName === 'SELECT' ? 'change' : 'input'));
    await fixture.whenStable();
  }

  async function record() {
    page.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await fixture.whenStable();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        {provide: ActivatedRoute, useValue: {snapshot: {paramMap: convertToParamMap({id: 'A'})}}}
      ]
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AccountDetail);
    page = fixture.nativeElement;
  });

  afterEach(() => http.verify());

  it('records a debit, then shows the new balance and the operation', async () => {
    await load(100, []);
    expect(page.textContent).toContain('No operation on this account yet');
    await type('#type', 'DEBIT');
    await type('#amount', '40.5');
    await type('#description', 'Rent');
    await record();

    const request = http.expectOne({method: 'POST', url: URL + '/operations'});
    expect(request.request.body).toEqual({type: 'DEBIT', amount: 40.5, description: 'Rent'});
    request.flush(DEBIT);
    await load(59.5, [DEBIT]);

    expect(page.textContent).toContain('Debit of 40.50 recorded');
    expect(page.querySelector('strong')?.textContent).toBe('59.50');
    expect(page.querySelector('tbody')?.textContent).toContain('−40.50');
  });

  it('sends nothing when the amount is invalid', async () => {
    await load(100, []);
    await type('#amount', '1.234');
    await record();
    expect(page.querySelector('.invalid-feedback')).not.toBeNull();
  });

  it('explains a refused debit', async () => {
    await load(10, []);
    await type('#type', 'DEBIT');
    await type('#amount', '40');
    await record();
    http.expectOne({method: 'POST', url: URL + '/operations'})
      .flush({detail: 'The balance is too low'}, {status: 409, statusText: 'Conflict'});
    await fixture.whenStable();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('The balance is too low');
    expect(page.querySelector<HTMLInputElement>('#amount')!.value).toBe('40');
  });

  it('explains an unknown account', async () => {
    http.expectOne(URL).flush({detail: 'Bank account not found'}, {status: 404, statusText: 'Not Found'});
    await fixture.whenStable();
    expect(http.match(URL + '/operations').every(r => r.cancelled)).toBe(true);
    expect(page.textContent).toContain('Bank account not found');
  });
});
