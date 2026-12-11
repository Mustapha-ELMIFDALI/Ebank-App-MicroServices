import { InjectionToken } from '@angular/core';

// Every request goes through the gateway
export const GATEWAY_URL = new InjectionToken<string>('GATEWAY_URL', {
  providedIn: 'root',
  factory: () => 'http://localhost:9999',
});

// Users sign in on Keycloak, realm ebank, with the public client ebank-angular
export const KEYCLOAK_CONFIG = new InjectionToken<{ url: string; realm: string; clientId: string }>('KEYCLOAK_CONFIG', {
  providedIn: 'root',
  factory: () => ({ url: 'http://localhost:8080', realm: 'ebank', clientId: 'ebank-angular' }),
});
