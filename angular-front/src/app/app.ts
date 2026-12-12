import { DatePipe } from '@angular/common';
import { Component, ElementRef, computed, effect, inject, signal, untracked, viewChild } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { BankNotification } from './model/credit.model';
import { AuthService } from './services/auth.service';
import { BankService } from './services/bank.service';
import { ChatService } from './services/chat.service';
import { LoadingService } from './services/loading.service';
import { NotificationService } from './services/notification.service';
import { ThemeService } from './services/theme.service';

interface Page {
  path: string;
  label: string;
  icon: string;
}

@Component({
  selector: 'app-root',
  imports: [DatePipe, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  host: { '(document:keydown.escape)': 'closePanels()', '(document:click)': 'outside($event)' },
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly loading = inject(LoadingService);
  protected readonly theme = inject(ThemeService);
  protected readonly notifications = inject(NotificationService);
  private readonly router = inject(Router);
  private readonly bell = viewChild<ElementRef<HTMLElement>>('bell');

  protected readonly menuOpen = signal(false);
  protected readonly bellOpen = signal(false);

  // each role sees its own pages; the services refuse the others anyway
  protected readonly mainMenu = computed<Page[]>(() => [
    { path: '/', label: 'Dashboard', icon: 'bi-grid' },
    { path: '/accounts', label: 'Accounts', icon: 'bi-credit-card-2-front' },
    { path: '/customers', label: 'Customers', icon: 'bi-people' },
    ...(this.auth.isClient()
      ? [
          { path: '/credits', label: 'Credit', icon: 'bi-cash-coin' },
          { path: '/notifications', label: 'Notifications', icon: 'bi-bell' },
        ]
      : []),
    ...(this.auth.isAdvisor() ? [{ path: '/advisor', label: 'Advisor', icon: 'bi-clipboard-check' }] : []),
  ]);
  protected readonly others: Page[] = [
    { path: '/bot', label: 'Assistant', icon: 'bi-stars' },
    { path: '/network', label: 'Services', icon: 'bi-diagram-3' },
  ];

  protected readonly firstName = computed(() => (this.auth.user()?.name ?? '').split(' ')[0] || 'there');
  protected readonly initials = computed(() =>
    (this.auth.user()?.name ?? '?')
      .split(/\s+/)
      .slice(0, 2)
      .map((part) => part.charAt(0).toUpperCase())
      .join(''),
  );
  protected readonly latest = computed(() => this.notifications.items().slice(0, 6));

  constructor() {
    const bank = inject(BankService);
    const chat = inject(ChatService);
    let wasSignedIn = false;
    effect(() => {
      const signedIn = this.auth.signedIn();
      untracked(() => {
        if (signedIn) {
          bank.refresh();
          if (this.auth.isClient()) this.notifications.start();
        } else if (wasSignedIn) {
          // nothing of the previous user stays on screen or in memory
          bank.clear();
          chat.restart();
          this.notifications.stop();
          this.closePanels();
          void this.router.navigate(['/login']);
        }
        wasSignedIn = signedIn;
      });
    });
    this.router.events.pipe(filter((event) => event instanceof NavigationEnd)).subscribe(() => this.closePanels());
  }

  protected search(words: string, event: Event): void {
    event.preventDefault();
    void this.router.navigate(['/accounts'], { queryParams: { q: words.trim() || null } });
  }

  protected toggleBell(): void {
    this.bellOpen.update((open) => !open);
    if (this.bellOpen()) this.notifications.refresh();
  }

  protected openNotification(item: BankNotification): void {
    if (!item.seen) this.notifications.markSeen(item.id);
    void this.router.navigate(['/credits']);
  }

  protected closePanels(): void {
    this.bellOpen.set(false);
    this.menuOpen.set(false);
  }

  protected outside(event: Event): void {
    if (this.bellOpen() && !this.bell()?.nativeElement.contains(event.target as Node)) this.bellOpen.set(false);
  }

  // A plain #main link would resolve against <base href="/"> and leave the page
  protected skipToContent(main: HTMLElement, event: Event): void {
    event.preventDefault();
    main.focus();
  }
}
