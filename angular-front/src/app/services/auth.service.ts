import { Injectable, computed, inject, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { KEYCLOAK_CONFIG } from '../api.config';
import { Role, User } from '../model/session.model';
import { safeNext } from '../shared/safe-next';

const ROLES: Role[] = ['CLIENT', 'CONSEILLER'];

// OpenID Connect with Keycloak: authorization code flow with PKCE.
// The tokens stay in memory; a reload asks Keycloak silently whether the session is still open.
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak(inject(KEYCLOAK_CONFIG));
  private readonly profile = signal<User | null>(null);

  readonly user = this.profile.asReadonly();
  readonly signedIn = computed(() => this.profile() !== null);
  readonly isClient = computed(() => this.hasRole('CLIENT'));
  readonly isAdvisor = computed(() => this.hasRole('CONSEILLER'));
  readonly expired = signal(false);
  readonly unavailable = signal(false);

  async init(): Promise<void> {
    this.keycloak.onTokenExpired = () => void this.refresh();
    this.keycloak.onAuthLogout = () => this.ended();
    try {
      const authenticated = await this.keycloak.init({
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        checkLoginIframe: false,
        silentCheckSsoRedirectUri: `${location.origin}/silent-check-sso.html`,
      });
      if (authenticated) this.profile.set(this.read());
    } catch {
      // Keycloak is down: the sign in page says so instead of a blank screen
      this.unavailable.set(true);
    }
  }

  hasRole(role: Role): boolean {
    return this.profile()?.roles.includes(role) ?? false;
  }

  // A fresh access token, renewed when it has less than 30 seconds left
  async token(): Promise<string | undefined> {
    if (!this.keycloak.authenticated) return undefined;
    return (await this.refresh()) ? this.keycloak.token : undefined;
  }

  login(next?: string): Promise<void> {
    return this.keycloak.login({ redirectUri: location.origin + safeNext(next) });
  }

  register(next?: string): Promise<void> {
    return this.keycloak.register({ redirectUri: location.origin + safeNext(next) });
  }

  // Closes the Keycloak session too, not only this tab
  signOut(): Promise<void> {
    this.profile.set(null);
    return this.keycloak.logout({ redirectUri: `${location.origin}/login` });
  }

  // The gateway refused the token: forget it and ask for a new sign in
  ended(): void {
    if (!this.profile()) return;
    this.keycloak.clearToken();
    this.profile.set(null);
    this.expired.set(true);
  }

  private async refresh(): Promise<boolean> {
    try {
      await this.keycloak.updateToken(30);
      return true;
    } catch {
      this.ended();
      return false;
    }
  }

  private read(): User {
    const token = this.keycloak.tokenParsed ?? {};
    const claim = (name: string) => (typeof token[name] === 'string' ? (token[name] as string) : '');
    const granted = token.realm_access?.roles ?? [];
    return {
      id: token.sub ?? '',
      username: claim('preferred_username'),
      name: claim('name') || claim('preferred_username'),
      email: claim('email'),
      roles: ROLES.filter((role) => granted.includes(role)),
    };
  }
}
