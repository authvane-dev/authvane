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
      'flex h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-sm text-foreground transition-colors placeholder:text-muted-foreground focus-visible:outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/25 disabled:cursor-not-allowed disabled:opacity-50 read-only:bg-muted read-only:text-muted-foreground aria-[invalid=true]:border-danger max-md:h-11 max-md:text-base [select&]:appearance-none [select&]:pr-9 [&::-webkit-search-cancel-button]:appearance-none [&::-webkit-search-decoration]:appearance-none [&::-webkit-search-results-button]:appearance-none [&::-webkit-search-results-decoration]:appearance-none',
      this._userClass(),
    ),
  );
}
