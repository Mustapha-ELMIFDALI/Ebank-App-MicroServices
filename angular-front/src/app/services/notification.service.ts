import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { GATEWAY_URL } from '../api.config';
import { BankNotification } from '../model/credit.model';
import { errorMessageOf } from '../model/request-state.model';

// Decisions reach the client through Kafka and notification-service; the page asks for them every 15 seconds
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(GATEWAY_URL)}/NOTIFICATION-SERVICE/notifications`;
  private timer?: ReturnType<typeof setInterval>;

  readonly items = signal<BankNotification[]>([]);
  readonly loaded = signal(false);
  readonly error = signal('');
  readonly unseen = computed(() => this.items().filter((item) => !item.seen).length);

  start(): void {
    this.stop();
    this.refresh();
    this.timer = setInterval(() => this.refresh(), 15000);
  }

  stop(): void {
    clearInterval(this.timer);
    this.timer = undefined;
    this.items.set([]);
    this.loaded.set(false);
    this.error.set('');
  }

  refresh(): void {
    this.http.get<BankNotification[]>(`${this.url}/mine`).subscribe({
      next: (items) => {
        this.items.set(items);
        this.loaded.set(true);
        this.error.set('');
      },
      error: (error: HttpErrorResponse) => {
        this.loaded.set(true);
        this.error.set(errorMessageOf(error));
      },
    });
  }

  markSeen(id: number): void {
    this.http.post<BankNotification>(`${this.url}/${id}/seen`, {}).subscribe({
      next: (seen) => this.items.update((items) => items.map((item) => (item.id === id ? seen : item))),
      error: (error: HttpErrorResponse) => this.error.set(errorMessageOf(error)),
    });
  }
}
