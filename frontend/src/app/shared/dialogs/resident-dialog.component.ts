import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { catchError, map, of, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { NAME_MESSAGE, safeName } from '../validators/name.validator';

export interface ResidentRecord { id: string; fullName: string; }
export interface ResidentDialogResult { warning: string | null; }

interface ResidentDetail {
  firstName: string; lastName: string; phone: string; email: string | null;
  emergencyContactName: string | null; emergencyContactPhone: string | null;
}
interface Bed { id: string; roomId: string; bedNumber: string; }
interface Page<T> { content: T[]; totalElements: number; }

const ID_TYPES = ['AADHAAR', 'PASSPORT', 'DRIVING_LICENCE'] as const;
const PHONE = /^\+?[0-9\s-]{7,15}$/;

@Component({
  selector: 'app-resident-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatIconModule, MatInputModule, MatProgressSpinnerModule, MatSelectModule],
  template: `
    <div class="dlg">
      <div class="dlg__head">
        <div class="dlg__icon"><mat-icon>{{ isEdit ? 'edit' : 'person_add' }}</mat-icon></div>
        <div>
          <h2 mat-dialog-title>{{ isEdit ? 'Edit ' + data!.fullName : 'Add a new resident' }}</h2>
          <p class="muted">
            {{ isEdit ? 'Update contact and emergency details. Room and ID details are set at registration.' : 'Register the resident and, if you like, assign a free bed now.' }}
          </p>
        </div>
      </div>

      @if (loading()) {
        <div class="dlg__body"><mat-spinner diameter="32" /></div>
      } @else {
        <form [formGroup]="form" (ngSubmit)="save()">
          <div class="dlg__body">
            <mat-form-field>
              <mat-label>First name</mat-label>
              <input matInput formControlName="firstName" />
              @if (form.controls.firstName.touched && form.controls.firstName.invalid) { <mat-error>{{ form.controls.firstName.hasError('unsafeName') ? nameMessage : 'Required.' }}</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Last name</mat-label>
              <input matInput formControlName="lastName" />
              @if (form.controls.lastName.touched && form.controls.lastName.invalid) { <mat-error>{{ form.controls.lastName.hasError('unsafeName') ? nameMessage : 'Required.' }}</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Phone</mat-label>
              <input matInput formControlName="phone" placeholder="+91 98765 43210" />
              @if (form.controls.phone.invalid && form.controls.phone.touched) { <mat-error>Enter a valid phone number.</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Email (optional)</mat-label>
              <input matInput formControlName="email" type="email" />
              @if (form.controls.email.invalid && form.controls.email.touched) { <mat-error>Enter a valid email.</mat-error> }
            </mat-form-field>
            <mat-form-field>
              <mat-label>Emergency contact name</mat-label>
              <input matInput formControlName="emergencyContactName" />
            </mat-form-field>
            <mat-form-field>
              <mat-label>Emergency contact phone</mat-label>
              <input matInput formControlName="emergencyContactPhone" />
            </mat-form-field>

            @if (!isEdit) {
              <mat-form-field>
                <mat-label>ID proof</mat-label>
                <mat-select formControlName="idProofType">
                  @for (t of idTypes; track t) { <mat-option [value]="t">{{ t.replace('_', ' ') }}</mat-option> }
                </mat-select>
              </mat-form-field>
              <mat-form-field>
                <mat-label>ID number</mat-label>
                <input matInput formControlName="idNumber" />
                @if (form.controls.idNumber.invalid && form.controls.idNumber.touched) { <mat-error>At least 4 characters.</mat-error> }
                <mat-hint>Stored masked. Only the last 4 characters are kept.</mat-hint>
              </mat-form-field>
              <mat-form-field class="full">
                <mat-label>Assign a bed now (optional)</mat-label>
                <mat-select formControlName="bedId">
                  <mat-option value="">Not yet</mat-option>
                  @for (b of beds(); track b.id) { <mat-option [value]="b.id">{{ roomCode(b.roomId) }} · Bed {{ b.bedNumber }}</mat-option> }
                </mat-select>
                <mat-hint>{{ beds().length }} bed(s) free right now</mat-hint>
              </mat-form-field>
              @if (form.controls.bedId.value) {
                <mat-form-field>
                  <mat-label>Check-in date</mat-label>
                  <input matInput type="date" formControlName="checkInDate" />
                </mat-form-field>
              }
            }

            @if (error()) { <p class="error full" role="alert">{{ error() }}</p> }
          </div>

          <div class="dlg__actions">
            <button mat-button type="button" mat-dialog-close>Cancel</button>
            <button mat-flat-button color="primary" type="submit" [disabled]="saving()">
              {{ saving() ? 'Saving...' : isEdit ? 'Save changes' : 'Add resident' }}
            </button>
          </div>
        </form>
      }
    </div>
  `,
})
export class ResidentDialogComponent {
  private readonly http = inject(HttpClient);
  private readonly fb = inject(FormBuilder);
  private readonly ref = inject<MatDialogRef<ResidentDialogComponent, ResidentDialogResult | null>>(MatDialogRef);
  private readonly api = environment.apiBaseUrl;

  readonly data = inject<ResidentRecord | null>(MAT_DIALOG_DATA, { optional: true }) ?? null;
  readonly isEdit = this.data !== null;
  readonly idTypes = ID_TYPES;
  readonly nameMessage = NAME_MESSAGE;
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);
  readonly beds = signal<Bed[]>([]);
  private readonly rooms = signal<Map<string, string>>(new Map());

  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(60), safeName()]],
    lastName: ['', [Validators.required, Validators.maxLength(60), safeName()]],
    phone: ['', [Validators.required, Validators.pattern(PHONE)]],
    email: ['', [Validators.email]],
    emergencyContactName: [''],
    emergencyContactPhone: ['', [Validators.pattern(PHONE)]],
    idProofType: ['AADHAAR', Validators.required],
    idNumber: ['', [Validators.required, Validators.minLength(4), Validators.maxLength(30)]],
    bedId: [''],
    checkInDate: [new Date().toLocaleDateString('en-CA'), Validators.required],
  });

  constructor() {
    if (this.isEdit) {
      this.form.controls.idProofType.disable();
      this.form.controls.idNumber.disable();
      this.form.controls.bedId.disable();
      this.form.controls.checkInDate.disable();
      this.loading.set(true);
      this.http.get<ResidentDetail>(`${this.api}/api/residents/${this.data!.id}`).subscribe({
        next: (r) => {
          this.form.patchValue({
            firstName: r.firstName, lastName: r.lastName, phone: r.phone, email: r.email ?? '',
            emergencyContactName: r.emergencyContactName ?? '', emergencyContactPhone: r.emergencyContactPhone ?? '',
          });
          this.loading.set(false);
        },
        error: () => {
          this.error.set('Could not load this resident. Please close and try again.');
          this.loading.set(false);
        },
      });
    } else {
      this.http.get<Bed[]>(`${this.api}/api/beds/available`).subscribe({ next: (b) => this.beds.set(b), error: () => this.beds.set([]) });
      this.http.get<Page<{ id: string; code: string }>>(`${this.api}/api/rooms`, { params: { size: 100 } }).subscribe({
        next: (p) => this.rooms.set(new Map(p.content.map((r) => [r.id, r.code]))),
      });
    }
  }

  roomCode(roomId: string): string {
    return this.rooms().get(roomId) ?? roomId;
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const profile = {
      firstName: v.firstName.trim(),
      lastName: v.lastName.trim(),
      phone: v.phone.trim(),
      email: v.email.trim() || null,
      emergencyContactName: v.emergencyContactName.trim() || null,
      emergencyContactPhone: v.emergencyContactPhone.trim() || null,
    };
    this.saving.set(true);
    this.error.set(null);

    if (this.isEdit) {
      this.http.put(`${this.api}/api/residents/${this.data!.id}`, profile).subscribe({
        next: () => this.ref.close({ warning: null }),
        error: (err) => this.fail(err.status, err.error?.detail),
      });
      return;
    }

    this.http
      .post<{ id: string }>(`${this.api}/api/residents`, { ...profile, idProofType: v.idProofType, idNumber: v.idNumber.trim() })
      .pipe(
        switchMap((created) =>
          v.bedId
            ? this.http.post(`${this.api}/api/residents/${created.id}/check-in`, { bedId: v.bedId, checkInDate: v.checkInDate }).pipe(
                map((): string | null => null),
                catchError((err) => of(`Resident saved, but check-in failed: ${err.error?.detail ?? 'please check in from the resident page.'}`)),
              )
            : of<string | null>(null),
        ),
      )
      .subscribe({
        next: (warning) => this.ref.close({ warning }),
        error: (err) => this.fail(err.status, err.error?.detail),
      });
  }

  private fail(status: number, detail?: string): void {
    this.saving.set(false);
    if (status === 409) this.error.set(detail ?? 'This resident or bed was just taken. Refresh and try again.');
    else if (status === 403) this.error.set('You do not have permission to change residents.');
    else if (status === 400 && detail) this.error.set(detail);
    else this.error.set('The resident could not be saved. Please try again.');
  }
}
