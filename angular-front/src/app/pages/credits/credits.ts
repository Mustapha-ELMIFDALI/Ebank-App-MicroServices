import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormField, form, required, submit, validate } from '@angular/forms/signals';
import { firstValueFrom } from 'rxjs';
import { CreditRequest, channelLabel, statusClass, statusLabel } from '../../model/credit.model';
import { errorMessageOf } from '../../model/request-state.model';
import { CreditService } from '../../services/credit.service';
import { Notice } from '../../shared/notice/notice';
import { parseAmount } from '../accounts/amount';
import { TelegramLink } from './telegram-link';

const MIN_AMOUNT = 1000;
const MAX_AMOUNT = 2_000_000;

// The client fills the form, reads the summary, then confirms: only the confirmation sends the request
@Component({
  selector: 'app-credits',
  imports: [DatePipe, DecimalPipe, FormField, Notice, TelegramLink],
  templateUrl: './credits.html',
})
export class Credits {
  private readonly credits = inject(CreditService);
  protected readonly statusLabel = statusLabel;
  protected readonly statusClass = statusClass;
  protected readonly channelLabel = channelLabel;

  protected readonly requests = signal<CreditRequest[]>([]);
  protected readonly loading = signal(true);
  protected readonly loadError = signal('');
  protected readonly review = signal<{ amount: number; durationMonths: number } | null>(null);
  protected readonly sending = signal(false);
  protected readonly failure = signal('');
  protected readonly submitted = signal<CreditRequest | null>(null);

  private readonly model = signal({ amount: '', durationMonths: '24' });
  protected readonly creditForm = form(this.model, (path) => {
    required(path.amount, { message: 'Enter the amount you need.' });
    validate(path.amount, ({ value }) => {
      if (!value()) return undefined;
      const amount = parseAmount(value());
      if (amount === null) return { kind: 'amount', message: 'Enter an amount like 50000 or 50000.50.' };
      if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
        return { kind: 'range', message: 'The amount goes from 1,000 to 2,000,000 MAD.' };
      }
      return undefined;
    });
    required(path.durationMonths, { message: 'Enter the duration in months.' });
    validate(path.durationMonths, ({ value }) => {
      const months = Number(value());
      if (!value() || (Number.isInteger(months) && months >= 3 && months <= 360)) return undefined;
      return { kind: 'months', message: 'The duration is a whole number of months, from 3 to 360.' };
    });
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.credits.mine().subscribe({
      next: (requests) => {
        this.requests.set(requests);
        this.loadError.set('');
        this.loading.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.loadError.set(errorMessageOf(error));
        this.loading.set(false);
      },
    });
  }

  protected check(event: Event): void {
    event.preventDefault();
    this.failure.set('');
    this.submitted.set(null);
    void submit(this.creditForm, async () => {
      const { amount, durationMonths } = this.model();
      this.review.set({ amount: parseAmount(amount)!, durationMonths: Number(durationMonths) });
    });
  }

  protected edit(): void {
    this.review.set(null);
  }

  protected async confirm(): Promise<void> {
    const request = this.review();
    if (!request || this.sending()) return;
    this.sending.set(true);
    this.failure.set('');
    try {
      const saved = await firstValueFrom(this.credits.submit(request.amount, request.durationMonths));
      this.submitted.set(saved);
      this.review.set(null);
      this.model.set({ amount: '', durationMonths: '24' });
      this.creditForm().reset();
      this.requests.update((list) => [saved, ...list]);
    } catch (error) {
      this.failure.set(errorMessageOf(error as HttpErrorResponse));
    } finally {
      this.sending.set(false);
    }
  }
}
