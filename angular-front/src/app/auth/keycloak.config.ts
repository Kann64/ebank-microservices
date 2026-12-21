import {EnvironmentProviders} from '@angular/core';
import {
  AutoRefreshTokenService,
  createInterceptorCondition,
  INCLUDE_BEARER_TOKEN_INTERCEPTOR_CONFIG,
  IncludeBearerTokenCondition,
  provideKeycloak,
  UserActivityService,
  withAutoRefreshToken
} from 'keycloak-angular';

/** The token is only ever sent to the gateway, never to another site. */
const gatewayOnly = createInterceptorCondition<IncludeBearerTokenCondition>({
  urlPattern: /^http:\/\/localhost:9999\//
});

export function provideEbankKeycloak(): EnvironmentProviders {
  return provideKeycloak({
    config: {
      url: 'http://localhost:8080',
      realm: 'ebank',
      clientId: 'angular-front'
    },
    initOptions: {
      // Restores an existing session on page load, but does not force visitors to log in
      onLoad: 'check-sso',
      silentCheckSsoRedirectUri: window.location.origin + '/silent-check-sso.html',
      pkceMethod: 'S256'
    },
    features: [
      withAutoRefreshToken({onInactivityTimeout: 'logout', sessionTimeout: 30 * 60 * 1000})
    ],
    providers: [
      AutoRefreshTokenService,
      UserActivityService,
      {provide: INCLUDE_BEARER_TOKEN_INTERCEPTOR_CONFIG, useValue: [gatewayOnly]}
    ]
  });
}
