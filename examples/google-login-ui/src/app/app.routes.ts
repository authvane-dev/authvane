import { Routes } from '@angular/router';
import { LoginComponent } from './features/auth/login/login.component';
import { CallbackComponent } from './features/auth/callback/callback.component';
import { LayoutComponent } from './layout/layout.component';
import { TokenInspectorComponent } from './features/token/token-inspector.component';
import { authGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  {
    path: 'login',
    component: LoginComponent,
  },
  {
    path: 'auth/callback',
    component: CallbackComponent,
  },
  {
    path: '',
    component: LayoutComponent,
    canActivate: [authGuard],
    children: [
      {
        path: '',
        redirectTo: 'token',
        pathMatch: 'full',
      },
      {
        path: 'token',
        component: TokenInspectorComponent,
      },
    ],
  },
  {
    path: '**',
    redirectTo: '',
  },
];
