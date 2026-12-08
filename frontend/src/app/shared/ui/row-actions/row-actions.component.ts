import { Component, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { BreakpointObserver } from '@angular/cdk/layout';
import { CdkMenu, CdkMenuItem, CdkMenuTrigger } from '@angular/cdk/menu';
import { map } from 'rxjs';
import { LucideDynamicIcon, LucideEllipsis as Ellipsis, type LucideIcon } from '@lucide/angular';
import { ButtonDirective } from '../button/button.directive';
import { DialogComponent } from '../dialog/dialog.component';

export interface RowAction {
  id: string;
  label: string;
  icon: LucideIcon;
  danger?: boolean;
  disabled?: boolean;
  tooltip?: string;
  separatorBefore?: boolean;
}

@Component({
  selector: 'app-row-actions',
  standalone: true,
  imports: [
    CdkMenu,
    CdkMenuItem,
    CdkMenuTrigger,
    ButtonDirective,
    DialogComponent,
    LucideDynamicIcon,
  ],
  templateUrl: './row-actions.component.html',
  host: { class: 'inline-flex' },
})
export class RowActionsComponent {
  readonly label = input.required<string>();
  readonly sheetTitle = input.required<string>();
  readonly sheetSubtitle = input<string>('');
  readonly actions = input.required<RowAction[]>();
  readonly selected = output<string>();

  protected readonly isMobile = toSignal(
    inject(BreakpointObserver)
      .observe('(max-width: 767.98px)')
      .pipe(map((state) => state.matches)),
    { initialValue: false },
  );
  protected readonly sheetOpen = signal(false);
  protected readonly icons = { Ellipsis };

  protected choose(action: RowAction): void {
    if (action.disabled) return;
    this.sheetOpen.set(false);
    this.selected.emit(action.id);
  }
}
