import { AppLink as Link } from '@/components/ui/AppLink';
import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode } from 'react';
import { Icon, type IconName } from './Icon';

export type ButtonVariant = 'primary' | 'neutral' | 'quiet' | 'destructive';

const VARIANT_CLASS: Record<ButtonVariant, string> = {
  primary: 'btn-primary',
  neutral: 'btn-neutral',
  quiet: 'btn-quiet',
  destructive: 'btn-destructive',
};

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  icon?: IconName;
  iconOnly?: boolean;
  children?: ReactNode;
}

export function Button({
  variant = 'primary',
  icon,
  iconOnly = false,
  className,
  type = 'button',
  children,
  ...rest
}: ButtonProps): ReactNode {
  const classes = ['btn', VARIANT_CLASS[variant], iconOnly ? 'btn-icon' : '', className ?? '']
    .filter((value) => value !== '')
    .join(' ');
  return (
    <button type={type} className={classes} {...rest}>
      {icon !== undefined ? <Icon name={icon} /> : null}
      {children}
    </button>
  );
}

export interface ButtonLinkProps extends AnchorHTMLAttributes<HTMLAnchorElement> {
  href: string;
  variant?: ButtonVariant;
  icon?: IconName;
  iconOnly?: boolean;
  children?: ReactNode;
}

/** A real link styled as a control; navigation still works without JS. */
export function ButtonLink({
  href,
  variant = 'primary',
  icon,
  iconOnly = false,
  className,
  children,
  ...rest
}: ButtonLinkProps): ReactNode {
  const classes = ['btn', VARIANT_CLASS[variant], iconOnly ? 'btn-icon' : '', className ?? '']
    .filter((value) => value !== '')
    .join(' ');
  return (
    <Link href={href} className={classes} {...rest}>
      {icon !== undefined ? <Icon name={icon} /> : null}
      {children}
    </Link>
  );
}
