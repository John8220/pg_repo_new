import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { rolesFromToken } from './jwt';

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
}

const STORAGE_KEY = 'pg.tokens';

/**
 * Holds the session. Refresh tokens stay in localStorage for now; an httpOnly cookie is the
 * safer option and is planned once the gateway serves the UI on the same origin.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly tokens = signal<TokenResponse | null>(this.readStored());

  readonly isLoggedIn = computed(() => this.tokens() !== null);
  readonly roles = computed(() => rolesFromToken(this.tokens()?.accessToken));

  accessToken(): string | null {
    return this.tokens()?.accessToken ?? null;
  }

  refreshToken(): string | null {
    return this.tokens()?.refreshToken ?? null;
  }

  hasAnyRole(required: readonly string[]): boolean {
    return this.roles().some((role) => required.includes(role));
  }

  login(email: string, password: string): Observable<void> {
    return this.http
      .post<TokenResponse>(`${environment.apiBaseUrl}/api/auth/login`, { email, password })
      .pipe(
        tap((t) => this.store(t)),
        map(() => undefined),
      );
  }

  refresh(): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>(`${environment.apiBaseUrl}/api/auth/refresh`, { refreshToken: this.refreshToken() })
      .pipe(tap((t) => this.store(t)));
  }

  /** Clears the local session first, so the user is signed out even if the server call fails. */
  logout(): Observable<void> {
    const refreshToken = this.refreshToken();
    this.clear();
    return this.http
      .post<void>(`${environment.apiBaseUrl}/api/auth/logout`, { refreshToken })
      .pipe(map(() => undefined));
  }

  clear(): void {
    this.tokens.set(null);
    localStorage.removeItem(STORAGE_KEY);
  }

  private store(t: TokenResponse): void {
    this.tokens.set(t);
    localStorage.setItem(STORAGE_KEY, JSON.stringify(t));
  }

  private readStored(): TokenResponse | null {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      return raw ? (JSON.parse(raw) as TokenResponse) : null;
    } catch {
      return null;
    }
  }
}
