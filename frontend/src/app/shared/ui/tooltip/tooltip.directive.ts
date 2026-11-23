import {
  Component,
  Directive,
  ElementRef,
  HostListener,
  OnDestroy,
  inject,
  input,
  signal,
} from '@angular/core';
import { Overlay, OverlayRef } from '@angular/cdk/overlay';
import { ComponentPortal } from '@angular/cdk/portal';

@Component({
  selector: 'app-tooltip-panel',
  standalone: true,
  template: `<div
    class="rounded-md bg-foreground px-2 py-1 text-xs font-medium text-background shadow-raised"
  >
    {{ text() }}
  </div>`,
})
export class TooltipPanelComponent {
  readonly text = signal('');
}

@Directive({
  selector: '[appTooltip]',
  standalone: true,
})
export class TooltipDirective implements OnDestroy {
  readonly text = input.required<string>({ alias: 'appTooltip' });
  readonly tooltipDisabled = input<boolean>(false, { alias: 'appTooltipDisabled' });

  private readonly overlay = inject(Overlay);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private overlayRef: OverlayRef | null = null;

  @HostListener('mouseenter')
  @HostListener('focusin')
  show(): void {
    if (this.tooltipDisabled() || this.overlayRef) return;
    this.overlayRef = this.overlay.create({
      positionStrategy: this.overlay
        .position()
        .flexibleConnectedTo(this.host)
        .withPositions([
          { originX: 'end', originY: 'center', overlayX: 'start', overlayY: 'center', offsetX: 8 },
        ]),
      scrollStrategy: this.overlay.scrollStrategies.close(),
    });
    const panel = this.overlayRef.attach(new ComponentPortal(TooltipPanelComponent));
    panel.instance.text.set(this.text());
  }

  @HostListener('mouseleave')
  @HostListener('focusout')
  hide(): void {
    this.overlayRef?.dispose();
    this.overlayRef = null;
  }

  ngOnDestroy(): void {
    this.hide();
  }
}
