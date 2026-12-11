import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { forkJoin } from 'rxjs';
import {
  CreditRequest,
  CreditStats,
  CreditStatus,
  Decision,
  Period,
  channelLabel,
  durationLabel,
  statusClass,
  statusLabel,
} from '../../model/credit.model';
import { errorMessageOf } from '../../model/request-state.model';
import { CreditService } from '../../services/credit.service';
import { Notice } from '../../shared/notice/notice';

// Advisor dashboard: the counters and the list follow the same submission period
@Component({
  selector: 'app-advisor',
  imports: [DatePipe, DecimalPipe, Notice],
  templateUrl: './advisor.html',
})
export class Advisor {
  private readonly credits = inject(CreditService);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('decisionDialog');
  protected readonly statusLabel = statusLabel;
  protected readonly statusClass = statusClass;
  protected readonly channelLabel = channelLabel;
  protected readonly durationLabel = durationLabel;

  protected readonly period = signal<Period>({ from: '', to: '', status: '' });
  protected readonly stats = signal<CreditStats | null>(null);
  protected readonly requests = signal<CreditRequest[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly periodError = signal('');
  protected readonly info = signal('');

  protected readonly selected = signal<CreditRequest | null>(null);
  protected readonly decision = signal<Decision>('ACCEPTED');
  protected readonly reason = signal('');
  protected readonly reasonTouched = signal(false);
  protected readonly deciding = signal(false);
  protected readonly decisionError = signal('');

  constructor() {
    this.load();
  }

  protected setPeriod(change: Partial<Period>): void {
    this.period.update((period) => ({ ...period, ...change }));
    this.load();
  }

  protected reset(): void {
    this.period.set({ from: '', to: '', status: '' });
    this.load();
  }

  protected load(): void {
    const period = this.period();
    if (period.from && period.to && period.from > period.to) {
      this.periodError.set('The start date is after the end date.');
      return;
    }
    this.periodError.set('');
    this.loading.set(true);
    forkJoin({ stats: this.credits.stats(period), requests: this.credits.all(period) }).subscribe({
      next: ({ stats, requests }) => {
        this.stats.set(stats);
        this.requests.set(requests);
        this.error.set('');
        this.loading.set(false);
      },
      error: (error: HttpErrorResponse) => {
        this.error.set(errorMessageOf(error));
        this.loading.set(false);
      },
    });
  }

  protected open(request: CreditRequest): void {
    this.selected.set(request);
    this.decision.set('ACCEPTED');
    this.reason.set('');
    this.reasonTouched.set(false);
    this.decisionError.set('');
    this.dialog().nativeElement.showModal();
  }

  protected decide(event: Event): void {
    event.preventDefault();
    const request = this.selected();
    this.reasonTouched.set(true);
    if (!request || !this.reason().trim() || this.deciding()) return;
    this.deciding.set(true);
    this.decisionError.set('');
    this.credits.decide(request.reference, this.decision(), this.reason().trim()).subscribe({
      next: (decided) => {
        this.deciding.set(false);
        this.dialog().nativeElement.close();
        this.info.set(`${decided.reference} is ${statusLabel[decided.status].toLowerCase()}. The client is notified through Kafka.`);
        this.load();
      },
      error: (error: HttpErrorResponse) => {
        this.deciding.set(false);
        this.decisionError.set(errorMessageOf(error));
        if (error.status === 409) this.load(); // decided by someone else meanwhile
      },
    });
  }

  // Demo of idempotency: the same event, with the same id, goes to Kafka again
  protected replay(request: CreditRequest): void {
    this.credits.replayDecision(request.reference).subscribe({
      next: ({ eventId }) => this.info.set(`Event ${eventId} of ${request.reference} sent again. The client still has one notification.`),
      error: (error: HttpErrorResponse) => this.info.set(errorMessageOf(error)),
    });
  }

  protected statusOf(value: string): CreditStatus | '' {
    return value === 'PENDING' || value === 'ACCEPTED' || value === 'REFUSED' ? value : '';
  }
}
