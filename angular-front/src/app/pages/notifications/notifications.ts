import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { statusClass, statusLabel } from '../../model/credit.model';
import { NotificationService } from '../../services/notification.service';
import { Notice } from '../../shared/notice/notice';

@Component({
  selector: 'app-notifications',
  imports: [DatePipe, Notice],
  templateUrl: './notifications.html',
})
export class Notifications {
  protected readonly notifications = inject(NotificationService);
  protected readonly statusLabel = statusLabel;
  protected readonly statusClass = statusClass;

  constructor() {
    this.notifications.refresh();
  }
}
