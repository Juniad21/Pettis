// Error text under a form field.
// Feature: Shared building blocks.
export default function FieldError({ id, message }) {
  if (!message) return null;
  return (
    <p id={id} className="mt-1 text-sm font-medium text-danger-700">
      {message}
    </p>
  );
}
