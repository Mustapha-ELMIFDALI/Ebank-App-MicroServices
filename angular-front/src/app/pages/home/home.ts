import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Account, totalsOf, typeLabel } from '../../model/account.model';
import { RequestStatus } from '../../model/request-state.model';
import { AuthService } from '../../services/auth.service';
import { BankService } from '../../services/bank.service';
import { Notice } from '../../shared/notice/notice';

const initialsOf = (name: string) =>
  name
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('');

// Every figure comes from ebank-service and customer-service: nothing on this page is invented
@Component({
  selector: 'app-home',
  imports: [DatePipe, DecimalPipe, RouterLink, Notice],
  templateUrl: './home.html',
})
export class Home {
  protected readonly bank = inject(BankService);
  protected readonly auth = inject(AuthService);
  protected readonly Status = RequestStatus;
  protected readonly label = typeLabel;
  protected readonly initialsOf = initialsOf;

  private readonly accounts = computed(() => this.bank.accounts().items);
  protected readonly loaded = computed(() => this.bank.accounts().status === RequestStatus.SUCCESS);
  protected readonly totals = computed(() => totalsOf(this.accounts()));
  protected readonly counts = computed(() => ({
    current: this.accounts().filter((a) => a.type === 'CURRENT_ACCOUNT').length,
    saving: this.accounts().filter((a) => a.type === 'SAVING_ACCOUNT').length,
  }));
  protected readonly savingShare = computed(() => {
    const { total, saving } = this.totals();
    return total ? Math.round((saving / total) * 100) : 0;
  });

  // The card shows the largest account
  protected readonly featured = computed<Account | null>(() =>
    this.accounts().reduce<Account | null>((best, a) => (!best || a.balance > best.balance ? a : best), null),
  );
  protected readonly cardNumber = computed(() => {
    const digits = (this.featured()?.id ?? '').replace(/[^0-9a-f]/gi, '').toUpperCase().padEnd(16, '0').slice(0, 16);
    return `${digits.slice(0, 4)} •••• •••• ${digits.slice(12)}`;
  });

  protected readonly recent = computed(() =>
    [...this.accounts()].sort((a, b) => (a.createdAt < b.createdAt ? 1 : -1)).slice(0, 5),
  );

  // Balance held by each customer, largest first
  protected readonly byCustomer = computed(() => {
    const sums = new Map<number, number>();
    for (const a of this.accounts()) sums.set(a.customerId, (sums.get(a.customerId) ?? 0) + a.balance);
    const total = this.totals().total || 1;
    return [...sums.entries()]
      .map(([id, balance]) => ({ id, name: this.bank.ownerOf(id), balance, share: Math.round((balance / total) * 100) }))
      .sort((a, b) => b.balance - a.balance);
  });
  protected readonly bars = computed(() => {
    const rows = this.byCustomer().slice(0, 7);
    const max = Math.max(...rows.map((r) => r.balance), 1);
    return rows.map((r, i) => ({ ...r, height: Math.max(6, Math.round((r.balance / max) * 100)), top: i === 0 }));
  });
}
