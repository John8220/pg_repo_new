import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';

export interface ConfirmData {
  title: string;
  message: string;
  confirmLabel: string;
  danger?: boolean;
}

/** A reusable yes/no popup. Closes with true only when the user confirms. */
@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  imports: [MatButtonModule, MatDialogModule, MatIconModule],
  template: `
    <div class="dlg">
      <div class="dlg__head">
        <div class="dlg__icon" [class.dlg__icon--danger]="data.danger"><mat-icon>{{ data.danger ? 'warning' : 'help' }}</mat-icon></div>
        <div><h2 mat-dialog-title>{{ data.title }}</h2></div>
      </div>
      <div class="dlg__body"><p class="full">{{ data.message }}</p></div>
      <div class="dlg__actions">
        <button mat-button type="button" [mat-dialog-close]="false">Cancel</button>
        <button mat-flat-button type="button" [color]="data.danger ? 'warn' : 'primary'" [mat-dialog-close]="true">{{ data.confirmLabel }}</button>
      </div>
    </div>
  `,
})
export class ConfirmDialogComponent {
  readonly data = inject<ConfirmData>(MAT_DIALOG_DATA);
  readonly ref = inject<MatDialogRef<ConfirmDialogComponent, boolean>>(MatDialogRef);
}
