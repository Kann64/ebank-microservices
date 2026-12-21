import {inject, Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {catchError, map, Observable, of} from 'rxjs';

export interface TelegramLinkState {
  /** null when no Telegram account is linked */
  linkedAt: string | null;
}

export interface TelegramLinkCode {
  code: string;
  expiresAt: string;
}

@Injectable({
  providedIn: 'root',
})
export class TelegramService {
  private http = inject(HttpClient);
  private url = 'http://localhost:9999/CREDIT-SERVICE/telegram-link';

  public state(): Observable<TelegramLinkState> {
    return this.http.get<TelegramLinkState>(this.url);
  }

  public createCode(): Observable<TelegramLinkCode> {
    return this.http.post<TelegramLinkCode>(this.url + '/code', null);
  }

  public unlink(): Observable<void> {
    return this.http.delete<void>(this.url);
  }

  /** Empty when the bot is stopped or has no Telegram token: the code can still be sent by hand. */
  public botUsername(): Observable<string> {
    return this.http.get<{username: string}>('http://localhost:9999/EBANK-BOT/telegram').pipe(
      map(bot => bot.username),
      catchError(() => of(''))
    );
  }
}
