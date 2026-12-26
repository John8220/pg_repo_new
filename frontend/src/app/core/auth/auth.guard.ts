import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthService } from './auth.service';

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isLoggedIn() ? true : inject(Router).createUrlTree(['/login']);
};

/** Use with route data: { roles: ['ADMIN', 'MANAGER'] }. The server still enforces the same rules. */
export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const required = (route.data['roles'] as string[] | undefined) ?? [];
  if (!auth.isLoggedIn()) {
    return inject(Router).createUrlTree(['/login']);
  }
  return required.length === 0 || auth.hasAnyRole(required) ? true : inject(Router).createUrlTree(['/work-orders']);
};
