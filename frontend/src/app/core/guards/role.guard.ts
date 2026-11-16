import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

export const roleGuard = (requiredRoles: string[]): CanActivateFn => {
  return (route, state) => {
    const router = inject(Router);
    const userJson = localStorage.getItem('uaa_user');
    
    if (!userJson) {
      router.navigate(['/auth/login']);
      return false;
    }

    try {
      const user = JSON.parse(userJson);
      const userRoles: string[] = user.roles || [];
      const hasRole = requiredRoles.some((role) => userRoles.includes(role));

      if (!hasRole) {
        router.navigate(['/forbidden']);
        return false;
      }

      return true;
    } catch {
      router.navigate(['/auth/login']);
      return false;
    }
  };
};
