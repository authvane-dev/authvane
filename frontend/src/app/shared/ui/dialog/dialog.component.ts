import {
  Component,
  EventEmitter,
  HostListener,
  Input,
  OnChanges,
  Output,
  SimpleChanges,
  computed,
  input,
} from '@angular/core';
import { A11yModule } from '@angular/cdk/a11y';
import { LucideDynamicIcon, LucideX as X } from '@lucide/angular';
import { ButtonDirective } from '../button/button.directive';
import { cn } from '../core/utils';

export type DialogSize = 'sm' | 'md' | 'lg' | 'xl';
export type DialogPlacement = 'center' | 'bottom';

let nextDialogId = 0;

const SIZE_CLASSES: Record<DialogSize, string> = {
  sm: 'md:max-w-[480px]',
  md: 'md:max-w-[560px]',
  lg: 'md:max-w-[640px]',
  xl: 'md:max-w-[780px]',
};

@Component({
  selector: 'app-dialog',
  standalone: true,
  imports: [A11yModule, ButtonDirective, LucideDynamicIcon],
  templateUrl: './dialog.component.html',
  styleUrl: './dialog.component.css',
})
export class DialogComponent implements OnChanges {
  @Input() isOpen = false;
  @Output() isOpenChange = new EventEmitter<boolean>();

  readonly title = input<string>('');
  readonly description = input<string>('');
  readonly size = input<DialogSize>('md');
  readonly placement = input<DialogPlacement>('center');
  readonly dismissible = input<boolean>(true);

  protected readonly titleId = `app-dialog-title-${nextDialogId}`;
  protected readonly descriptionId = `app-dialog-description-${nextDialogId++}`;
  protected readonly icons = { X };

  private previouslyFocused: HTMLElement | null = null;

  protected readonly backdropClasses = computed(() =>
    cn(
      'fixed inset-0 z-50 flex bg-overlay/60 md:items-center md:justify-center md:p-4',
      this.placement() === 'bottom' ? 'items-end' : 'items-stretch',
    ),
  );

  protected readonly panelClasses = computed(() =>
    cn(
      'relative flex w-full flex-col bg-background shadow-modal md:max-h-[calc(100vh-2rem)] md:rounded-xl md:border',
      SIZE_CLASSES[this.size()],
      this.placement() === 'bottom' ? 'max-md:max-h-[85vh] max-md:rounded-t-xl' : 'max-md:h-full',
    ),
  );

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['isOpen']) return;
    if (this.isOpen) {
      this.previouslyFocused = document.activeElement as HTMLElement | null;
    } else {
      this.restoreFocus();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.isOpen && this.dismissible()) {
      this.close();
    }
  }

  protected onBackdropClick(): void {
    if (this.dismissible()) {
      this.close();
    }
  }

  close(): void {
    this.isOpen = false;
    this.isOpenChange.emit(false);
    this.restoreFocus();
  }

  private restoreFocus(): void {
    const target = this.previouslyFocused;
    this.previouslyFocused = null;
    if (target && typeof target.focus === 'function') {
      setTimeout(() => target.focus());
    }
  }
}
