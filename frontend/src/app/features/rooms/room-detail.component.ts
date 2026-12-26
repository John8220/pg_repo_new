import { DatePipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EMPTY, Observable, Subject, catchError, forkJoin, interval, map, merge, of, startWith, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { RoomDialogComponent } from '../../shared/dialogs/room-dialog.component';
import { REFRESH_INTERVAL_MS } from '../../core/live/refresh';

interface Room { id: string; code: string; name: string; floor: number; type: string; capacity: number; }
interface Bed { id: string; bedNumber: string; status: string; currentResidentId: string | null; }
interface Occupancy { occupied: number; available: number; maintenance: number; }
interface Resident {
  id: string; fullName: string; phone: string; checkInDate: string | null;
  emergencyContactName: string | null; emergencyContactPhone: string | null; roomId: string | null;
}
interface Invoice { id: string; residentId: string; billingMonth: string; balanceMinor: number; status: string; }
interface Payment {
  id: string; invoiceId: string; residentId: string; amountMinor: number; method: string;
  reference: string | null; receiptNo: string; receivedAt: string; recordedBy: string;
}
interface Page<T> { content: T[]; totalElements: number; }

interface BedRow {
  bedId: string; bedNumber: string; bedStatus: string; residentName: string; phone: string;
  checkIn: string | null; emergency: string; invoiceStatus: string; balanceMinor: number; lastPaid: string | null;
}
interface PaymentRow {
  receivedAt: string; residentName: string; bedNumber: string; billingMonth: string;
  amountMinor: number; method: string; reference: string; receiptNo: string; recordedBy: string;
}
interface RoomView {
  room: Room; occupancy: Occupancy; beds: BedRow[]; payments: PaymentRow[]; totalCollectedMinor: number;
}

interface ResidentDetail { resident: Resident; invoices: Invoice[]; payments: Payment[]; }

@Component({
  selector: 'app-room-detail',
  standalone: true,
  imports: [DatePipe, RouterLink, MatButtonModule, MatCardModule, MatIconModule, MatTableModule, MatProgressSpinnerModule],
  template: `
    @if (view(); as v) {
      <a routerLink="/rooms">← Back to rooms</a>
      <div class="page-head">
        <div>
          <h2>Room {{ v.room.code }} <small class="muted">{{ v.room.name }}</small></h2>
          <p class="muted"><span class="live-dot"></span> Live. Updates every 15 seconds
            @if (updatedAt(); as t) { · last updated {{ t | date: 'shortTime' }} }
          </p>
        </div>
        <div class="actions">
          <button mat-stroked-button type="button" (click)="manual$.next()"><mat-icon>refresh</mat-icon> Refresh now</button>
          <button mat-flat-button color="primary" type="button" (click)="editRoom(v.room)"><mat-icon>edit</mat-icon> Edit room</button>
        </div>
      </div>

      <mat-card class="info">
        <span><b>Floor</b> {{ v.room.floor }}</span>
        <span><b>Type</b> {{ v.room.type }}</span>
        <span><b>Beds</b> {{ v.room.capacity }}</span>
        <span><b>Occupied</b> {{ v.occupancy.occupied }}</span>
        <span><b>Available</b> {{ v.occupancy.available }}</span>
        <span><b>Maintenance</b> {{ v.occupancy.maintenance }}</span>
        <span><b>Rent collected here</b> INR {{ inr(v.totalCollectedMinor) }}</span>
      </mat-card>

      <h3>Who lives here</h3>
      <table mat-table [dataSource]="v.beds" class="mat-elevation-z1 full-table">
        <ng-container matColumnDef="bed">
          <th mat-header-cell *matHeaderCellDef>Bed</th>
          <td mat-cell *matCellDef="let b"><strong>{{ b.bedNumber }}</strong></td>
        </ng-container>
        <ng-container matColumnDef="resident">
          <th mat-header-cell *matHeaderCellDef>Resident</th>
          <td mat-cell *matCellDef="let b">
            @if (b.residentName) { {{ b.residentName }} } @else { <span class="badge badge--vacant">Vacant</span> }
          </td>
        </ng-container>
        <ng-container matColumnDef="phone">
          <th mat-header-cell *matHeaderCellDef>Phone</th>
          <td mat-cell *matCellDef="let b">{{ b.phone || '-' }}</td>
        </ng-container>
        <ng-container matColumnDef="checkIn">
          <th mat-header-cell *matHeaderCellDef>Check-in</th>
          <td mat-cell *matCellDef="let b">{{ b.checkIn ? (b.checkIn | date: 'mediumDate') : '-' }}</td>
        </ng-container>
        <ng-container matColumnDef="rent">
          <th mat-header-cell *matHeaderCellDef>Rent this month</th>
          <td mat-cell *matCellDef="let b">
            @if (b.invoiceStatus) {
              <span class="badge" [class]="'badge badge--' + rentClass(b.invoiceStatus)">{{ b.invoiceStatus }}</span>
              <span class="muted"> balance INR {{ inr(b.balanceMinor) }}</span>
            } @else { - }
          </td>
        </ng-container>
        <ng-container matColumnDef="lastPaid">
          <th mat-header-cell *matHeaderCellDef>Last paid on</th>
          <td mat-cell *matCellDef="let b">{{ b.lastPaid ? (b.lastPaid | date: 'medium') : 'No payment yet' }}</td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="bedColumns"></tr>
        <tr mat-row *matRowDef="let row; columns: bedColumns"></tr>
      </table>

      <h3>Rent payments in this room</h3>
      @if (v.payments.length === 0) {
        <p class="muted">No payments recorded for residents of this room yet.</p>
      } @else {
        <table mat-table [dataSource]="v.payments" class="mat-elevation-z1 full-table">
          <ng-container matColumnDef="receivedAt">
            <th mat-header-cell *matHeaderCellDef>Paid on</th>
            <td mat-cell *matCellDef="let p">{{ p.receivedAt | date: 'medium' }}</td>
          </ng-container>
          <ng-container matColumnDef="resident">
            <th mat-header-cell *matHeaderCellDef>Resident</th>
            <td mat-cell *matCellDef="let p"><strong>{{ p.residentName }}</strong></td>
          </ng-container>
          <ng-container matColumnDef="bed">
            <th mat-header-cell *matHeaderCellDef>Bed</th>
            <td mat-cell *matCellDef="let p">{{ p.bedNumber }}</td>
          </ng-container>
          <ng-container matColumnDef="month">
            <th mat-header-cell *matHeaderCellDef>For month</th>
            <td mat-cell *matCellDef="let p">{{ p.billingMonth }}</td>
          </ng-container>
          <ng-container matColumnDef="amount">
            <th mat-header-cell *matHeaderCellDef>Amount</th>
            <td mat-cell *matCellDef="let p"><strong>INR {{ inr(p.amountMinor) }}</strong></td>
          </ng-container>
          <ng-container matColumnDef="method">
            <th mat-header-cell *matHeaderCellDef>Method</th>
            <td mat-cell *matCellDef="let p">{{ p.method.replace('_', ' ') }}</td>
          </ng-container>
          <ng-container matColumnDef="reference">
            <th mat-header-cell *matHeaderCellDef>Reference</th>
            <td mat-cell *matCellDef="let p">{{ p.reference || '-' }}</td>
          </ng-container>
          <ng-container matColumnDef="receiptNo">
            <th mat-header-cell *matHeaderCellDef>Receipt</th>
            <td mat-cell *matCellDef="let p">{{ p.receiptNo }}</td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="payColumns"></tr>
          <tr mat-row *matRowDef="let row; columns: payColumns"></tr>
        </table>
      }
    } @else if (error()) {
      <a routerLink="/rooms">← Back to rooms</a>
      <p class="error" role="alert">{{ error() }}</p>
    } @else {
      <mat-spinner diameter="36" />
    }
  `,
  styles: [
    `
      .actions { display: flex; gap: 8px; }
      .info { display: flex; flex-wrap: wrap; gap: 14px 28px; padding: 16px 20px; margin: 12px 0 20px; border-top: 4px solid #0891b2; }
      .full-table { width: 100%; margin-bottom: 16px; }
      .live-dot {
        display: inline-block; width: 8px; height: 8px; border-radius: 50%;
        background: #16a34a; margin-right: 4px; animation: pulse 1.6s infinite;
      }
      @keyframes pulse { 0% { box-shadow: 0 0 0 0 rgba(22,163,74,.6); } 70% { box-shadow: 0 0 0 8px rgba(22,163,74,0); } 100% { box-shadow: 0 0 0 0 rgba(22,163,74,0); } }
    `,
  ],
})
export class RoomDetailComponent {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiBaseUrl;
  private readonly roomId = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  readonly manual$ = new Subject<void>();
  readonly bedColumns = ['bed', 'resident', 'phone', 'checkIn', 'rent', 'lastPaid'];
  readonly payColumns = ['receivedAt', 'resident', 'bed', 'month', 'amount', 'method', 'reference', 'receiptNo'];

  readonly view = signal<RoomView | null>(null);
  readonly error = signal<string | null>(null);
  readonly updatedAt = signal<Date | null>(null);

  constructor() {
    merge(interval(REFRESH_INTERVAL_MS), this.manual$)
      .pipe(
        startWith(0),
        switchMap(() =>
          this.load().pipe(
            catchError(() => {
              this.error.set('Room details could not be loaded. Retrying shortly.');
              return EMPTY;
            }),
          ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((v) => {
        this.view.set(v);
        this.error.set(null);
        this.updatedAt.set(new Date());
      });
  }

  editRoom(room: Room): void {
    this.dialog
      .open(RoomDialogComponent, { data: room, width: '620px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((saved) => {
        if (saved) {
          this.snack.open('Room updated.', 'OK', { duration: 3500 });
          this.manual$.next();
        }
      });
  }

  inr(minor: number): string {
    return (minor / 100).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  rentClass(status: string): string {
    return { PAID: 'vacant', PARTIAL: 'partial', OVERDUE: 'full', PENDING: 'single' }[status] ?? 'single';
  }

  private load(): Observable<RoomView> {
    const base = `${this.api}/api/rooms/${this.roomId}`;
    return forkJoin({
      room: this.http.get<Room>(base),
      beds: this.http.get<Bed[]>(`${base}/beds`),
      occupancy: this.http.get<Occupancy>(`${base}/occupancy`),
      residents: this.http
        .get<Resident[]>(`${this.api}/api/residents/active`)
        .pipe(map((list) => list.filter((r) => r.roomId === this.roomId))),
    }).pipe(
      switchMap(({ room, beds, occupancy, residents }) => {
        const details$ = residents.length
          ? forkJoin(residents.map((r) => this.residentDetail(r)))
          : of([] as ResidentDetail[]);
        return details$.pipe(map((details) => this.assemble(room, beds, occupancy, details)));
      }),
    );
  }

  private residentDetail(resident: Resident): Observable<ResidentDetail> {
    const invoices$ = this.http.get<Page<Invoice>>(`${this.api}/api/invoices`, {
      params: new HttpParams().set('residentId', resident.id).set('size', 50),
    });
    const payments$ = this.http.get<Payment[]>(`${this.api}/api/residents/${resident.id}/payments`);
    return forkJoin({ invoices: invoices$, payments: payments$ }).pipe(
      map(({ invoices, payments }) => ({ resident, invoices: invoices.content, payments })),
    );
  }

  private assemble(room: Room, beds: Bed[], occupancy: Occupancy, details: ResidentDetail[]): RoomView {
    const byResident = new Map(details.map((d) => [d.resident.id, d]));
    const bedNumber = new Map(beds.map((b) => [b.currentResidentId, b.bedNumber]));
    const thisMonth = new Date().toLocaleDateString('en-CA').slice(0, 7);

    const bedRows: BedRow[] = beds.map((b) => {
      const d = b.currentResidentId ? byResident.get(b.currentResidentId) : undefined;
      const current = d?.invoices.find((i) => i.billingMonth === thisMonth) ?? d?.invoices[0];
      const lastPayment = d?.payments.reduce<Payment | null>((latest, p) => (!latest || p.receivedAt > latest.receivedAt ? p : latest), null);
      return {
        bedId: b.id,
        bedNumber: b.bedNumber,
        bedStatus: b.status,
        residentName: d?.resident.fullName ?? '',
        phone: d?.resident.phone ?? '',
        checkIn: d?.resident.checkInDate ?? null,
        emergency: d?.resident.emergencyContactName ?? '',
        invoiceStatus: current?.status ?? '',
        balanceMinor: current?.balanceMinor ?? 0,
        lastPaid: lastPayment?.receivedAt ?? null,
      };
    });

    const payments: PaymentRow[] = details
      .flatMap((d) =>
        d.payments.map((p) => ({
          receivedAt: p.receivedAt,
          residentName: d.resident.fullName,
          bedNumber: bedNumber.get(d.resident.id) ?? '-',
          billingMonth: d.invoices.find((i) => i.id === p.invoiceId)?.billingMonth ?? '-',
          amountMinor: p.amountMinor,
          method: p.method,
          reference: p.reference ?? '',
          receiptNo: p.receiptNo,
          recordedBy: p.recordedBy,
        })),
      )
      .sort((a, b) => (a.receivedAt < b.receivedAt ? 1 : -1));

    return {
      room,
      occupancy,
      beds: bedRows,
      payments,
      totalCollectedMinor: payments.reduce((t, p) => t + p.amountMinor, 0),
    };
  }
}
