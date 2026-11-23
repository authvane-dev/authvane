import { Component, Input, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { cn } from '../core/utils';

@Component({
  selector: 'app-table, table[appTable], table[hlmTable]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class TableComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('w-full caption-bottom text-sm', this._userClass()),
  );
}

@Component({
  selector: 'thead[appTableHeader], thead[hlmTableHeader]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class TableHeaderComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() => cn('bg-muted/40 [&_tr]:border-b', this._userClass()));
}

@Component({
  selector: 'tbody[appTableBody], tbody[hlmTableBody]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class TableBodyComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() => cn('[&_tr:last-child]:border-0', this._userClass()));
}

@Component({
  selector: 'tr[appTableRow], tr[hlmTableRow]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class TableRowComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('border-b transition-colors hover:bg-muted/40', this._userClass()),
  );
}

@Component({
  selector: 'th[appTableHead], th[hlmTableHead]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class TableHeadComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn(
      'h-10 px-4 text-left align-middle text-[13px] font-medium text-muted-foreground',
      this._userClass(),
    ),
  );
}

@Component({
  selector: 'td[appTableCell], td[hlmTableCell]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class TableCellComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() => cn('px-4 py-3 align-middle', this._userClass()));
}
