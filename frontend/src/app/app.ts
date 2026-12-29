import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ConfirmacionHost } from './ui/confirmacion';
import { MensajesHost } from './ui/mensajes';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, ConfirmacionHost, MensajesHost],
  template: `<router-outlet /><app-confirmacion-host /><app-mensajes-host />`,
})
export class App {}
