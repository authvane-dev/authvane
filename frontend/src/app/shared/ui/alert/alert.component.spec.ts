import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AlertComponent } from './alert.component';

describe('AlertComponent', () => {
  let fixture: ComponentFixture<AlertComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AlertComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(AlertComponent);
  });

  it('should have role="alert" when tone="error"', () => {
    fixture.componentRef.setInput('title', 'Error Title');
    fixture.componentRef.setInput('tone', 'error');
    fixture.detectChanges();

    const box = fixture.nativeElement.querySelector('div[role="alert"]');
    expect(box).toBeTruthy();
  });

  it('should have role="status" and show title when tone="info"', () => {
    fixture.componentRef.setInput('title', 'Info Title');
    fixture.componentRef.setInput('tone', 'info');
    fixture.detectChanges();

    const box = fixture.nativeElement.querySelector('div[role="status"]');
    expect(box).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Info Title');
  });
});
