import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, switchMap, filter, map, Observable, of } from 'rxjs';

import { environment } from '../../../environments/environment';
import { ConfirmDialogComponent, ConfirmData } from '../../shared/dialogs/confirm-dialog.component';
import { ResidentDialogComponent, ResidentDialogResult } from '../../shared/dialogs/resident-dialog.component';

interface Resident {
  id: string; fullName: string; firstName: string; lastName: string; phone: string; email: string | null;
  idProofType: string; idNumberMasked: string; emergencyContactName: string | null; emergencyContactPhone: string | null;
  status: string; roomId: string | null; bedId: string | null; checkInDate: string | null; checkOutDate: string | null;
}

@Component({
  selector: 'app-resident-detail',
  standalone: true,
  imports: [DatePipe, RouterLink, MatButtonModule, MatCardModule, MatIconModule, MatProgressSpinnerModule, MatTableModule],
  template: `
    @if (resident(); as r) {
      <a routerLink="/residents">← Back to residents</a>
      <div class="page-head">
        <div>
          <h2>{{ r.fullName }}</h2>
          <span class="badge" [class]="'badge badge--' + statusClass(r.status)">{{ statusLabel(r.status) }}</span>
        </div>
        <div class="actions">
          <button mat-stroked-button type="button" (click)="edit(r)"><mat-icon>edit</mat-icon> Edit</button>
          @if (r.status === 'CHECKED_IN') {
            <button mat-flat-button color="warn" type="button" (click)="checkOut(r)"><mat-icon>logout</mat-icon> Check out</button>
          }
        </div>
      </div>

      <mat-card class="info">
        <span><b>Phone</b> {{ r.phone }}</span>
        <span><b>Email</b> {{ r.email ?? '-' }}</span>
        <span><b>ID proof</b> {{ r.idProofType.replace('_', ' ') }} {{ r.idNumberMasked }}</span>
        <span><b>Check-in</b> {{ r.checkInDate ? (r.checkInDate | date: 'mediumDate') : '-' }}</span>
        @if (r.checkOutDate) { <span><b>Checked out</b> {{ r.checkOutDate | date: 'mediumDate' }}</span> }
        <span><b>Emergency contact</b> {{ r.emergencyContactName ?? '-' }} {{ r.emergencyContactPhone ?? '' }}</span>
      </mat-card>

      <h3>History</h3>
      @if (history().length === 0) {
        <p class="muted">No history yet.</p>
      } @else {
        <table mat-table [dataSource]="history()" class="mat-elevation-z1 full-table">
          <ng-container matColumnDef="event"><th mat-header-cell *matHeaderCellDef>Event</th><td mat-cell *matCellDef="let h">{{ h.event }}</td></ng-container>
          <ng-container matColumnDef="at"><th mat-header-cell *matHeaderCellDef>When</th><td mat-cell *matCellDef="let h">{{ h.at | date: 'medium' }}</td></ng-container>
          <ng-container matColumnDef="detail"><th mat-header-cell *matHeaderCellDef>Details</th><td mat-cell *matCellDef="let h">{{ h.detail ?? '-' }}</td></ng-container>
          <tr mat-header-row *matHeaderRowDef="historyColumns"></tr>
          <tr mat-row *matRowDef="let row; columns: historyColumns"></tr>
        </table>
      }
    } @else if (error()) {
      <a routerLink="/residents">← Back to residents</a>
      <p class="error" role="alert">{{ error() }}</p>
    } @else {
      <mat-spinner diameter="36" />
    }
  `,
  styles: [
    `
      .actions { display: flex; gap: 8px; }
      .info { display: flex; flex-wrap: wrap; gap: 14px 28px; padding: 16px 20px; margin: 12px 0 20px; border-top: 4px solid #7c3aed; }
      .full-table { width: 100%; }
    `,
  ],
})
export class ResidentDetailComponent {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly api = environment.apiBaseUrl;
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';
  readonly historyColumns = ['event', 'at', 'detail'];

  readonly resident = signal<Resident | null>(null);
  readonly history = signal<{ event: string; at: string; detail?: string }[]>([]);
  readonly error = signal<string | null>(null);

  constructor() {
    this.reload();
  }

  reload(): void {
    forkJoin({
      resident: this.http.get<Resident>(`${this.api}/api/residents/${this.id}`),
      history: this.http.get<{ event: string; at: string; detail?: string }[]>(`${this.api}/api/residents/${this.id}/history`),
    }).subscribe({
      next: ({ resident, history }) => {
        this.resident.set(resident);
        this.history.set(history);
        this.error.set(null);
      },
      error: () => this.error.set('Resident could not be loaded.'),
    });
  }

  statusClass(status: string): string {
    return status === 'CHECKED_IN' ? 'vacant' : status === 'CHECKED_OUT' ? 'full' : 'partial';
  }

  statusLabel(status: string): string {
    return { CHECKED_IN: 'Checked in', CHECKED_OUT: 'Checked out', REGISTERED: 'Registered' }[status] ?? status;
  }

  edit(r: Resident): void {
    this.dialog
      .open<ResidentDialogComponent, { id: string; fullName: string }, ResidentDialogResult | null>(ResidentDialogComponent, {
        data: { id: r.id, fullName: r.fullName },
        width: '680px',
        maxWidth: '96vw',
      })
      .afterClosed()
      .subscribe((result) => {
        if (result) {
          this.snack.open('Resident updated.', 'OK', { duration: 3500 });
          this.reload();
        }
      });
  }

  checkOut(r: Resident): void {
    const data: ConfirmData = {
      title: `Check out ${r.fullName}?`,
      message: 'The bed will be released today and becomes available for the next resident. The rent invoice is not changed.',
      confirmLabel: 'Check out',
      danger: true,
    };
    this.dialog
      .open<ConfirmDialogComponent, ConfirmData, boolean>(ConfirmDialogComponent, { data, width: '460px', maxWidth: '96vw' })
      .afterClosed()
      .pipe(
        filter((ok) => ok === true),
        switchMap(() =>
          this.http.post(`${this.api}/api/residents/${r.id}/check-out`, { checkOutDate: new Date().toLocaleDateString('en-CA') }),
        ),
      )
      .subscribe({
        next: () => {
          this.snack.open(`${r.fullName} checked out. The bed is free.`, 'OK', { duration: 4000 });
          this.reload();
        },
        error: (err) => this.snack.open(err.error?.detail ?? 'Check-out failed. Please try again.', 'OK', { duration: 6000 }),
      });
  }
}
