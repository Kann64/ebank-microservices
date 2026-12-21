import {HttpTestingController, provideHttpClientTesting} from '@angular/common/http/testing';
import {provideHttpClient} from '@angular/common/http';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {TelegramLink} from './telegram-link';

const URL = 'http://localhost:9999/CREDIT-SERVICE/telegram-link';
const BOT = 'http://localhost:9999/EBANK-BOT/telegram';

describe('TelegramLink', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<TelegramLink>;
  let page: HTMLElement;

  async function open(linkedAt: string | null) {
    fixture = TestBed.createComponent(TelegramLink);
    page = fixture.nativeElement;
    http.expectOne(URL).flush({linkedAt});
    await fixture.whenStable();
  }

  async function click(label: string) {
    [...page.querySelectorAll('button')].find(b => b.textContent?.trim() === label)!.click();
    await fixture.whenStable();
  }

  function sendCode(lifetimeMs = 600000) {
    http.expectOne(URL + '/code').flush({code: 'abc', expiresAt: new Date(Date.now() + lifetimeMs).toISOString()});
  }

  beforeEach(() => {
    vi.useFakeTimers({toFake: ['setTimeout', 'clearTimeout', 'setInterval', 'clearInterval', 'Date'], shouldAdvanceTime: true});
    TestBed.configureTestingModule({providers: [provideHttpClient(), provideHttpClientTesting()]});
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    fixture.destroy();
    vi.useRealTimers();
    http.verify();
  });

  it('opens the bot with the code, then notices the link', async () => {
    await open(null);
    await click('Link my Telegram account');
    sendCode();
    http.expectOne(BOT).flush({username: 'ebank_test_bot'});
    await fixture.whenStable();
    expect(page.querySelector('a')?.href).toBe('https://t.me/ebank_test_bot?start=abc');

    vi.advanceTimersByTime(3000);
    http.expectOne(URL).flush({linkedAt: null});
    vi.advanceTimersByTime(3000);
    http.expectOne(URL).flush({linkedAt: '2026-12-21T10:00:00Z'});
    await fixture.whenStable();
    expect(page.textContent).toContain('has been linked since');

    vi.advanceTimersByTime(9000);
    http.expectNone(URL);
  });

  it('still shows the code when the bot does not answer', async () => {
    await open(null);
    await click('Link my Telegram account');
    sendCode();
    http.expectOne(BOT).flush(null, {status: 503, statusText: 'Service Unavailable'});
    await fixture.whenStable();
    expect(page.querySelector('a')).toBeNull();
    expect(page.querySelector('code')?.textContent).toBe('/start abc');
  });

  it('offers a new code after the expiry', async () => {
    await open(null);
    await click('Link my Telegram account');
    sendCode(1000);
    http.expectOne(BOT).flush({username: 'b'});
    vi.advanceTimersByTime(3000);
    await fixture.whenStable();
    expect(page.textContent).toContain('has expired');
    http.expectNone(URL);
  });

  it('unlinks', async () => {
    await open('2026-12-21T10:00:00Z');
    await click('Unlink Telegram');
    http.expectOne({method: 'DELETE', url: URL}).flush(null);
    await fixture.whenStable();
    expect(page.textContent).toContain('Link my Telegram account');
  });
});
