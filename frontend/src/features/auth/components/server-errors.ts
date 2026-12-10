import type { FieldValues, Path, UseFormSetError } from "react-hook-form";
import { isApiError } from "@/lib/api/errors";

/**
 * Shows the API's VALIDATION_FAILED field errors on the matching form fields. Returns true when
 * at least one error was placed on a field.
 */
export function applyServerErrors<T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
): boolean {
  if (!isApiError(error) || error.code !== "VALIDATION_FAILED" || error.fieldErrors.length === 0) {
    return false;
  }
  error.fieldErrors.forEach(({ field, message }) => {
    setError(field as Path<T>, { type: "server", message });
  });
  return true;
}
