import {TestBed} from '@angular/core/testing';
import {ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree} from '@angular/router';
import {AuthService} from './auth';
import {requireRole} from './role.guard';

describe('requireRole', () => {
  const login = vi.fn();

  function open(authenticated: boolean, roles: string[]) {
    login.mockReset();
    TestBed.configureTestingModule({
      providers: [{
        provide: AuthService,
        useValue: {authenticated: () => authenticated, hasRole: (r: string) => roles.includes(r), login}
      }]
    });
    return TestBed.runInInjectionContext(() => requireRole('CONSEILLER')(
      {} as ActivatedRouteSnapshot, {url: '/accounts'} as RouterStateSnapshot));
  }

  it('sends visitors to the login page and back to the page they asked for', async () => {
    expect(await open(false, [])).toBe(false);
    expect(login).toHaveBeenCalledWith('/accounts');
  });

  it('lets the right role in', async () => {
    expect(await open(true, ['CONSEILLER'])).toBe(true);
  });

  it('sends the other roles home', async () => {
    const result = await open(true, ['CLIENT']);
    expect(result).toBeInstanceOf(UrlTree);
    expect(String(result)).toBe('/');
    expect(login).not.toHaveBeenCalled();
  });
});
