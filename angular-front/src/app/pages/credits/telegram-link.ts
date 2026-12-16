import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { TelegramLinkCode, TelegramLinkStatus } from '../../model/credit.model';
import { errorMessageOf } from '../../model/request-state.model';
import { CreditService } from '../../services/credit.service';

// The client links Telegram from this authenticated session: the code proves who they are to the bot
@Component({
  selector: 'app-telegram-link',
  imports: [DatePipe],
  templateUrl: './telegram-link.html',
})
export class TelegramLink {
  private readonly credits = inject(CreditService);
  protected readonly status = signal<TelegramLinkStatus | null>(null);
  protected readonly code = signal<TelegramLinkCode | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  constructor() {
    this.refresh();
  }

  protected refresh(): void {
    this.credits.telegramLink().subscribe({
      next: (status) => {
        this.status.set(status);
        if (status.linked) this.code.set(null);
      },
      error: (error: HttpErrorResponse) => this.error.set(errorMessageOf(error)),
    });
  }

  protected newCode(): void {
    this.busy.set(true);
    this.error.set('');
    this.credits.newTelegramCode().subscribe({
      next: (code) => {
        this.code.set(code);
        this.busy.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.error.set(errorMessageOf(error));
        this.busy.set(false);
      },
    });
  }

  protected unlink(): void {
    this.busy.set(true);
    this.credits.unlinkTelegram().subscribe({
      next: () => {
        this.busy.set(false);
        this.refresh();
      },
      error: (error: HttpErrorResponse) => {
        this.error.set(errorMessageOf(error));
        this.busy.set(false);
      },
    });
  }

  protected botLink(code: TelegramLinkCode): string {
    return `https://t.me/${encodeURIComponent(code.botUsername)}?start=${encodeURIComponent(code.code)}`;
  }
}
