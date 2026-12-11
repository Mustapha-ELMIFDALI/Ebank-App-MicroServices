import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { GATEWAY_URL } from '../api.config';
import { AuthService } from '../services/auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const gateway = inject(GATEWAY_URL);

  // the token only ever goes to the gateway, and never to the public health checks
  if (!request.url.startsWith(`${gateway}/`) || /\/actuator\/health$/.test(request.url)) return next(request);

  return from(auth.token()).pipe(
    switchMap((token) => next(token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request)),
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401) auth.ended();
      return throwError(() => error);
    }),
  );
};
