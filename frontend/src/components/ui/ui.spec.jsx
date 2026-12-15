import { useState } from 'react';
import { fireEvent, render } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { UiDialog, UiNumber, UiSelect, formatNumber, parseNumber, sortRows, toastService } from './';

const key = (el, k) => fireEvent.keyDown(el, { key: k });

function SelectHost({ initialValue = null, onTrack }) {
  const opts = Array.from({ length: 2000 }, (_, i) => ({ id: i + 1, name: 'Item ' + (i + 1) }));
  const [v, setV] = useState(initialValue);
  return (
    <UiSelect
      options={opts}
      optionLabel="name"
      optionValue="id"
      value={v}
      onChange={val => {
        setV(val);
        onTrack?.(val);
      }}
      placeholder="Pick"
    />
  );
}

function LabelValueHost({ onTrack }) {
  const opts = [
    { label: 'Draft', value: 'D' },
    { label: 'Posted', value: 'P' },
  ];
  const [v, setV] = useState(null);
  return (
    <UiSelect
      options={opts}
      value={v}
      onChange={val => {
        setV(val);
        onTrack?.(val);
      }}
      placeholder="Pick"
    />
  );
}

describe('ui-select', () => {
  it('opens with the keyboard, moves, selects with Enter and updates value', () => {
    const changes = [];
    const { container } = render(<SelectHost onTrack={v => changes.push(v)} />);
    const trigger = container.querySelector('button.trigger');
    expect(trigger.textContent).toContain('Pick');
    key(trigger, 'ArrowDown');
    expect(trigger.getAttribute('aria-expanded')).toBe('true');
    key(trigger, 'ArrowDown');
    key(trigger, 'Enter');
    expect(changes).toEqual([2]);
    expect(trigger.textContent).toContain('Item 2');
    expect(container.querySelector('[role=listbox]')).toBeNull();
  });

  it('renders only the first 200 of 2000 options', () => {
    const { container } = render(<SelectHost />);
    fireEvent.click(container.querySelector('button.trigger'));
    expect(container.querySelectorAll('[role=option]').length).toBe(200);
    expect(container.textContent).toContain('type to filter');
  });

  it('uses option.value for {label, value} options without optionValue', () => {
    const changes = [];
    const { container } = render(<LabelValueHost onTrack={v => changes.push(v)} />);
    const trigger = container.querySelector('button.trigger');
    key(trigger, 'ArrowDown');
    key(trigger, 'ArrowDown');
    key(trigger, 'Enter');
    expect(changes).toEqual(['P']);
  });

  it('reflects a model value set from outside', () => {
    const { container } = render(<SelectHost initialValue={7} />);
    expect(container.querySelector('button.trigger').textContent).toContain('Item 7');
  });
});

function NumHost({ onTrack }) {
  const [n, setN] = useState(1234.5);
  return (
    <UiNumber
      value={n}
      onChange={val => {
        setN(val);
        onTrack?.(val);
      }}
      minFractionDigits={2}
      maxFractionDigits={2}
      min={0}
    />
  );
}

describe('ui-number', () => {
  it('parses and formats', () => {
    expect(parseNumber('1,234.50')).toBe(1234.5);
    expect(parseNumber('-12.5')).toBe(-12.5);
    expect(parseNumber('١٢٫٥')).toBe(12.5);
    expect(parseNumber('abc')).toBeNull();
    expect(parseNumber('')).toBeNull();
    expect(formatNumber(1234.5, { min: 2, max: 2 })).toBe('1,234.50');
    expect(formatNumber(1234.5, { grouping: false })).toBe('1234.5');
    expect(formatNumber(5, { prefix: '$', suffix: ' kg' })).toBe('$5 kg');
    expect(formatNumber(null)).toBe('');
  });

  it('shows grouped text when idle, raw while focused, and commits parsed values', () => {
    let latest = 1234.5;
    const { container } = render(<NumHost onTrack={v => (latest = v)} />);
    const input = container.querySelector('input');
    expect(input.value).toBe('1,234.50');
    fireEvent.focus(input);
    expect(input.value).toBe('1234.5');
    fireEvent.change(input, { target: { value: '99.987' } });
    expect(latest).toBe(99.99);
    fireEvent.change(input, { target: { value: '-5' } });
    fireEvent.blur(input);
    expect(latest).toBe(0);
    expect(input.value).toBe('0.00');
  });
});

function DialogHost({ initialOpen = false, onState }) {
  const [open, setOpen] = useState(initialOpen);
  return (
    <div>
      <button type="button" id="open-btn" onClick={() => setOpen(true)}>
        Open
      </button>
      <UiDialog
        header="Edit thing"
        visible={open}
        onVisibleChange={v => {
          setOpen(v);
          onState?.(v);
        }}
        footer={<button id="ok">OK</button>}
      >
        <p>body</p>
      </UiDialog>
    </div>
  );
}

describe('ui-dialog', () => {
  it('follows the visible prop and writes it back when closed', () => {
    let state = false;
    const { container } = render(<DialogHost onState={v => (state = v)} />);
    const dlg = container.querySelector('dialog');
    expect(dlg.open).toBe(false);
    fireEvent.click(container.querySelector('#open-btn'));
    expect(dlg.open).toBe(true);
    expect(dlg.textContent).toContain('Edit thing');
    fireEvent.click(container.querySelector('button.x'));
    expect(state).toBe(false);
    expect(dlg.open).toBe(false);
  });
});

describe('toastService', () => {
  beforeEach(() => {
    toastService.clear();
    vi.useFakeTimers();
  });
  afterEach(() => vi.useRealTimers());

  it('adds, auto-dismisses after 4s, and clears', () => {
    toastService.add({ severity: 'success', summary: 'Saved' });
    toastService.add({ severity: 'error', summary: 'Oops', detail: 'x', life: 10_000 });
    expect(toastService.messages.map(m => m.summary)).toEqual(['Saved', 'Oops']);
    vi.advanceTimersByTime(4001);
    expect(toastService.messages.map(m => m.summary)).toEqual(['Oops']);
    toastService.clear();
    expect(toastService.messages).toEqual([]);
  });
});

describe('sortRows', () => {
  it('sorts numerically-aware, nulls last, by path', () => {
    const rows = [{ a: { c: 'A10' } }, { a: { c: null } }, { a: { c: 'A2' } }];
    expect(sortRows(rows, 'a.c', 1).map(r => r.a.c)).toEqual(['A2', 'A10', null]);
    expect(sortRows(rows, 'a.c', -1).map(r => r.a.c)).toEqual(['A10', 'A2', null]);
  });
});
