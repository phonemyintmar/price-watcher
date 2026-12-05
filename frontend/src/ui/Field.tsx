import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react'
import s from './Field.module.css'
import { cx } from './cx'

interface FieldProps {
  label: string
  hint?: ReactNode
  /** Validation message; also marks the control invalid for assistive tech. */
  error?: string | null
}

// Shared label/hint/error frame; `control` gets the ids it needs to point at them.
function Field({
  label,
  hint,
  error,
  children,
}: FieldProps & { children: (ids: { id: string; describedBy?: string }) => ReactNode }) {
  const id = useId()
  const describedBy = cx(hint ? `${id}-hint` : null, error ? `${id}-error` : null) || undefined
  return (
    <div className={s.field}>
      <label className={s.label} htmlFor={id}>
        {label}
      </label>
      {children({ id, describedBy })}
      {hint && (
        <span id={`${id}-hint`} className={s.hint}>
          {hint}
        </span>
      )}
      {error && (
        <span id={`${id}-error`} className={s.error}>
          {error}
        </span>
      )}
    </div>
  )
}

type InputProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'id'>

export function TextField({ label, hint, error, ...input }: FieldProps & InputProps) {
  return (
    <Field label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <div className={cx(s.control, error && s.invalid)}>
          <input id={id} type="text" aria-describedby={describedBy} aria-invalid={!!error || undefined} {...input} />
        </div>
      )}
    </Field>
  )
}

/** Number input; `prefix` shows a unit before it, e.g. "฿". Value stays the native string. */
export function NumberField({ label, hint, error, prefix, ...input }: FieldProps & InputProps & { prefix?: string }) {
  return (
    <Field label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <div className={cx(s.control, error && s.invalid)}>
          {prefix && (
            <span className={s.prefix} aria-hidden="true">
              {prefix}
            </span>
          )}
          <input
            id={id}
            type="number"
            inputMode="decimal"
            aria-describedby={describedBy}
            aria-invalid={!!error || undefined}
            {...input}
          />
        </div>
      )}
    </Field>
  )
}

export function TextAreaField({
  label,
  hint,
  error,
  ...textarea
}: FieldProps & Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'id'>) {
  return (
    <Field label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <div className={cx(s.control, error && s.invalid)}>
          <textarea id={id} aria-describedby={describedBy} aria-invalid={!!error || undefined} {...textarea} />
        </div>
      )}
    </Field>
  )
}

/** Native <select>; pass <option> children. */
export function SelectField({
  label,
  hint,
  error,
  ...select
}: FieldProps & Omit<SelectHTMLAttributes<HTMLSelectElement>, 'id'>) {
  return (
    <Field label={label} hint={hint} error={error}>
      {({ id, describedBy }) => (
        <div className={cx(s.control, error && s.invalid)}>
          <select id={id} aria-describedby={describedBy} aria-invalid={!!error || undefined} {...select} />
        </div>
      )}
    </Field>
  )
}

/** On/off switch (a checkbox with role="switch"). */
export function Toggle({
  label,
  description,
  checked,
  onChange,
  disabled,
}: {
  label: string
  description?: ReactNode
  checked: boolean
  onChange: (checked: boolean) => void
  disabled?: boolean
}) {
  return (
    <label className={s.toggle}>
      <input
        type="checkbox"
        role="switch"
        className={s.switch}
        checked={checked}
        disabled={disabled}
        onChange={(e) => onChange(e.target.checked)}
      />
      <span className={s.toggleText}>
        <span className={s.label}>{label}</span>
        {description && <span className={s.hint}>{description}</span>}
      </span>
    </label>
  )
}
