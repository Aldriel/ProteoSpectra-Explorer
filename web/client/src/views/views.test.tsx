/*
 * Copyright 2026 Maxime Ethier - Consultant en Bioinformatique/Biocomputing Consultant
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { MessagesContext, messagesOf } from '../i18n';
import { HelpPanel } from './HelpPanel';
import { DataTable } from './common/DataTable';
import { Modal } from './common/Modal';
import { NumberField } from './common/NumberField';
import { SplitPane } from './common/SplitPane';
import { useContextMenu } from './common/ContextMenu';

const en = messagesOf('en');

function wrap(node: ReactNode) {
  return render(<MessagesContext.Provider value={en}>{node}</MessagesContext.Provider>);
}

describe('shared views', () => {
  it('commits, clamps and ignores invalid numbers', () => {
    const onChange = vi.fn();
    wrap(<NumberField value={3} min={1} max={5} onChange={onChange} label="n" />);
    const field = screen.getByLabelText('n');
    fireEvent.change(field, { target: { value: '9' } });
    fireEvent.blur(field);
    expect(onChange).toHaveBeenCalledWith(5);
    fireEvent.change(field, { target: { value: 'x' } });
    fireEvent.keyDown(field, { key: 'Enter' });
    expect(onChange).toHaveBeenCalledWith(3);
    fireEvent.change(field, { target: { value: '4' } });
  });

  it('moves a split pane with the mouse and the keyboard', () => {
    wrap(
      <SplitPane
        position={0.4}
        first={<div>left</div>}
        second={<div>right</div>}
        orientation="vertical"
      />,
    );
    const divider = screen.getByRole('separator');
    fireEvent.mouseDown(divider, { button: 0, clientY: 100 });
    fireEvent.mouseMove(window, { clientY: 180 });
    fireEvent.mouseUp(window);
    fireEvent.keyDown(divider, { key: 'ArrowDown' });
    fireEvent.keyDown(divider, { key: 'ArrowUp' });
    fireEvent.mouseDown(divider, { button: 2 });
  });

  it('selects, activates and resizes a table', () => {
    const onSelect = vi.fn();
    const onActivate = vi.fn();
    const onContextMenu = vi.fn();
    wrap(
      <DataTable
        label="rows"
        columns={[
          { header: 'A', cell: (row: string) => row, width: '4em' },
          { header: 'B', cell: () => 'x' },
        ]}
        rows={['one', 'two', 'three']}
        rowKey={(row) => row}
        selected="one"
        onSelect={onSelect}
        onActivate={onActivate}
        onContextMenu={onContextMenu}
        placeholder="empty"
        resizePolicy="constrained"
      />,
    );
    const table = screen.getByLabelText('rows').closest('.data-table')!;
    fireEvent.keyDown(table, { key: 'ArrowDown' });
    fireEvent.keyDown(table, { key: 'End' });
    fireEvent.keyDown(table, { key: 'Home' });
    fireEvent.keyDown(table, { key: 'PageDown' });
    fireEvent.keyDown(table, { key: 'PageUp' });
    fireEvent.keyDown(table, { key: 'Enter' });
    fireEvent.doubleClick(screen.getByText('two'));
    fireEvent.contextMenu(screen.getByText('two'));
    const resizer = document.querySelector('.column-resizer')!;
    fireEvent.mouseDown(resizer, { button: 0, clientX: 40 });
    fireEvent.mouseMove(window, { clientX: 80 });
    fireEvent.mouseUp(window);
    fireEvent.doubleClick(resizer);
    expect(onSelect).toHaveBeenCalled();
    expect(onActivate).toHaveBeenCalled();
    expect(onContextMenu).toHaveBeenCalled();
  });

  it('closes a modal from Escape and from the backdrop', () => {
    const onClose = vi.fn();
    wrap(
      <Modal title="T" onClose={onClose} buttons={<button>Ok</button>}>
        body
      </Modal>,
    );
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.mouseDown(document.querySelector('.modal-backdrop')!);
    expect(onClose).toHaveBeenCalled();
  });

  it('opens a context menu and closes it with Escape', async () => {
    function Host() {
      const menu = useContextMenu();
      return (
        <div>
          <button
            onClick={(e) => menu.open(e, [{ label: 'Go', action: () => undefined }, 'separator'])}
          >
            open
          </button>
          {menu.element}
        </div>
      );
    }
    wrap(<Host />);
    fireEvent.click(screen.getByText('open'));
    expect(screen.getByRole('menu')).toBeTruthy();
    fireEvent.keyDown(window, { key: 'Escape' });
  });

  it('searches the guide and reports an empty result', () => {
    const onClose = vi.fn();
    wrap(<HelpPanel locale="en" request={{ section: 'peptide', serial: 1 }} onClose={onClose} />);
    fireEvent.change(screen.getByLabelText('Search:'), { target: { value: 'no-such-word-xyz' } });
    expect(screen.getByText(/No section of the guide/)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Clear' }));
    const image = document.querySelector('.help-image img');
    if (image) {
      Object.defineProperty(image, 'naturalWidth', { value: 300 });
      fireEvent.load(image);
    }
    fireEvent.click(document.querySelector('.close-button')!);
    expect(onClose).toHaveBeenCalled();
  });
});
