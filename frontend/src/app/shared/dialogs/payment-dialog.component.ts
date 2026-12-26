import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';

import { environment } from '../../../environments/environment';

export interface PaymentOption { id: string; label: string; balanceMinor: number; }
export interface PaymentDialogData { invoices: PaymentOption[]; }
export interface PaymentDialogResult { amountMinor: number; }

const METHODS = ['UPI', 'CASH', 'CARD', 'BANK_TRANSFER', 'CHEQUE'] as const;

@Component({
  selector: 'app-payment-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  template: `
    <div class="dlg">
      <div class="dlg__head">
        <div class="dlg__icon dlg__icon--green"><mat-icon>payments</mat-icon></div>
        <div>
          <h2 mat-dialog-title>Record a payment</h2>
          <p class="muted">Partial payments are fine. The balance updates straight away.</p>
        </div>
      </div>

      @if (data.invoices.length === 0) {
        <div class="dlg__body"><p class="muted full">There are no unpaid invoices right now.</p></div>
        <div class="dlg__actions"><button mat-button type="button" mat-dialog-close>Close</button></div>
      } @else {
        <form [formGroup]="form" (ngSubmit)="save()">
          <div class="dlg__body">
            <mat-form-field class="full">
              <mat-label>Invoice</mat-label>
              <mat-select formControlName="invoiceId">
                @for (inv of data.invoices; track inv.id) { <mat-option [value]="inv.id">{{ inv.label }}</mat-option> }
              </mat-select>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Amount (INR)</mat-label>
              <input matInput type="number" min="1" step="0.01" formControlName="amount" />
              @if (form.controls.amount.invalid && form.controls.amount.touched) { <mat-error>Enter an amount above zero.</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Method</mat-label>
              <mat-select formControlName="method">
                @for (m of methods; track m) { <mat-option [value]="m">{{ m.replace('_', ' ') }}</mat-option> }
              </mat-select>
            </mat-form-field>
            <mat-form-field class="full">
              <mat-label>Reference (UPI ID, cheque no., etc.)</mat-label>
              <input matInput formControlName="reference" />
            </mat-form-field>
            @if (error()) { <p class="error full" role="alert">{{ error() }}</p> }
          </div>

          <div class="dlg__actions">
            <button mat-button type="button" mat-dialog-close>Cancel</button>
            <button mat-flat-button color="primary" type="submit" [disabled]="saving()">
              {{ saving() ? 'Saving...' : 'Save payment' }}
            </button>
          </div>
        </form>
      }
    </div>
  `,
})
export class PaymentDialogComponent {
  private readonly http = inject(HttpClient);
  private readonly fb = inject(FormBuilder);
  private readonly ref = inject<MatDialogRef<PaymentDialogComponent, PaymentDialogResult | null>>(MatDialogRef);
  private readonly api = environment.apiBaseUrl;

  readonly data = inject<PaymentDialogData>(MAT_DIALOG_DATA);
  readonly methods = METHODS;
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    invoiceId: [this.data.invoices[0]?.id ?? '', Validators.required],
    amount: [0, [Validators.required, Validators.min(0.01)]],
    method: ['UPI', Validators.required],
    reference: ['', Validators.maxLength(100)],
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const amountMinor = Math.round(v.amount * 100);
    const invoice = this.data.invoices.find((i) => i.id === v.invoiceId);
    if (invoice && amountMinor > invoice.balanceMinor) {
      this.error.set(`The amount is more than the balance of INR ${(invoice.balanceMinor / 100).toFixed(2)}.`);
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.http
      .post(`${this.api}/api/invoices/${v.invoiceId}/payments`, {
        amountMinor,
        method: v.method,
        reference: v.reference.trim() || null,
        idempotencyKey: crypto.randomUUID(),
      })
      .subscribe({
        next: () => this.ref.close({ amountMinor }),
        error: (err) => {
          this.saving.set(false);
          this.error.set(err.error?.detail ?? 'The payment could not be recorded. Please try again.');
        },
      });
  }
}
