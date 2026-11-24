import { Directive, Input, computed, signal } from '@angular/core';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '../core/utils';

export const buttonVariants = cva(
  'inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-md text-sm font-medium transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background disabled:pointer-events-none disabled:opacity-50 [&_svg]:shrink-0',
  {
    variants: {
      variant: {
        default: 'bg-primary text-primary-foreground hover:bg-primary/90',
        destructive: 'bg-destructive text-destructive-foreground hover:bg-destructive/90',
        outline:
          'border border-input/60 bg-background text-foreground hover:bg-accent hover:text-accent-foreground',
        'danger-outline': 'border border-danger/60 bg-background text-danger hover:bg-danger/10',
        secondary: 'bg-secondary text-secondary-foreground hover:bg-secondary/80',
        ghost: 'text-foreground hover:bg-accent hover:text-accent-foreground',
        link: 'text-primary underline-offset-4 hover:underline',
      },
      size: {
        default: 'h-9 px-4 max-md:h-11',
        sm: 'h-8 px-3 text-[13px] max-md:h-11',
        lg: 'h-10 px-6',
        icon: 'h-9 w-9 max-md:h-11 max-md:w-11',
        'icon-sm': 'h-8 w-8 max-md:h-11 max-md:w-11',
      },
    },
    defaultVariants: {
      variant: 'default',
      size: 'default',
    },
  },
);

export type ButtonVariants = VariantProps<typeof buttonVariants>;

@Directive({
  selector: '[appButton], [hlmBtn]',
  standalone: true,
  host: {
    '[class]': 'classes()',
  },
})
export class ButtonDirective {
  private readonly _variant = signal<ButtonVariants['variant']>('default');
  private readonly _size = signal<ButtonVariants['size']>('default');
  private readonly _userClass = signal<string>('');

  @Input()
  set variant(value: ButtonVariants['variant']) {
    this._variant.set(value);
  }

  @Input()
  set size(value: ButtonVariants['size']) {
    this._size.set(value);
  }

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn(buttonVariants({ variant: this._variant(), size: this._size() }), this._userClass()),
  );
}
