import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';

import { environment } from '../../../environments/environment';
import { NAME_MESSAGE, safeName } from '../../shared/validators/name.validator';

interface Settings {
  pgName: string; address: string; phone: string; gstNumber: string;
  defaultRentMinor: number; dueDay: number; lateFeeMinor: number; updatedAt: string | null;
}

const PHONE = /^$|^[+0-9\s()-]{6,20}$/;
const GST = /^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;

@Component({
  selector: 'app-settings',
  standalone: true,
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatCardModule, MatFormFieldModule, MatIconModule, MatInputModule, MatProgressSpinnerModule],
  template: `
    <div class="page-head">
      <div>
        <h2>Settings</h2>
        <p class="muted">Your PG details and billing defaults. Only admins can change these.</p>
      </div>
      @if (updatedAt(); as t) { <p class="muted">Last saved {{ t | date: 'medium' }}</p> }
    </div>

    @if (loading()) {
      <mat-spinner diameter="36" />
    } @else {
      <form [formGroup]="form" (ngSubmit)="save()" class="sections">
        <mat-card class="section" [class.section--first]="true">
          <div class="section__head"><mat-icon>apartment</mat-icon><div><h3>PG details</h3><p class="muted">Shown on receipts and notices.</p></div></div>
          <div class="grid">
            <mat-form-field class="full">
              <mat-label>PG name</mat-label>
              <input matInput formControlName="pgName" placeholder="Green Nest PG" />
              @if (form.controls.pgName.touched && form.controls.pgName.invalid) {
                <mat-error>{{ form.controls.pgName.hasError('required') ? 'Enter the PG name.' : nameMessage }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field class="full">
              <mat-label>Address</mat-label>
              <textarea matInput rows="2" formControlName="address"></textarea>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Phone</mat-label>
              <input matInput formControlName="phone" placeholder="+91 98765 43210" />
              @if (form.controls.phone.invalid && form.controls.phone.touched) { <mat-error>Enter a valid phone number.</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>GST number (optional)</mat-label>
              <input matInput formControlName="gstNumber" placeholder="22AAAAA0000A1Z5" />
              @if (form.controls.gstNumber.invalid && form.controls.gstNumber.touched) { <mat-error>Must be a 15-character GST number.</mat-error> }
            </mat-form-field>
          </div>
        </mat-card>

        <mat-card class="section">
          <div class="section__head"><mat-icon>payments</mat-icon><div><h3>Rent and billing</h3><p class="muted">Defaults for new rent invoices.</p></div></div>
          <div class="grid">
            <mat-form-field>
              <mat-label>Default monthly rent (INR)</mat-label>
              <input matInput type="number" min="0" step="0.01" formControlName="defaultRent" />
              <mat-hint>Used for new residents unless you set a rent for them</mat-hint>
              @if (form.controls.defaultRent.invalid && form.controls.defaultRent.touched) { <mat-error>Enter zero or more.</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Rent due day of month</mat-label>
              <input matInput type="number" min="1" max="28" formControlName="dueDay" />
              <mat-hint>1 to 28, so every month has this day</mat-hint>
              @if (form.controls.dueDay.invalid && form.controls.dueDay.touched) { <mat-error>Enter a day from 1 to 28.</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Late fee (INR)</mat-label>
              <input matInput type="number" min="0" step="0.01" formControlName="lateFee" />
              <mat-hint>Charged on overdue rent</mat-hint>
              @if (form.controls.lateFee.invalid && form.controls.lateFee.touched) { <mat-error>Enter zero or more.</mat-error> }
            </mat-form-field>
          </div>
        </mat-card>

        @if (error()) { <p class="error" role="alert">{{ error() }}</p> }

        <div class="savebar">
          <button mat-stroked-button type="button" (click)="reset()" [disabled]="saving()">Undo changes</button>
          <button mat-flat-button color="primary" type="submit" [disabled]="saving() || form.pristine">
            {{ saving() ? 'Saving...' : 'Save settings' }}
          </button>
        </div>
      </form>
    }
  `,
  styles: [
    `
      .sections { display: flex; flex-direction: column; gap: 16px; max-width: 880px; }
      .section { padding: 20px 24px; border-radius: 16px; }
      .section__head { display: flex; gap: 12px; align-items: flex-start; margin-bottom: 12px; }
      .section__head mat-icon { color: #7c3aed; background: #ede9fe; border-radius: 12px; padding: 8px; width: 40px; height: 40px; font-size: 24px; }
      .section__head h3 { margin: 0; }
      .section__head p { margin: 2px 0 0; font-size: 13px; }
      .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 0 16px; }
      .full { grid-column: 1 / -1; }
      .savebar { display: flex; justify-content: flex-end; gap: 8px; position: sticky; bottom: 0; padding: 12px 0; }
    `,
  ],
})
export class SettingsComponent {
  private readonly http = inject(HttpClient);
  private readonly fb = inject(FormBuilder);
  private readonly snack = inject(MatSnackBar);
  private readonly api = `${environment.apiBaseUrl}/api/settings`;
  readonly nameMessage = NAME_MESSAGE;

  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly updatedAt = signal<string | null>(null);
  private saved: Settings | null = null;

  readonly form = this.fb.nonNullable.group({
    pgName: ['', [Validators.required, Validators.maxLength(120), safeName()]],
    address: ['', Validators.maxLength(300)],
    phone: ['', Validators.pattern(PHONE)],
    gstNumber: ['', Validators.pattern(GST)],
    defaultRent: [0, [Validators.required, Validators.min(0)]],
    dueDay: [5, [Validators.required, Validators.min(1), Validators.max(28)]],
    lateFee: [0, [Validators.required, Validators.min(0)]],
  });

  constructor() {
    this.http.get<Settings>(this.api).subscribe({
      next: (s) => {
        this.saved = s;
        this.fill(s);
        this.updatedAt.set(s.updatedAt);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err.status === 403 ? 'Only admins and managers can view settings.' : 'Settings could not be loaded.');
        this.loading.set(false);
      },
    });
  }

  reset(): void {
    if (this.saved) this.fill(this.saved);
    this.error.set(null);
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    this.http
      .put<Settings>(this.api, {
        pgName: v.pgName.trim(),
        address: v.address.trim(),
        phone: v.phone.trim(),
        gstNumber: v.gstNumber.trim().toUpperCase(),
        defaultRentMinor: Math.round(v.defaultRent * 100),
        dueDay: v.dueDay,
        lateFeeMinor: Math.round(v.lateFee * 100),
      })
      .subscribe({
        next: (s) => {
          this.saving.set(false);
          this.saved = s;
          this.fill(s);
          this.updatedAt.set(s.updatedAt);
          this.snack.open('Settings saved.', 'OK', { duration: 3500 });
        },
        error: (err) => {
          this.saving.set(false);
          this.error.set(err.error?.detail ?? 'Settings could not be saved. Please try again.');
        },
      });
  }

  private fill(s: Settings): void {
    this.form.reset({
      pgName: s.pgName,
      address: s.address,
      phone: s.phone,
      gstNumber: s.gstNumber,
      defaultRent: s.defaultRentMinor / 100,
      dueDay: s.dueDay,
      lateFee: s.lateFeeMinor / 100,
    });
  }
}
