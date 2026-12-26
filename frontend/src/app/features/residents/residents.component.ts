import { DatePipe } from '@angular/common';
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
import { Router } from '@angular/router';
import { EMPTY, Subject, catchError, interval, merge, startWith, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { REFRESH_INTERVAL_MS } from '../../core/live/refresh';
import { ResidentDialogComponent, ResidentDialogResult, ResidentRecord } from '../../shared/dialogs/resident-dialog.component';

interface Resident extends ResidentRecord { phone: string; email: string | null; status: string; checkInDate: string | null; }
interface Page<T> { content: T[]; totalElements: number; }

@Component({
  selector: 'app-residents',
  standalone: true,
  imports: [DatePipe, MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatTableModule, MatTooltipModule],
  template: `
    <div class="page-head">
      <div>
        <h2>Residents</h2>
        <p class="muted"><span class="live-dot"></span> {{ residents().length }} resident(s) · updates every 15 seconds</p>
      </div>
      <div class="actions">
        <button mat-stroked-button type="button" (click)="manual$.next()"><mat-icon>refresh</mat-icon> Refresh</button>
        <button mat-flat-button color="primary" type="button" (click)="add()"><mat-icon>person_add</mat-icon> Add resident</button>
      </div>
    </div>

    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

    @if (loading()) {
      <mat-spinner diameter="36" />
    } @else if (residents().length === 0) {
      <div class="empty">
        <mat-icon>groups</mat-icon>
        <h3>No residents yet</h3>
        <p class="muted">Register your first resident. You can assign a bed straight away.</p>
        <button mat-flat-button color="primary" type="button" (click)="add()"><mat-icon>person_add</mat-icon> Add resident</button>
      </div>
    } @else {
      <table mat-table [dataSource]="residents()" class="mat-elevation-z1 full-table">
        <ng-container matColumnDef="fullName">
          <th mat-header-cell *matHeaderCellDef>Name</th>
          <td mat-cell *matCellDef="let r"><strong>{{ r.fullName }}</strong></td>
        </ng-container>
        <ng-container matColumnDef="phone">
          <th mat-header-cell *matHeaderCellDef>Phone</th>
          <td mat-cell *matCellDef="let r">{{ r.phone }}</td>
        </ng-container>
        <ng-container matColumnDef="status">
          <th mat-header-cell *matHeaderCellDef>Status</th>
          <td mat-cell *matCellDef="let r"><span class="badge" [class]="'badge badge--' + statusClass(r.status)">{{ statusLabel(r.status) }}</span></td>
        </ng-container>
        <ng-container matColumnDef="checkInDate">
          <th mat-header-cell *matHeaderCellDef>Check-in</th>
          <td mat-cell *matCellDef="let r">{{ r.checkInDate ? (r.checkInDate | date: 'mediumDate') : '-' }}</td>
        </ng-container>
        <ng-container matColumnDef="actions">
          <th mat-header-cell *matHeaderCellDef></th>
          <td mat-cell *matCellDef="let r" class="actions-cell">
            <button mat-icon-button type="button" matTooltip="Edit resident" (click)="edit(r, $event)"><mat-icon>edit</mat-icon></button>
          </td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row class="clickable" *matRowDef="let row; columns: columns" (click)="open(row)"></tr>
      </table>
    }
  `,
  styles: [`.actions { display: flex; gap: 8px; }`],
})
export class ResidentsComponent {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly api = environment.apiBaseUrl;

  readonly manual$ = new Subject<void>();
  readonly columns = ['fullName', 'phone', 'status', 'checkInDate', 'actions'];

  readonly residents = signal<Resident[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  constructor() {
    merge(interval(REFRESH_INTERVAL_MS), this.manual$)
      .pipe(
        startWith(0),
        switchMap(() =>
          this.http.get<Page<Resident>>(`${this.api}/api/residents`, { params: { size: 100 } }).pipe(
            catchError(() => {
              this.error.set('Could not refresh residents. Showing the last loaded list.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((page) => {
        this.residents.set(page.content);
        this.error.set(null);
        this.loading.set(false);
      });
  }

  statusClass(status: string): string {
    return status === 'CHECKED_IN' ? 'vacant' : status === 'CHECKED_OUT' ? 'full' : 'partial';
  }

  statusLabel(status: string): string {
    return { CHECKED_IN: 'Checked in', CHECKED_OUT: 'Checked out', REGISTERED: 'Registered' }[status] ?? status;
  }

  add(): void {
    this.openDialog(null);
  }

  edit(row: Resident, event: Event): void {
    event.stopPropagation();
    this.openDialog({ id: row.id, fullName: row.fullName });
  }

  open(row: Resident): void {
    void this.router.navigate(['/residents', row.id]);
  }

  private openDialog(resident: ResidentRecord | null): void {
    this.dialog
      .open<ResidentDialogComponent, ResidentRecord | null, ResidentDialogResult | null>(ResidentDialogComponent, {
        data: resident,
        width: '680px',
        maxWidth: '96vw',
      })
      .afterClosed()
      .subscribe((result) => {
        if (result) {
          this.snack.open(result.warning ?? (resident ? 'Resident updated.' : 'Resident added.'), 'OK', { duration: 5000 });
          this.manual$.next();
        }
      });
  }
}
