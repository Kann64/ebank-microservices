import {inject} from '@angular/core';
import {CanActivateFn, Router} from '@angular/router';
import {AuthService, Role} from './auth';

/** Visitors are sent to the login page; users without the role go back to the home page. */
export function requireRole(role: Role): CanActivateFn {
  return async (route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);

    if (!auth.authenticated()) {
      await auth.login(state.url);
      return false;
    }
    return auth.hasRole(role) || router.parseUrl('/');
  };
}
