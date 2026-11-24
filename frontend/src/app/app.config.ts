import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import {
  TitleStrategy,
  provideRouter,
  withComponentInputBinding,
  withRouterConfig,
} from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';

import { routes } from './app.routes';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { errorInterceptor } from './core/interceptors/error.interceptor';
import { retryInterceptor } from './core/interceptors/retry.interceptor';
import { BASE_PATH } from './core/api';
import { environment } from '../environments/environment';
import { ThemeService } from './core/theme/theme.service';
import { AuthvaneTitleStrategy } from './core/title/authvane-title.strategy';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(
      routes,
      withComponentInputBinding(),
      withRouterConfig({ paramsInheritanceStrategy: 'always' }),
    ),
    provideHttpClient(withInterceptors([authInterceptor, errorInterceptor, retryInterceptor])),
    { provide: BASE_PATH, useValue: environment.apiUrl },
    { provide: TitleStrategy, useClass: AuthvaneTitleStrategy },
    provideAppInitializer(() => inject(ThemeService).init()),
  ],
};
