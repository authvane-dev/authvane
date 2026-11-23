import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SwitchComponent } from './switch.component';

describe('SwitchComponent', () => {
  let fixture: ComponentFixture<SwitchComponent>;
  let component: SwitchComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SwitchComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(SwitchComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('label', 'Hide deprecated');
    fixture.detectChanges();
  });

  it('should render an input with role="switch" and display the given label', () => {
    const input = fixture.nativeElement.querySelector('input[role="switch"]');
    expect(input).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Hide deprecated');
  });

  it('should update checked value to true when clicked', () => {
    const input = fixture.nativeElement.querySelector('input[role="switch"]') as HTMLInputElement;
    input.click();
    fixture.detectChanges();

    expect(component.checked()).toBe(true);
  });
});
