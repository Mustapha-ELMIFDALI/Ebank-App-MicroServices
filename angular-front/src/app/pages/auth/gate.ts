import { Component, input } from '@angular/core';

// The frame of the sign in screen: a photo and the actions
@Component({
  selector: 'app-gate',
  templateUrl: './gate.html',
})
export class Gate {
  readonly screen = input.required<'login'>();
}
