import { Component, EventEmitter, Input, Output, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { cn } from '../core/utils';

@Component({
  selector: 'app-dialog',
  standalone: true,
  imports: [CommonModule],
  template: `
    @if (isOpen) {
      <div class="fixed inset-0 z-50 bg-black/80 flex items-center justify-center p-4">
        <div [class]="classes()" (click)="$event.stopPropagation()">
          <ng-content></ng-content>
        </div>
      </div>
    }
  `
})
export class DialogComponent {
  @Input() isOpen = false;
  @Output() isOpenChange = new EventEmitter<boolean>();

  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn(
      'relative z-50 grid w-full max-w-lg gap-4 border bg-background p-6 shadow-lg duration-200 sm:rounded-lg',
      this._userClass()
    )
  );

  close() {
    this.isOpen = false;
    this.isOpenChange.emit(false);
  }
}
