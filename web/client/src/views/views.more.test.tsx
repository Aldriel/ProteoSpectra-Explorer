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
import { copyToClipboard } from '../controllers/navigator';
import { MessagesContext, messagesOf } from '../i18n';
import { ConfirmDownloadDialog } from './Dialogs';
import { HelpPanel } from './HelpPanel';
import { MenuBar } from './MenuBar';
import { DataTable } from './common/DataTable';
import { useContextMenu } from './common/ContextMenu';

const en = messagesOf('en');

function wrap(node: ReactNode) {
  return render(<MessagesContext.Provider value={en}>{node}</MessagesContext.Provider>);
}

describe('remaining view interactions', () => {
  it('drives the menu bar with the keyboard and a click outside', async () => {
    const action = vi.fn();
    wrap(
      <MenuBar
        menus={[
          {
            label: 'File',
            items: [
              { label: 'Open', action },
              'separator',
              { label: 'Samples', items: [{ label: 'Demo', action }] },
            ],
          },
          { label: 'Help', items: [{ label: 'Guide', action }] },
        ]}
      />,
    );
    const file = screen.getByRole('menuitem', { name: 'File' });
    fireEvent.keyDown(file, { key: 'Enter' });
    fireEvent.keyDown(screen.getByRole('menu'), { key: 'ArrowDown' });
    fireEvent.keyDown(screen.getByRole('menu'), { key: 'ArrowUp' });
    fireEvent.keyDown(screen.getByRole('menuitem', { name: /Samples/ }), { key: 'ArrowRight' });
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    fireEvent.keyDown(window, { key: 'ArrowLeft' });
    fireEvent.mouseEnter(screen.getByRole('menuitem', { name: 'Help' }));
    fireEvent.mouseDown(document.body);
    fireEvent.mouseDown(file);
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.mouseDown(file);
    fireEvent.click(screen.getByRole('menuitem', { name: 'Open' }));
    expect(action).toHaveBeenCalled();
  });

  it('closes a context menu from a click elsewhere and selects a table row', () => {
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
    wrap(
      <>
        <Host />
        <DataTable
          label="rows"
          columns={[{ header: 'A', cell: (row: string) => row }]}
          rows={['one']}
          rowKey={(row) => row}
          selected={null}
          onSelect={() => undefined}
          placeholder="empty"
        />
      </>,
    );
    fireEvent.click(screen.getByText('open'));
    fireEvent.mouseDown(document.body);
    fireEvent.mouseDown(screen.getByText('one'), { button: 0 });
    fireEvent.mouseDown(screen.getByText('one'), { button: 1 });
  });

  it('answers the download confirmation and copies a rejected clipboard write', async () => {
    const onAnswer = vi.fn();
    const first = wrap(
      <ConfirmDownloadDialog fileName="big.mgf" size="60 MB" onAnswer={onAnswer} />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Download' }));
    expect(onAnswer).toHaveBeenCalledWith(true);
    first.unmount();
    wrap(<ConfirmDownloadDialog fileName="big.mgf" size="60 MB" onAnswer={onAnswer} />);
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(onAnswer).toHaveBeenCalledWith(false);
    vi.mocked(navigator.clipboard.writeText).mockRejectedValueOnce(new Error('denied'));
    copyToClipboard('PEPTIDE');
  });

  it('chooses another help section and searches with one occurrence', () => {
    const onClose = vi.fn();
    wrap(<HelpPanel locale="en" request={{ section: 'peptide', serial: 1 }} onClose={onClose} />);
    fireEvent.click(screen.getAllByRole('option')[2]);
    fireEvent.change(screen.getByLabelText('Search:'), { target: { value: 'USI' } });
    fireEvent.keyDown(window, { key: 'f', ctrlKey: true });
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalled();
  });
});
