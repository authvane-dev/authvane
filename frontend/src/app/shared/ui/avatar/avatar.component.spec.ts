import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AvatarComponent } from './avatar.component';

describe('AvatarComponent', () => {
  let fixture: ComponentFixture<AvatarComponent>;
  let component: AvatarComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AvatarComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(AvatarComponent);
    component = fixture.componentInstance;
  });

  it('should display initials in uppercase when first and last names are provided', () => {
    fixture.componentRef.setInput('firstName', 'maria');
    fixture.componentRef.setInput('lastName', 'byrne');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent.trim()).toBe('MB');
  });

  it('should display the first letter of email when name is not provided', () => {
    fixture.componentRef.setInput('firstName', null);
    fixture.componentRef.setInput('lastName', null);
    fixture.componentRef.setInput('email', 'admin@example.com');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent.trim()).toBe('A');
  });
});
