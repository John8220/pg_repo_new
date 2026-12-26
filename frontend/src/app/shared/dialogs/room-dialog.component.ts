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
import { NAME_MESSAGE, safeName } from '../validators/name.validator';

export interface RoomRecord { id: string; code: string; name: string; floor: number; type: string; capacity: number; }

const ROOM_TYPES = ['SINGLE', 'DOUBLE', 'DORM'] as const;

@Component({
  selector: 'app-room-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  template: `
    <div class="dlg">
      <div class="dlg__head">
        <div class="dlg__icon"><mat-icon>{{ isEdit ? 'edit' : 'meeting_room' }}</mat-icon></div>
        <div>
          <h2 mat-dialog-title>{{ isEdit ? 'Edit room ' + data!.code : 'Add a new room' }}</h2>
          <p class="muted">
            {{ isEdit ? 'Change the name, floor or type. The code and bed count stay fixed.' : 'Beds are created automatically for the room.' }}
          </p>
        </div>
      </div>

      <form [formGroup]="form" (ngSubmit)="save()">
        <div class="dlg__body">
          @if (!isEdit) {
            <mat-form-field>
              <mat-label>Room code</mat-label>
              <input matInput formControlName="code" placeholder="A101" />
              @if (form.controls.code.invalid && form.controls.code.touched) { <mat-error>Enter a room code.</mat-error> }
            </mat-form-field>
          }
          <mat-form-field>
            <mat-label>Room name</mat-label>
            <input matInput formControlName="name" placeholder="Ground floor, sea view" />
            @if (form.controls.name.touched && form.controls.name.invalid) { <mat-error>{{ form.controls.name.hasError('unsafeName') ? nameMessage : 'Enter a name.' }}</mat-error> }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Floor</mat-label>
            <input matInput type="number" formControlName="floor" />
            <mat-hint>0 is ground floor</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Room type</mat-label>
            <mat-select formControlName="type">
              @for (t of roomTypes; track t) { <mat-option [value]="t">{{ t }}</mat-option> }
            </mat-select>
          </mat-form-field>
          @if (!isEdit) {
            <mat-form-field>
              <mat-label>Number of beds</mat-label>
              <input matInput type="number" formControlName="capacity" />
              <mat-hint>1 to 20</mat-hint>
            </mat-form-field>
          }
          @if (error()) { <p class="error full" role="alert">{{ error() }}</p> }
        </div>

        <div class="dlg__actions">
          <button mat-button type="button" mat-dialog-close>Cancel</button>
          <button mat-flat-button color="primary" type="submit" [disabled]="saving()">
            {{ saving() ? 'Saving...' : isEdit ? 'Save changes' : 'Add room' }}
          </button>
        </div>
      </form>
    </div>
  `,
})
export class RoomDialogComponent {
  private readonly http = inject(HttpClient);
  private readonly fb = inject(FormBuilder);
  private readonly ref = inject<MatDialogRef<RoomDialogComponent, boolean>>(MatDialogRef);
  private readonly api = environment.apiBaseUrl;

  readonly data = inject<RoomRecord | null>(MAT_DIALOG_DATA, { optional: true }) ?? null;
  readonly isEdit = this.data !== null;
  readonly roomTypes = ROOM_TYPES;
  readonly nameMessage = NAME_MESSAGE;
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    code: [this.data?.code ?? '', [Validators.required, Validators.maxLength(20)]],
    name: [this.data?.name ?? '', [Validators.required, Validators.maxLength(100), safeName()]],
    floor: [this.data?.floor ?? 1, [Validators.required, Validators.min(-5), Validators.max(50)]],
    type: [this.data?.type ?? 'DOUBLE', Validators.required],
    capacity: [this.data?.capacity ?? 2, [Validators.required, Validators.min(1), Validators.max(20)]],
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    const request = this.data
      ? this.http.put(`${this.api}/api/rooms/${this.data.id}`, { name: v.name.trim(), floor: v.floor, type: v.type })
      : this.http.post(`${this.api}/api/rooms`, { code: v.code.trim(), name: v.name.trim(), floor: v.floor, type: v.type, capacity: v.capacity });
    request.subscribe({
      next: () => this.ref.close(true),
      error: (err) => {
        this.saving.set(false);
        this.error.set(this.messageFor(err.status, err.error?.detail));
      },
    });
  }

  private messageFor(status: number, detail?: string): string {
    if (status === 409) return 'A room with this code already exists.';
    if (status === 403) return 'You do not have permission to change rooms.';
    if (status === 400 && detail) return detail;
    return 'The room could not be saved. Please try again.';
  }
}
