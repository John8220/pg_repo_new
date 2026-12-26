import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Same rule as the backend: letters, numbers and . , ' ( ) / & -, starting with a letter or number, with at least two letters. */
const NAME = /^(?=(?:.*\p{L}){2})[\p{L}\p{N}][\p{L}\p{N} .,'()/&-]*$/u;

export const NAME_MESSAGE = "Use letters, numbers and . , ' ( ) / & - only, with at least two letters.";

export function safeName(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = typeof control.value === 'string' ? control.value.trim() : '';
    if (!value) return null;
    return NAME.test(value) ? null : { unsafeName: true };
  };
}
