import { ComponentFixture, TestBed } from '@angular/core/testing';
import { StatusBadgeComponent } from './status-badge.component';

describe('StatusBadgeComponent', () => {
  let fixture: ComponentFixture<StatusBadgeComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StatusBadgeComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(StatusBadgeComponent);
  });

  it('should display Retiring text for kind="signingKey" and status="RETIRING"', () => {
    fixture.componentRef.setInput('kind', 'signingKey');
    fixture.componentRef.setInput('status', 'RETIRING');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Retiring');
  });
});
