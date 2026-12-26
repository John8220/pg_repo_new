import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatTableModule } from '@angular/material/table';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { environment } from '../../../environments/environment';

interface WorkOrder {
  id: string;
  ticketNo: string;
  title: string;
  category: string;
  priority: string;
  status: string;
  createdAt: string;
}

interface Page<T> {
  content: T[];
  totalElements: number;
}

@Component({
  selector: 'app-work-orders',
  standalone: true,
  imports: [DatePipe, MatTableModule, MatProgressSpinnerModule],
  template: `
    <h2>Work orders</h2>
    @if (loading()) {
      <mat-spinner diameter="32" />
    } @else if (error()) {
      <p role="alert">{{ error() }}</p>
    } @else {
      <table mat-table [dataSource]="rows()" class="mat-elevation-z1">
        <ng-container matColumnDef="ticket"><th mat-header-cell *matHeaderCellDef>Ticket</th><td mat-cell *matCellDef="let r">{{ r.ticketNo }}</td></ng-container>
        <ng-container matColumnDef="title"><th mat-header-cell *matHeaderCellDef>Title</th><td mat-cell *matCellDef="let r">{{ r.title }}</td></ng-container>
        <ng-container matColumnDef="category"><th mat-header-cell *matHeaderCellDef>Category</th><td mat-cell *matCellDef="let r">{{ r.category }}</td></ng-container>
        <ng-container matColumnDef="priority"><th mat-header-cell *matHeaderCellDef>Priority</th><td mat-cell *matCellDef="let r">{{ r.priority }}</td></ng-container>
        <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>Status</th><td mat-cell *matCellDef="let r">{{ r.status }}</td></ng-container>
        <ng-container matColumnDef="created"><th mat-header-cell *matHeaderCellDef>Reported</th><td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'mediumDate' }}</td></ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row *matRowDef="let row; columns: columns"></tr>
      </table>
      <p>{{ total() }} work orders</p>
    }
  `,
})
export class WorkOrdersComponent {
  private readonly http = inject(HttpClient);

  readonly columns = ['ticket', 'title', 'category', 'priority', 'status', 'created'];
  readonly rows = signal<WorkOrder[]>([]);
  readonly total = signal(0);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  constructor() {
    this.http.get<Page<WorkOrder>>(`${environment.apiBaseUrl}/api/work-orders`, { params: { size: 20 } }).subscribe({
      next: (page) => {
        this.rows.set(page.content);
        this.total.set(page.totalElements);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Work orders could not be loaded.');
        this.loading.set(false);
      },
    });
  }
}
