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
import { RoomDialogComponent, RoomRecord } from '../../shared/dialogs/room-dialog.component';

interface Page<T> { content: T[]; totalElements: number; }
interface RoomListItem extends RoomRecord { active: boolean; }

@Component({
  selector: 'app-rooms',
  standalone: true,
  imports: [MatButtonModule, MatIconModule, MatProgressSpinnerModule, MatTableModule, MatTooltipModule],
  template: `
    <div class="page-head">
      <div>
        <h2>Rooms and beds</h2>
        <p class="muted"><span class="live-dot"></span> {{ rooms().length }} room(s) · updates every 15 seconds</p>
      </div>
      <div class="actions">
        <button mat-stroked-button type="button" (click)="manual$.next()"><mat-icon>refresh</mat-icon> Refresh</button>
        <button mat-flat-button color="primary" type="button" (click)="add()"><mat-icon>add</mat-icon> Add room</button>
      </div>
    </div>

    @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

    @if (loading()) {
      <mat-spinner diameter="36" />
    } @else if (rooms().length === 0) {
      <div class="empty">
        <mat-icon>meeting_room</mat-icon>
        <h3>No rooms yet</h3>
        <p class="muted">Add your first room. Its beds are created automatically.</p>
        <button mat-flat-button color="primary" type="button" (click)="add()"><mat-icon>add</mat-icon> Add room</button>
      </div>
    } @else {
      <table mat-table [dataSource]="rooms()" class="mat-elevation-z1 full-table">
        <ng-container matColumnDef="code">
          <th mat-header-cell *matHeaderCellDef>Code</th>
          <td mat-cell *matCellDef="let r"><strong>{{ r.code }}</strong></td>
        </ng-container>
        <ng-container matColumnDef="name">
          <th mat-header-cell *matHeaderCellDef>Name</th>
          <td mat-cell *matCellDef="let r">{{ r.name }}</td>
        </ng-container>
        <ng-container matColumnDef="floor">
          <th mat-header-cell *matHeaderCellDef>Floor</th>
          <td mat-cell *matCellDef="let r">{{ r.floor }}</td>
        </ng-container>
        <ng-container matColumnDef="type">
          <th mat-header-cell *matHeaderCellDef>Type</th>
          <td mat-cell *matCellDef="let r"><span class="badge" [class]="'badge badge--' + r.type.toLowerCase()">{{ r.type }}</span></td>
        </ng-container>
        <ng-container matColumnDef="capacity">
          <th mat-header-cell *matHeaderCellDef>Beds</th>
          <td mat-cell *matCellDef="let r">{{ r.capacity }}</td>
        </ng-container>
        <ng-container matColumnDef="active">
          <th mat-header-cell *matHeaderCellDef>Active</th>
          <td mat-cell *matCellDef="let r">
            <span class="badge" [class]="r.active ? 'badge badge--vacant' : 'badge badge--full'">{{ r.active ? 'Yes' : 'No' }}</span>
          </td>
        </ng-container>
        <ng-container matColumnDef="actions">
          <th mat-header-cell *matHeaderCellDef></th>
          <td mat-cell *matCellDef="let r" class="actions-cell">
            <button mat-icon-button type="button" matTooltip="Edit room" (click)="edit(r, $event)"><mat-icon>edit</mat-icon></button>
          </td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row class="clickable" *matRowDef="let row; columns: columns" (click)="open(row)"></tr>
      </table>
    }
  `,
  styles: [`.actions { display: flex; gap: 8px; }`],
})
export class RoomsComponent {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly api = `${environment.apiBaseUrl}/api/rooms`;

  readonly manual$ = new Subject<void>();
  readonly columns = ['code', 'name', 'floor', 'type', 'capacity', 'active', 'actions'];

  readonly rooms = signal<RoomListItem[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  constructor() {
    merge(interval(REFRESH_INTERVAL_MS), this.manual$)
      .pipe(
        startWith(0),
        switchMap(() =>
          this.http.get<Page<RoomListItem>>(this.api, { params: { size: 100 } }).pipe(
            catchError(() => {
              this.error.set('Could not refresh rooms. Showing the last loaded list.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((page) => {
        this.rooms.set(page.content);
        this.error.set(null);
        this.loading.set(false);
      });
  }

  add(): void {
    this.openDialog(null, 'Room added.');
  }

  edit(row: RoomRecord, event: Event): void {
    event.stopPropagation();
    this.openDialog(row, 'Room updated.');
  }

  open(row: RoomRecord): void {
    void this.router.navigate(['/rooms', row.id]);
  }

  private openDialog(room: RoomRecord | null, done: string): void {
    this.dialog
      .open(RoomDialogComponent, { data: room, width: '620px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((saved) => {
        if (saved) {
          this.snack.open(done, 'OK', { duration: 3500 });
          this.manual$.next();
        }
      });
  }
}
