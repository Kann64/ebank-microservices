import {HttpErrorResponse} from '@angular/common/http';

/** Our services explain their refusals in "detail"; the other failures get a readable message. */
export function apiErrorMessage(err: HttpErrorResponse, service: string): string {
  if (err.status === 401) {
    return 'Your session has expired. Please log in again.';
  }
  if (err.status === 0 || err.status >= 500) {
    return `The ${service} is unavailable. Please try again in a moment.`;
  }
  return err.error?.detail ?? 'Something went wrong. Please try again.';
}
