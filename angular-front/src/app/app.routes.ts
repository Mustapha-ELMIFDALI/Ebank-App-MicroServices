import { Routes } from '@angular/router';
import { roleGuard, signedInGuard, signedOutGuard } from './guards/auth.guards';

export const routes: Routes = [
  { path: 'login', title: 'Sign in | E-Bank', canActivate: [signedOutGuard], loadComponent: () => import('./pages/auth/login').then((m) => m.Login) },
  { path: '', title: 'Home | E-Bank', canActivate: [signedInGuard], loadComponent: () => import('./pages/home/home').then((m) => m.Home) },
  { path: 'accounts', title: 'Accounts | E-Bank', canActivate: [signedInGuard], loadComponent: () => import('./pages/accounts/accounts').then((m) => m.Accounts) },
  { path: 'customers', title: 'Customers | E-Bank', canActivate: [signedInGuard], loadComponent: () => import('./pages/customers/customers').then((m) => m.Customers) },
  { path: 'credits', title: 'Credit | E-Bank', canActivate: [roleGuard('CLIENT')], loadComponent: () => import('./pages/credits/credits').then((m) => m.Credits) },
  { path: 'notifications', title: 'Notifications | E-Bank', canActivate: [roleGuard('CLIENT')], loadComponent: () => import('./pages/notifications/notifications').then((m) => m.Notifications) },
  { path: 'advisor', title: 'Advisor | E-Bank', canActivate: [roleGuard('CONSEILLER')], loadComponent: () => import('./pages/advisor/advisor').then((m) => m.Advisor) },
  { path: 'bot', title: 'Bot | E-Bank', canActivate: [signedInGuard], loadComponent: () => import('./pages/assistant/assistant').then((m) => m.Assistant) },
  { path: 'network', title: 'Network | E-Bank', canActivate: [signedInGuard], loadComponent: () => import('./pages/network/network').then((m) => m.Network) },
  { path: '**', redirectTo: '' },
];
