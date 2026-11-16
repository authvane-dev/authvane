import { Routes } from '@angular/router';
import { authGuard } from '../../core/guards/auth.guard';

export const PLATFORM_ROUTES: Routes = [
  {
    path: '',
    canActivate: [authGuard],
    children: []
  }
];
