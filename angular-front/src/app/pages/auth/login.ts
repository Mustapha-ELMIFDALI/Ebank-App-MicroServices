import { Component, inject, input } from '@angular/core';
import { AuthService } from '../../services/auth.service';
import { Gate } from './gate';

// Passwords are typed on Keycloak, never in this application
@Component({
  selector: 'app-login',
  imports: [Gate],
  templateUrl: './login.html',
})
export class Login {
  readonly next = input<string>();
  protected readonly auth = inject(AuthService);
}
