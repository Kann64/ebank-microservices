import {Component, computed, DestroyRef, inject, signal} from '@angular/core';
import {DatePipe} from '@angular/common';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {catchError, EMPTY, exhaustMap, forkJoin, Subscription, takeWhile, timer} from 'rxjs';
import {creditErrorMessage} from '../services/credits';
import {TelegramLinkCode, TelegramLinkState, TelegramService} from '../services/telegram';

const CHECK_EVERY_MS = 3000;

@Component({
  selector: 'app-telegram-link',
  imports: [DatePipe],
  templateUrl: './telegram-link.html',
})
export class TelegramLink {
  private telegram = inject(TelegramService);
  private destroyRef = inject(DestroyRef);
  private waiting?: Subscription;

  state = signal<TelegramLinkState | null>(null);
  code = signal<TelegramLinkCode | null>(null);
  botUsername = signal('');
  expired = signal(false);
  busy = signal(false);
  error = signal('');

  openUrl = computed(() => `https://t.me/${this.botUsername()}?start=${this.code()?.code}`);

  constructor() {
    this.telegram.state().pipe(takeUntilDestroyed()).subscribe({
      next: state => this.state.set(state),
      error: err => this.error.set(creditErrorMessage(err))
    });
  }

  protected createCode() {
    this.start();
    forkJoin([this.telegram.createCode(), this.telegram.botUsername()]).subscribe({
      next: ([code, username]) => {
        this.busy.set(false);
        this.expired.set(false);
        this.botUsername.set(username);
        this.code.set(code);
        this.waitForTelegram(code);
      },
      error: err => this.fail(err)
    });
  }

  protected unlink() {
    this.start();
    this.telegram.unlink().subscribe({
      next: () => {
        this.busy.set(false);
        this.state.set({linkedAt: null});
      },
      error: err => this.fail(err)
    });
  }

  /** The link is made in Telegram, so the page asks until it is there or the code expires. */
  private waitForTelegram(code: TelegramLinkCode) {
    this.waiting?.unsubscribe();
    this.waiting = timer(CHECK_EVERY_MS, CHECK_EVERY_MS).pipe(
      takeWhile(() => {
        this.expired.set(Date.now() > Date.parse(code.expiresAt));
        return !this.expired();
      }),
      exhaustMap(() => this.telegram.state().pipe(catchError(() => EMPTY))),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(state => {
      if (state.linkedAt) {
        this.waiting?.unsubscribe();
        this.code.set(null);
        this.state.set(state);
      }
    });
  }

  private start() {
    this.busy.set(true);
    this.error.set('');
  }

  private fail(err: Parameters<typeof creditErrorMessage>[0]) {
    this.busy.set(false);
    this.error.set(creditErrorMessage(err));
  }
}
