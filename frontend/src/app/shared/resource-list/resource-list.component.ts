import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, Router } from '@angular/router';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { REFRESH_INTERVAL_MS } from '../../core/live/refresh';

export type ColumnFormat = 'text' | 'date' | 'money' | 'bool';

export interface ColumnDef {
  key: string;
  label: string;
  format?: ColumnFormat;
}

/** Route data for a list section. The endpoint is relative to the gateway. */
export interface ResourceConfig {
  title: string;
  path: string;
  columns: ColumnDef[];
  /** Adds ?date=today for endpoints that need a day, such as daily attendance. */
  todayParam?: boolean;
  /** Route prefix for the detail page. A row click opens `${rowLink}/${row.id}`. */
  rowLink?: string;
}

/** Accepts both a page of results and a plain list, so each endpoint can stay as the service defines it. */
type ListBody<T> = T[] | { content: T[]; totalElements: number };

@Component({
  selector: 'app-resource-list',
  standalone: true,
  imports: [DatePipe, DecimalPipe, MatTableModule, MatProgressSpinnerModule],
  template: `
    <div class="page-head">
      <div>
        <h2>{{ config.title }}</h2>
        <p class="muted"><span class="live-dot"></span> {{ total() }} record(s). Updates every 15 seconds</p>
      </div>
    </div>

    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

    @if (loading()) {
      <mat-spinner diameter="36" />
    } @else if (rows().length === 0) {
      <p class="muted">No records yet.</p>
    } @else {
      <table mat-table [dataSource]="rows()" class="mat-elevation-z1 list-table">
        @for (col of config.columns; track col.key) {
          <ng-container [matColumnDef]="col.key">
            <th mat-header-cell *matHeaderCellDef>{{ col.label }}</th>
            <td mat-cell *matCellDef="let r">
              @switch (col.format) {
                @case ('date') { {{ r[col.key] | date: 'mediumDate' }} }
                @case ('money') { INR {{ (r[col.key] ?? 0) / 100 | number: '1.2-2' }} }
                @case ('bool') { {{ r[col.key] ? 'Yes' : 'No' }} }
                @default { {{ r[col.key] ?? '-' }} }
              }
            </td>
          </ng-container>
        }
        <tr mat-header-row *matHeaderRowDef="columns()"></tr>
        <tr mat-row class="clickable" *matRowDef="let row; columns: columns()" (click)="open(row)"></tr>
      </table>
    }
  `,
  styles: [
    `
      .list-table { width: 100%; }
      .live-dot {
        display: inline-block; width: 8px; height: 8px; border-radius: 50%;
        background: #16a34a; margin-right: 4px; animation: pulse 1.6s infinite;
      }
      @keyframes pulse { 0% { box-shadow: 0 0 0 0 rgba(22,163,74,.6); } 70% { box-shadow: 0 0 0 8px rgba(22,163,74,0); } 100% { box-shadow: 0 0 0 0 rgba(22,163,74,0); } }
    `,
  ],
})
export class ResourceListComponent {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  readonly config: ResourceConfig = inject(ActivatedRoute).snapshot.data['resource'] as ResourceConfig;

  readonly columns = signal<string[]>(this.config.columns.map((c) => c.key));
  readonly rows = signal<Record<string, unknown>[]>([]);
  readonly total = signal(0);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  constructor() {
    interval(REFRESH_INTERVAL_MS)
      .pipe(
        startWith(0),
        switchMap(() => {
          let params = new HttpParams().set('size', 50);
          if (this.config.todayParam) {
            params = params.set('date', new Date().toLocaleDateString('en-CA'));
          }
          return this.http
            .get<ListBody<Record<string, unknown>>>(`${environment.apiBaseUrl}${this.config.path}`, { params })
            .pipe(
              catchError((err) => {
                this.error.set(err.status === 403 ? 'You do not have access to this section.' : 'Could not refresh records. Showing the last loaded list.');
                this.loading.set(false);
                return EMPTY;
              }),
            );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((body) => {
        const items = Array.isArray(body) ? body : body.content;
        this.rows.set(items);
        this.total.set(Array.isArray(body) ? items.length : body.totalElements);
        this.error.set(null);
        this.loading.set(false);
      });
  }

  open(row: Record<string, unknown>): void {
    if (this.config.rowLink && row['id']) {
      void this.router.navigate([this.config.rowLink, row['id']]);
    }
  }
}
