import { Directive } from '@angular/core';

@Directive({
  selector: 'input[type=checkbox][hlmCheckbox]',
  standalone: true,
  host: {
    class:
      'size-[18px] shrink-0 cursor-pointer rounded-sm accent-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background disabled:cursor-not-allowed disabled:opacity-50 max-md:size-5',
  },
})
export class CheckboxDirective {}
