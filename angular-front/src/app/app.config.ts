import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';

import { routes } from './app.routes';
import {provideMarkdown} from 'ngx-markdown';
import {provideHttpClient, withInterceptors} from '@angular/common/http';
import {loadingInterceptorInterceptor} from './interceptors/loading-interceptor-interceptor';
import {includeBearerTokenInterceptor} from 'keycloak-angular';
import {provideEbankKeycloak} from './auth/keycloak.config';

export const appConfig: ApplicationConfig = {
  providers: [provideBrowserGlobalErrorListeners(), provideEbankKeycloak(), provideRouter(routes),
    provideMarkdown() ,
    provideHttpClient(withInterceptors([loadingInterceptorInterceptor, includeBearerTokenInterceptor]))

  ],
};
