import { Component, computed, input } from '@angular/core';
import {
  LucideCircleCheck as CircleCheck,
  LucideCircleX as CircleX,
  LucideDynamicIcon,
  LucideInfo as Info,
  LucideTriangleExclamationPoint as TriangleExclamationPoint,
} from '@lucide/angular';

export type AlertTone = 'info' | 'success' | 'warning' | 'error';

const TONE_CLASSES: Record<AlertTone, { box: string; icon: string }> = {
  info: { box: 'border-info/40 bg-info/8', icon: 'text-info' },
  success: { box: 'border-success/40 bg-success/8', icon: 'text-success' },
  warning: { box: 'border-warning/40 bg-warning/8', icon: 'text-warning' },
  error: { box: 'border-danger/40 bg-danger/8', icon: 'text-danger' },
};

@Component({
  selector: 'app-alert',
  standalone: true,
  imports: [LucideDynamicIcon],
  template: `
    <div
      [attr.role]="tone() === 'error' ? 'alert' : 'status'"
      [class]="'flex gap-3 rounded-lg border p-4 text-sm ' + toneClasses().box"
    >
      <svg
        [lucideIcon]="icon()"
        [size]="16"
        [class]="'mt-0.5 shrink-0 ' + toneClasses().icon"
        aria-hidden="true"
      ></svg>
      <div class="grid min-w-0 flex-1 gap-1">
        <p class="font-semibold text-foreground">{{ title() }}</p>
        <div class="text-foreground"><ng-content></ng-content></div>
      </div>
      <div class="shrink-0 self-center"><ng-content select="[alertAction]"></ng-content></div>
    </div>
  `,
  host: { class: 'block' },
})
export class AlertComponent {
  readonly tone = input<AlertTone>('info');
  readonly title = input.required<string>();

  protected readonly toneClasses = computed(() => TONE_CLASSES[this.tone()]);
  protected readonly icon = computed(() => {
    switch (this.tone()) {
      case 'success':
        return CircleCheck;
      case 'warning':
        return TriangleExclamationPoint;
      case 'error':
        return CircleX;
      default:
        return Info;
    }
  });
}
