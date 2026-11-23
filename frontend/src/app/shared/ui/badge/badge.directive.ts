import { Directive, Input, computed, signal } from '@angular/core';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '../core/utils';

export const badgeVariants = cva(
  'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2 py-0.5 text-xs font-medium',
  {
    variants: {
      variant: {
        default: 'border-transparent bg-primary text-primary-foreground',
        secondary: 'border-transparent bg-secondary text-secondary-foreground',
        destructive: 'border-transparent bg-destructive text-destructive-foreground',
        outline: 'border-border bg-background text-foreground',
        success: 'border-transparent bg-success/12 text-success',
        warning: 'border-transparent bg-warning/12 text-warning',
        info: 'border-transparent bg-info/12 text-info',
        neutral: 'border-transparent bg-muted text-muted-foreground',
        danger: 'border-transparent bg-danger/12 text-danger',
        code: 'rounded-md border-transparent bg-muted font-mono text-foreground',
      },
    },
    defaultVariants: {
      variant: 'default',
    },
  },
);

export type BadgeVariants = VariantProps<typeof badgeVariants>;

@Directive({
  selector: '[appBadge], [hlmBadge]',
  standalone: true,
  host: {
    '[class]': 'classes()',
  },
})
export class BadgeDirective {
  private readonly _variant = signal<BadgeVariants['variant']>('default');
  private readonly _userClass = signal<string>('');

  @Input()
  set variant(value: BadgeVariants['variant']) {
    this._variant.set(value);
  }

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn(badgeVariants({ variant: this._variant() }), this._userClass()),
  );
}
