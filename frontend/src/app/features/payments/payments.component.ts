import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { EMPTY, Subject, catchError, forkJoin, interval, merge, startWith, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { REFRESH_INTERVAL_MS } from '../../core/live/refresh';
import { PaymentDialogComponent, PaymentDialogData, PaymentOption } from '../../shared/dialogs/payment-dialog.component';

interface Invoice {
  id: string; residentId: string; billingMonth: string;
  amountDueMinor: number; amountPaidMinor: number; balanceMinor: number; status: string; dueDate: string;
}
interface Page<T> { content: T[]; totalElements: number; }
interface Resident { id: string; fullName: string; }

@Component({
  selector: 'app-payments',
  standalone: true,
  imports: [MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatTableModule, MatTooltipModule],
  template: `
    <div class="page-head">
      <div>
        <h2>Payments</h2>
        <p class="muted"><span class="live-dot"></span> {{ invoices().length }} rent invoice(s) · updates every 15 seconds</p>
      </div>
      <div class="actions">
        <button mat-stroked-button type="button" (click)="manual$.next()"><mat-icon>refresh</mat-icon> Refresh</button>
        <button mat-flat-button color="primary" type="button" (click)="record()"><mat-icon>payments</mat-icon> Record payment</button>
      </div>
    </div>

    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

    @if (loading()) {
      <mat-spinner diameter="36" />
    } @else if (invoices().length === 0) {
      <div class="empty">
        <mat-icon>receipt_long</mat-icon>
        <h3>No rent invoices yet</h3>
        <p class="muted">Invoices are created when a resident has a rent plan and checks in.</p>
      </div>
    } @else {
      <table mat-table [dataSource]="invoices()" class="mat-elevation-z1 full-table">
        <ng-container matColumnDef="resident">
          <th mat-header-cell *matHeaderCellDef>Resident</th>
          <td mat-cell *matCellDef="let i"><strong>{{ nameOf(i.residentId) }}</strong></td>
        </ng-container>
        <ng-container matColumnDef="billingMonth">
          <th mat-header-cell *matHeaderCellDef>Month</th>
          <td mat-cell *matCellDef="let i">{{ i.billingMonth }}</td>
        </ng-container>
        <ng-container matColumnDef="due">
          <th mat-header-cell *matHeaderCellDef>Due</th>
          <td mat-cell *matCellDef="let i">INR {{ inr(i.amountDueMinor) }}</td>
        </ng-container>
        <ng-container matColumnDef="paid">
          <th mat-header-cell *matHeaderCellDef>Paid</th>
          <td mat-cell *matCellDef="let i">INR {{ inr(i.amountPaidMinor) }}</td>
        </ng-container>
        <ng-container matColumnDef="balance">
          <th mat-header-cell *matHeaderCellDef>Balance</th>
          <td mat-cell *matCellDef="let i"><strong>INR {{ inr(i.balanceMinor) }}</strong></td>
        </ng-container>
        <ng-container matColumnDef="status">
          <th mat-header-cell *matHeaderCellDef>Status</th>
          <td mat-cell *matCellDef="let i"><span class="badge" [class]="'badge badge--' + badge(i.status)">{{ i.status }}</span></td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row *matRowDef="let row; columns: columns"></tr>
      </table>
      <p class="muted note">
        <mat-icon>info</mat-icon>
        Payments are permanent records. To correct one, record a new entry instead of editing it.
      </p>
    }
  `,
  styles: [
    `
      .actions { display: flex; gap: 8px; }
      .note { display: flex; align-items: center; gap: 6px; margin-top: 12px; font-size: 13px; }
      .note mat-icon { font-size: 18px; width: 18px; height: 18px; }
    `,
  ],
})
export class PaymentsComponent {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly api = environment.apiBaseUrl;

  readonly manual$ = new Subject<void>();
  readonly columns = ['resident', 'billingMonth', 'due', 'paid', 'balance', 'status'];

  readonly invoices = signal<Invoice[]>([]);
  private readonly names = signal<Map<string, string>>(new Map());
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  constructor() {
    merge(interval(REFRESH_INTERVAL_MS), this.manual$)
      .pipe(
        startWith(0),
        switchMap(() =>
          forkJoin({
            invoices: this.http.get<Page<Invoice>>(`${this.api}/api/invoices`, { params: { size: 100 } }),
            residents: this.http.get<Page<Resident>>(`${this.api}/api/residents`, { params: { size: 100 } }),
          }).pipe(
            catchError(() => {
              this.error.set('Could not refresh payments. Showing the last loaded list.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe(({ invoices, residents }) => {
        this.invoices.set(invoices.content);
        this.names.set(new Map(residents.content.map((r) => [r.id, r.fullName])));
        this.error.set(null);
        this.loading.set(false);
      });
  }

  nameOf(residentId: string): string {
    return this.names().get(residentId) ?? 'Resident';
  }

  inr(minor: number): string {
    return (minor / 100).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  badge(status: string): string {
    return { PAID: 'vacant', PARTIAL: 'partial', OVERDUE: 'full', PENDING: 'single' }[status] ?? 'single';
  }

  record(): void {
    const data: PaymentDialogData = {
      invoices: this.invoices()
        .filter((i) => i.balanceMinor > 0)
        .map((i): PaymentOption => ({
          id: i.id,
          label: `${this.nameOf(i.residentId)} · ${i.billingMonth} · balance INR ${this.inr(i.balanceMinor)}`,
          balanceMinor: i.balanceMinor,
        })),
    };
    this.dialog
      .open(PaymentDialogComponent, { data, width: '620px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((result) => {
        if (result) {
          this.snack.open(`Payment of INR ${this.inr(result.amountMinor)} recorded.`, 'OK', { duration: 4000 });
          this.manual$.next();
        }
      });
  }
}
