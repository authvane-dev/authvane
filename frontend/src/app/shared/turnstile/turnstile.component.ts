import {
  AfterViewInit,
  Component,
  ElementRef,
  OnDestroy,
  computed,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { getTurnstileSiteKey } from '../../../environments/environment';
import { TurnstileApi, TurnstileLoaderService } from './turnstile-loader.service';

export const TURNSTILE_LOAD_ERROR =
  "Bot verification couldn't load. Refresh the page and try again.";

@Component({
  selector: 'app-turnstile',
  standalone: true,
  template: `
    @if (enabled()) {
      <div #container class="flex justify-center"></div>
    }
  `,
})
export class TurnstileComponent implements AfterViewInit, OnDestroy {
  private readonly loader = inject(TurnstileLoaderService);

  readonly action = input.required<string>();
  readonly siteKey = input<string | undefined>(undefined);

  readonly tokenChange = output<string | null>();
  readonly widgetError = output<string | null>();

  private readonly container = viewChild<ElementRef<HTMLElement>>('container');
  private api: TurnstileApi | null = null;
  private widgetId: string | null = null;
  private destroyed = false;

  readonly effectiveSiteKey = computed(() => (this.siteKey() ?? getTurnstileSiteKey()).trim());
  readonly enabled = computed(() => this.effectiveSiteKey().length > 0);

  ngAfterViewInit(): void {
    const key = this.effectiveSiteKey();
    const el = this.container()?.nativeElement;
    if (!key || !el) {
      return;
    }

    this.loader
      .load()
      .then((api) => {
        if (this.destroyed) {
          return;
        }
        this.api = api;
        this.widgetId = api.render(el, {
          sitekey: key,
          action: this.action(),
          callback: (token: string) => {
            this.widgetError.emit(null);
            this.tokenChange.emit(token);
          },
          'expired-callback': () => {
            this.tokenChange.emit(null);
            this.reset();
          },
          'error-callback': () => {
            this.tokenChange.emit(null);
            this.widgetError.emit(TURNSTILE_LOAD_ERROR);
          },
        });
      })
      .catch(() => {
        if (!this.destroyed) {
          this.tokenChange.emit(null);
          this.widgetError.emit(TURNSTILE_LOAD_ERROR);
        }
      });
  }

  reset(): void {
    this.tokenChange.emit(null);
    if (this.api && this.widgetId) {
      this.api.reset(this.widgetId);
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    if (this.api && this.widgetId) {
      this.api.remove(this.widgetId);
      this.widgetId = null;
    }
  }
}
