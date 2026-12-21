import {computed, inject, Injectable} from '@angular/core';
import Keycloak from 'keycloak-js';
import {KEYCLOAK_EVENT_SIGNAL} from 'keycloak-angular';

export type Role = 'CLIENT' | 'CONSEILLER';

/**
 * Who is logged in, for display and navigation only. The real access checks are
 * done by the services, since anything in the browser can be bypassed.
 */
@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private keycloak = inject(Keycloak);
  private keycloakEvent = inject(KEYCLOAK_EVENT_SIGNAL);

  // Keycloak is a plain object: reading its event signal is what makes these recompute
  public authenticated = computed(() => {
    this.keycloakEvent();
    return !!this.keycloak.authenticated;
  });
  public username = computed(() =>
    this.authenticated() ? this.keycloak.tokenParsed?.['preferred_username'] as string : '');
  public isClient = computed(() => this.authenticated() && this.hasRole('CLIENT'));
  public isAdviser = computed(() => this.authenticated() && this.hasRole('CONSEILLER'));

  public hasRole(role: Role): boolean {
    return this.keycloak.hasRealmRole(role);
  }

  /** Opens the Keycloak login page, then comes back to the given page of the application. */
  public login(path = '/') {
    return this.keycloak.login({redirectUri: window.location.origin + path});
  }

  public logout() {
    return this.keycloak.logout({redirectUri: window.location.origin});
  }
}
