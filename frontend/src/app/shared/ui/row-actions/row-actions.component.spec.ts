import { BreakpointObserver, BreakpointState } from '@angular/cdk/layout';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { LucideSquarePen as SquarePen, LucideTrash as Trash } from '@lucide/angular';
import { RowActionsComponent, RowAction } from './row-actions.component';

describe('RowActionsComponent', () => {
  let fixture: ComponentFixture<RowActionsComponent>;
  let component: RowActionsComponent;

  const mockActions: RowAction[] = [
    { id: 'edit', label: 'Edit client', icon: SquarePen },
    { id: 'delete', label: 'Delete client', icon: Trash, danger: true, disabled: true },
  ];

  beforeEach(async () => {
    const breakpointObserverMock = {
      observe: vi.fn().mockReturnValue(of({ matches: false, breakpoints: {} } as BreakpointState)),
    };

    await TestBed.configureTestingModule({
      imports: [RowActionsComponent],
      providers: [{ provide: BreakpointObserver, useValue: breakpointObserverMock }],
    }).compileComponents();

    fixture = TestBed.createComponent(RowActionsComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('label', 'Actions for Acme Client');
    fixture.componentRef.setInput('sheetTitle', 'Acme Client');
    fixture.componentRef.setInput('actions', mockActions);
    fixture.detectChanges();
  });

  it('should have trigger button with aria-label set to given label', () => {
    const trigger = fixture.nativeElement.querySelector('button');
    expect(trigger?.getAttribute('aria-label')).toBe('Actions for Acme Client');
  });

  it('should emit selected action id when menu item is triggered', () => {
    let selectedId: string | undefined;
    component.selected.subscribe((id) => (selectedId = id));

    const trigger = fixture.nativeElement.querySelector('button');
    trigger.click();
    fixture.detectChanges();

    const menuItems = document.querySelectorAll('[cdkmenuitem]');
    expect(menuItems.length).toBe(2);

    (menuItems[0] as HTMLButtonElement).click();
    expect(selectedId).toBe('edit');
  });

  it('should not emit selected when disabled action is triggered', () => {
    let selectedId: string | undefined;
    component.selected.subscribe((id) => (selectedId = id));

    const trigger = fixture.nativeElement.querySelector('button');
    trigger.click();
    fixture.detectChanges();

    const menuItems = document.querySelectorAll('[cdkmenuitem]');
    (menuItems[1] as HTMLButtonElement).click();

    expect(selectedId).toBeUndefined();
  });
});
