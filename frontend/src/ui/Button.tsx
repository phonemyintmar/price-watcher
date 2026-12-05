import type { ButtonHTMLAttributes } from 'react'
import { Link, type LinkProps } from 'react-router'
import s from './Button.module.css'
import { cx } from './cx'

type Variant = 'primary' | 'secondary' | 'ghost' | 'danger'
interface Look {
  variant?: Variant
  size?: 'sm' | 'md'
}

const classes = ({ variant = 'secondary', size = 'md' }: Look, extra?: string) =>
  cx(s.button, s[variant], size === 'sm' && s.sm, extra)

/** `busy` disables the button while an action runs and tells assistive tech it is working. */
export function Button({
  variant,
  size,
  busy = false,
  className,
  disabled,
  type = 'button',
  ...rest
}: Look & ButtonHTMLAttributes<HTMLButtonElement> & { busy?: boolean }) {
  return (
    <button
      type={type}
      className={classes({ variant, size }, className)}
      disabled={disabled || busy}
      aria-busy={busy || undefined}
      {...rest}
    />
  )
}

/** A router link that looks like a button. */
export function LinkButton({ variant, size, className, ...rest }: Look & LinkProps) {
  return <Link className={classes({ variant, size }, className)} {...rest} />
}
