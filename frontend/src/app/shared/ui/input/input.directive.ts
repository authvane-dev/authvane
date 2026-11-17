import { Directive, Input, computed, signal } from '@angular/core';
import { cn } from '../core/utils';

@Directive({
  selector: '[appInput], [hlmInput]',
  standalone: true,
  host: {
    '[class]': 'classes()',
  },
})
export class InputDirective {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn(
      'flex h-9 w-full rounded-md border border-input bg-transparent px-3 py-1 text-base shadow-sm transition-colors file:border-0 file:bg-transparent file:text-sm file:font-medium placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-1 focus-visible:ring-ring disabled:cursor-not-allowed disabled:opacity-50 md:text-sm',
      this._userClass(),
    ),
  );
}
