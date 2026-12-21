import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { AuthService } from './auth/auth';

describe('App', () => {
  async function render(username: string, role?: string) {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), {
        provide: AuthService,
        useValue: {
          authenticated: () => !!username,
          username: () => username,
          isAdviser: () => role === 'CONSEILLER',
          isClient: () => role === 'CLIENT',
        }
      }],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('offers visitors only the login', async () => {
    const text = await render('');
    expect(text).toContain('Log in');
    expect(text).not.toContain('Accounts');
  });

  it('shows advisers their pages', async () => {
    const text = await render('amina', 'CONSEILLER');
    expect(text).toContain('amina');
    expect(text).toContain('Log out');
    expect(text).toContain('Credit requests');
    expect(text).toContain('Dashboard');
    expect(text).toContain('Accounts');
    expect(text).toContain('Bot');
    expect(text).not.toContain('My requests');
  });

  it('hides the adviser pages from clients', async () => {
    const text = await render('imane', 'CLIENT');
    expect(text).toContain('Log out');
    expect(text).toContain('My requests');
    expect(text).toContain('Telegram');
    expect(text).not.toContain('Credit requests');
    expect(text).not.toContain('Dashboard');
    expect(text).not.toContain('Accounts');
    expect(text).not.toContain('Bot');
  });
});
