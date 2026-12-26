import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTableModule } from '@angular/material/table';
import { Router } from '@angular/router';
import { EMPTY, Observable, Subject, catchError, forkJoin, interval, merge, of, startWith, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { REFRESH_INTERVAL_MS } from '../../core/live/refresh';

interface RoomResponse { id: string; code: string; name: string; capacity: number; }
interface Occupancy { occupied: number; available: number; maintenance: number; }
interface Page<T> { content: T[]; totalElements: number; }

interface DashboardData {
  rooms: RoomResponse[];
  occupancy: Occupancy[];
  residents: unknown[];
  workOrders: Page<unknown>;
  cleaning: Page<unknown>;
  summary: { totalDueMinor: number; totalPaidMinor: number; totalBalanceMinor: number; countByStatus: Record<string, number> };
}

interface RoomRow {
  id: string;
  code: string;
  capacity: number;
  occupied: number;
  available: number;
  state: 'full' | 'partial' | 'vacant';
  stateLabel: string;
}

interface Kpi { label: string; value: string; icon: string; color: string; }

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [DatePipe, MatButtonModule, MatCardModule, MatIconModule, MatTableModule, MatProgressSpinnerModule],
  template: `
    <div class="page-head">
      <div>
        <h2>Dashboard</h2>
        <p class="muted">
          <span class="live-dot"></span> Live. Updates every 15 seconds
          @if (updatedAt(); as t) { · last updated {{ t | date: 'shortTime' }} }
        </p>
      </div>
      <button mat-stroked-button type="button" (click)="manual$.next()">
        <mat-icon>refresh</mat-icon> Refresh now
      </button>
    </div>

    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }

    @if (loading()) {
      <mat-spinner diameter="36" />
    } @else {
      <div class="kpis">
        @for (k of kpis(); track k.label) {
          <mat-card class="kpi" [style.--accent]="k.color">
            <div class="kpi__icon"><mat-icon>{{ k.icon }}</mat-icon></div>
            <div>
              <span class="kpi__label">{{ k.label }}</span>
              <span class="kpi__value">{{ k.value }}</span>
            </div>
          </mat-card>
        }
      </div>

      <h3>Room occupancy</h3>
      <table mat-table [dataSource]="rooms()" class="mat-elevation-z1 room-table">
        <ng-container matColumnDef="code">
          <th mat-header-cell *matHeaderCellDef>Room</th>
          <td mat-cell *matCellDef="let r"><strong>{{ r.code }}</strong></td>
        </ng-container>
        <ng-container matColumnDef="capacity">
          <th mat-header-cell *matHeaderCellDef>Beds</th>
          <td mat-cell *matCellDef="let r">{{ r.capacity }}</td>
        </ng-container>
        <ng-container matColumnDef="occupied">
          <th mat-header-cell *matHeaderCellDef>Occupied</th>
          <td mat-cell *matCellDef="let r">{{ r.occupied }}</td>
        </ng-container>
        <ng-container matColumnDef="available">
          <th mat-header-cell *matHeaderCellDef>Available</th>
          <td mat-cell *matCellDef="let r">{{ r.available }}</td>
        </ng-container>
        <ng-container matColumnDef="status">
          <th mat-header-cell *matHeaderCellDef>Status</th>
          <td mat-cell *matCellDef="let r"><span class="badge" [class]="'badge badge--' + r.state">{{ r.stateLabel }}</span></td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="roomColumns"></tr>
        <tr mat-row class="clickable" *matRowDef="let row; columns: roomColumns" (click)="openRoom(row)"></tr>
      </table>
      @if (rooms().length === 0) {
        <p class="muted">No rooms yet. Add one from Rooms and Beds.</p>
      }
    }
  `,
  styles: [
    `
      .kpis { display: grid; grid-template-columns: repeat(auto-fill, minmax(190px, 1fr)); gap: 14px; margin-bottom: 20px; }
      .kpi {
        display: flex; align-items: center; gap: 14px; padding: 16px;
        border-left: 5px solid var(--accent); border-radius: 14px;
        background: linear-gradient(135deg, #ffffff 0%, color-mix(in srgb, var(--accent) 8%, white) 100%);
      }
      .kpi__icon {
        display: flex; padding: 10px; border-radius: 12px;
        background: color-mix(in srgb, var(--accent) 16%, white); color: var(--accent);
      }
      .kpi__label { display: block; color: #475569; font-size: 13px; }
      .kpi__value { display: block; font-size: 24px; font-weight: 700; color: #0f172a; }
      .room-table { width: 100%; }
      .live-dot {
        display: inline-block; width: 8px; height: 8px; border-radius: 50%;
        background: #16a34a; margin-right: 4px; animation: pulse 1.6s infinite;
      }
      @keyframes pulse { 0% { box-shadow: 0 0 0 0 rgba(22,163,74,.6); } 70% { box-shadow: 0 0 0 8px rgba(22,163,74,0); } 100% { box-shadow: 0 0 0 0 rgba(22,163,74,0); } }
    `,
  ],
})
export class DashboardComponent {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  readonly manual$ = new Subject<void>();

  readonly roomColumns = ['code', 'capacity', 'occupied', 'available', 'status'];
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly kpis = signal<Kpi[]>([]);
  readonly rooms = signal<RoomRow[]>([]);
  readonly updatedAt = signal<Date | null>(null);

  constructor() {
    merge(interval(REFRESH_INTERVAL_MS), this.manual$)
      .pipe(
        startWith(0),
        switchMap(() =>
          this.load().pipe(
            catchError(() => {
              this.error.set('Live update failed. Showing the last loaded data.');
              this.loading.set(false);
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((data) => this.apply(data));
  }

  openRoom(row: RoomRow): void {
    void this.router.navigate(['/rooms', row.id]);
  }

  private load(): Observable<DashboardData> {
    const api = environment.apiBaseUrl;
    const month = new Date().toLocaleDateString('en-CA').slice(0, 7);
    return this.http.get<Page<RoomResponse>>(`${api}/api/rooms`, { params: { size: 100 } }).pipe(
      switchMap((page) => {
        const rooms = page.content;
        const occupancy$ = rooms.length
          ? forkJoin(rooms.map((r) => this.http.get<Occupancy>(`${api}/api/rooms/${r.id}/occupancy`)))
          : of([] as Occupancy[]);
        return forkJoin({
          rooms: of(rooms),
          occupancy: occupancy$,
          residents: this.http.get<unknown[]>(`${api}/api/residents/active`),
          workOrders: this.http.get<Page<unknown>>(`${api}/api/work-orders`, { params: { status: 'OPEN', size: 1 } }),
          cleaning: this.http.get<Page<unknown>>(`${api}/api/cleaning-tasks`, { params: { status: 'OPEN', size: 1 } }),
          summary: this.http.get<{ totalDueMinor: number; totalPaidMinor: number; totalBalanceMinor: number; countByStatus: Record<string, number> }>(`${api}/api/invoices/summary`, { params: { month } }),
        });
      }),
    );
  }

  private apply(d: DashboardData): void {
    const rows: RoomRow[] = d.rooms.map((r, i) => {
      const o = d.occupancy[i];
      const state: RoomRow['state'] = o.occupied === 0 ? 'vacant' : o.available === 0 ? 'full' : 'partial';
      const stateLabel = { vacant: 'Vacant', partial: 'Partial', full: 'Full' }[state];
      return { id: r.id, code: r.code, capacity: r.capacity, occupied: o.occupied, available: o.available, state, stateLabel };
    });
    const sum = (f: (o: Occupancy) => number) => d.occupancy.reduce((t, o) => t + f(o), 0);
    const totalBeds = d.rooms.reduce((t, r) => t + r.capacity, 0);

    this.rooms.set(rows);
    this.kpis.set([
      { label: 'Total rooms', value: `${d.rooms.length}`, icon: 'meeting_room', color: '#7c3aed' },
      { label: 'Total beds', value: `${totalBeds}`, icon: 'bed', color: '#0891b2' },
      { label: 'Occupied beds', value: `${sum((o) => o.occupied)}`, icon: 'person', color: '#16a34a' },
      { label: 'Available beds', value: `${sum((o) => o.available)}`, icon: 'event_seat', color: '#2563eb' },
      { label: 'Maintenance beds', value: `${sum((o) => o.maintenance)}`, icon: 'construction', color: '#d97706' },
      { label: 'Residents checked in', value: `${d.residents.length}`, icon: 'groups', color: '#db2777' },
      { label: 'Open work orders', value: `${d.workOrders.totalElements}`, icon: 'build', color: '#ea580c' },
      { label: 'Open cleaning tasks', value: `${d.cleaning.totalElements}`, icon: 'cleaning_services', color: '#0d9488' },
      { label: 'Rent balance (this month)', value: `INR ${(d.summary.totalBalanceMinor / 100).toFixed(2)}`, icon: 'payments', color: '#4f46e5' },
      { label: 'Rent collected (this month)', value: `${d.summary.totalDueMinor ? Math.round((d.summary.totalPaidMinor / d.summary.totalDueMinor) * 100) : 0}%`, icon: 'trending_up', color: '#16a34a' },
      { label: 'Overdue invoices', value: `${d.summary.countByStatus['OVERDUE'] ?? 0}`, icon: 'warning', color: '#dc2626' },
    ]);
    this.error.set(null);
    this.loading.set(false);
    this.updatedAt.set(new Date());
  }
}
