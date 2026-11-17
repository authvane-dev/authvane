import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';

import { routes } from './app.routes';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { problemInterceptor } from './core/interceptors/problem.interceptor';
import { BASE_PATH } from './core/api';
import { environment } from '../environments/environment';
import { ThemeService } from './core/theme/theme.service';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withInterceptors([authInterceptor, problemInterceptor])),
    { provide: BASE_PATH, useValue: environment.apiUrl },
    provideAppInitializer(() => inject(ThemeService).init()),
  ],
};
