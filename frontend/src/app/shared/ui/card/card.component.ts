import { Component, Input, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { cn } from '../core/utils';

@Component({
  selector: 'app-card, [appCard], [hlmCard]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class CardComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('rounded-xl border bg-card text-card-foreground shadow-sm block', this._userClass()),
  );
}

@Component({
  selector: 'app-card-header, [appCardHeader], [hlmCardHeader]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class CardHeaderComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('flex flex-col space-y-1.5 p-6 block', this._userClass()),
  );
}

@Component({
  selector: 'app-card-title, [appCardTitle], [hlmCardTitle]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class CardTitleComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('font-semibold leading-none tracking-tight block text-xl', this._userClass()),
  );
}

@Component({
  selector: 'app-card-description, [appCardDescription], [hlmCardDescription]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class CardDescriptionComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('text-sm text-muted-foreground block', this._userClass()),
  );
}

@Component({
  selector: 'app-card-content, [appCardContent], [hlmCardContent]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class CardContentComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() => cn('p-6 pt-0 block', this._userClass()));
}

@Component({
  selector: 'app-card-footer, [appCardFooter], [hlmCardFooter]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class CardFooterComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('flex items-center p-6 pt-0 block', this._userClass()),
  );
}
