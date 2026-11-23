import { Directive, Input, computed, signal } from '@angular/core';
import { cn } from '../core/utils';

@Directive({
  selector: '[appLabel], [hlmLabel]',
  standalone: true,
  host: {
    '[class]': 'classes()',
  },
})
export class LabelDirective {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn(
      'text-sm font-medium leading-5 text-foreground peer-disabled:cursor-not-allowed peer-disabled:opacity-70',
      this._userClass(),
    ),
  );
}
