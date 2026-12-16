import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { GATEWAY_URL } from '../api.config';
import { CreditRequest, CreditStats, Decision, Period, TelegramLinkCode, TelegramLinkStatus } from '../model/credit.model';

@Injectable({ providedIn: 'root' })
export class CreditService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(GATEWAY_URL)}/CREDIT-SERVICE/credits`;
  private readonly telegramUrl = `${inject(GATEWAY_URL)}/CREDIT-SERVICE/telegram`;

  // The service attaches the request to the signed-in client: no client id is sent
  submit(amount: number, durationMonths: number): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(this.url, { amount, durationMonths });
  }

  mine(): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(`${this.url}/mine`);
  }

  all(period: Period): Observable<CreditRequest[]> {
    return this.http.get<CreditRequest[]>(this.url, { params: paramsOf(period) });
  }

  stats(period: Period): Observable<CreditStats> {
    return this.http.get<CreditStats>(`${this.url}/stats`, { params: paramsOf({ from: period.from, to: period.to }) });
  }

  decide(reference: string, decision: Decision, reason: string): Observable<CreditRequest> {
    return this.http.post<CreditRequest>(`${this.url}/${encodeURIComponent(reference)}/decision`, { decision, reason });
  }

  // Telegram linking: the code belongs to the signed-in client, the bot never sees an E-Bank identity
  telegramLink(): Observable<TelegramLinkStatus> {
    return this.http.get<TelegramLinkStatus>(`${this.telegramUrl}/link`);
  }

  newTelegramCode(): Observable<TelegramLinkCode> {
    return this.http.post<TelegramLinkCode>(`${this.telegramUrl}/link-code`, {});
  }

  unlinkTelegram(): Observable<void> {
    return this.http.post<void>(`${this.telegramUrl}/unlink`, {});
  }

  replayDecision(reference: string): Observable<{ eventId: string }> {
    return this.http.post<{ eventId: string }>(`${this.url}/${encodeURIComponent(reference)}/events/replay`, {});
  }
}

function paramsOf(period: Period): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(period)) if (value) params = params.set(key, value);
  return params;
}
