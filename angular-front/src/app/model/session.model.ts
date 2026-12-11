export type Role = 'CLIENT' | 'CONSEILLER';

export interface User {
  // Keycloak subject: the identity every service checks
  id: string;
  username: string;
  name: string;
  email: string;
  roles: Role[];
}
