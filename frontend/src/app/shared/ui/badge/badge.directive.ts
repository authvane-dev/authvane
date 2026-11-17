import { Directive, Input, computed, signal } from '@angular/core';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '../core/utils';

export const badgeVariants = cva(
  'inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold transition-colors focus:outline-none focus:ring-2 focus:ring-ring focus:ring-offset-2',
  {
    variants: {
      variant: {
        default: 'border-transparent bg-primary text-primary-foreground hover:bg-primary/80',
        secondary:
          'border-transparent bg-secondary text-secondary-foreground hover:bg-secondary/80',
        destructive:
          'border-transparent bg-destructive text-destructive-foreground hover:bg-destructive/80',
        outline: 'text-foreground',
        success: 'border-transparent bg-emerald-500/15 text-emerald-700 dark:text-emerald-300',
        warning: 'border-transparent bg-amber-500/15 text-amber-700 dark:text-amber-300',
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
