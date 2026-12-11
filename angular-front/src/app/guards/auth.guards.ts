import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role } from '../model/session.model';
import { AuthService } from '../services/auth.service';

export const signedInGuard: CanActivateFn = (_route, state) => {
  if (inject(AuthService).signedIn()) return true;
  const next = state.url === '/' ? {} : { next: state.url };
  return inject(Router).createUrlTree(['/login'], { queryParams: next });
};

export const signedOutGuard: CanActivateFn = () => !inject(AuthService).signedIn() || inject(Router).createUrlTree(['/']);

// The page is hidden from other roles; the services refuse their requests anyway
export function roleGuard(role: Role): CanActivateFn {
  return (route, state) => {
    const signedIn = signedInGuard(route, state);
    if (signedIn !== true) return signedIn;
    return inject(AuthService).hasRole(role) || inject(Router).createUrlTree(['/']);
  };
}
