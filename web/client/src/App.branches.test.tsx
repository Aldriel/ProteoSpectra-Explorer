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

import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import type { PrideFile, PrideProject, Spectrum } from './model/types';

const identified: Spectrum = {
  id: 'scan=1',
  msLevel: 2,
  precursor: { mz: 400.687, charge: 2 },
  retentionTime: 12.5,
  peptideSequence: 'PEPTIDE',
  peaks: [
    { mz: 148.06, intensity: 20 },
    { mz: 263.08, intensity: 40 },
  ],
};

const bare: Spectrum = {
  id: 'bare',
  msLevel: 2,
  precursor: null,
  retentionTime: null,
  peptideSequence: null,
  peaks: [{ mz: 100, intensity: 0 }],
};

const project: PrideProject = {
  accession: 'PXD000001',
  title: 'Demo',
  description: 'A demo project',
  submissionDate: '2012-01-01',
  publicationDate: '2012-02-01',
  doi: '',
  keywords: [],
  organisms: [],
  instruments: [],
  submitters: [],
};

const files: PrideFile[] = [
  { name: 'run.mgf', category: 'PEAK', sizeBytes: 30, downloadUri: 'https://ftp/run.mgf' },
  { name: 'slow.mgf', category: 'PEAK', sizeBytes: 30, downloadUri: 'https://ftp/slow.mgf' },
];

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

beforeEach(() => {
  localStorage.setItem('proteospectra.locale', 'en');
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const path = url.includes('/api/') ? url.slice(url.indexOf('/api/') + 4) : url;
      const method = init?.method ?? 'GET';
      if (!url.includes('/api/')) {
        return new Response('{"spectra":[]}', { status: 200 });
      }
      if (path.startsWith('/spectra/parse')) {
        return json({ spectra: [identified, bare], issues: [] });
      }
      if (path.startsWith('/spectra/annotate')) {
        return json({
          peptide: 'PEPTIDE',
          annotations: [
            {
              peak: identified.peaks[0],
              ion: { type: 'Y', ordinal: 1, charge: 1, mz: 148.06, label: 'y1' },
              errorPpm: -1.2,
              label: 'y1',
            },
          ],
          theoreticalIonCount: 12,
          explainedIntensityRatio: 0.8,
          ionCoverage: 0.75,
        });
      }
      if (path.startsWith('/spectra/theoretical')) {
        return json(identified);
      }
      if (path.startsWith('/spectra/compare')) {
        return json({ cosine: 0.9, matchedPeaks: 2 });
      }
      if (path.startsWith('/uniprot/')) {
        return json({
          protein: {
            accession: 'Q22222',
            entryName: 'DEMO_HUMAN',
            proteinName: 'Demo',
            geneName: 'DEMO',
            organism: 'Homo sapiens',
            taxonId: 9606,
            sequence: 'MKWVTFISLLR',
            reviewed: false,
          },
          protease: 'TRYPSIN',
          minLength: 6,
          maxLength: 30,
          massType: 'AVERAGE',
          proteinMass: null,
          peptides: [
            {
              sequence: 'MKWVTFISLLR',
              start: 1,
              end: 11,
              missedCleavages: 0,
              neutralMass: 1400.7,
              mz1: 1401.7,
              mz2: 701.4,
            },
          ],
          skippedPeptides: 2,
        });
      }
      if (path.startsWith('/pride/projects?')) {
        return json({
          query: 'hemoglobin',
          page: 0,
          projects: [project, { ...project, accession: 'PXD000002', doi: '10.1/x' }],
          lastPage: true,
        });
      }
      if (path.includes('/files/size')) {
        return json({ sizeBytes: 30 });
      }
      if (path.includes('/files')) {
        return json(files);
      }
      if (path.startsWith('/pride/projects/')) {
        return json(project);
      }
      if (path.startsWith('/pride/downloads') && method === 'POST') {
        return json({
          id: 'd1',
          accession: 'PXD000001',
          fileName: 'slow.mgf',
          state: 'DOWNLOADING',
          receivedBytes: 0,
          totalBytes: 30,
          errorKind: null,
          error: null,
        });
      }
      if (path.includes('/pride/downloads/') && method === 'DELETE') {
        return json({
          id: 'd1',
          accession: 'PXD000001',
          fileName: 'slow.mgf',
          state: 'CANCELLED',
          receivedBytes: 0,
          totalBytes: 30,
          errorKind: null,
          error: null,
        });
      }
      if (path.startsWith('/pride/downloads/')) {
        return json({
          id: 'd1',
          accession: 'PXD000001',
          fileName: 'slow.mgf',
          state: 'DOWNLOADING',
          receivedBytes: 4,
          totalBytes: 30,
          errorKind: null,
          error: null,
        });
      }
      if (path.startsWith('/peptide')) {
        return json({
          proForma: 'PEPTIDE',
          sequence: 'PEPTIDE',
          length: 7,
          massType: 'MONOISOTOPIC',
          neutralMass: 799.36,
          chargeStates: [{ charge: 1, mz: 800.367 }],
          fragments: [],
        });
      }
      return json({ error: 'unexpected ' + path }, 500);
    }),
  );
});

describe('App remaining actions', () => {
  it('uses menus, files, peaks and the UniProt mass type', async () => {
    render(<App />);
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'File' }));
    fireEvent.click(screen.getByRole('menuitem', { name: /Open spectrum file/ }));
    const inputs = document.querySelectorAll('input[type=file]');
    fireEvent.change(inputs[0], {
      target: { files: [new File(['{}'], 'run.json', { type: 'application/json' })] },
    });
    await screen.findAllByText(/scan=1/);
    fireEvent.click(screen.getByRole('button', { name: 'Open file…' }));
    fireEvent.change(document.querySelectorAll('input[type=file]')[0], { target: { files: [] } });
    fireEvent.change(screen.getAllByLabelText('Tolerance')[1], { target: { value: 'DA' } });
    fireEvent.click(screen.getByRole('button', { name: 'Annotate' }));
    await screen.findByText(/y1/);
    fireEvent.click(screen.getByText('y1'));
    fireEvent.click(screen.getByRole('button', { name: 'Other file…' }));
    fireEvent.change(document.querySelectorAll('input[type=file]')[1], {
      target: { files: [new File(['{}'], 'ref.json', { type: 'application/json' })] },
    });
    await screen.findByText(/Cosine similarity/);
    const reference = screen.getByLabelText('Compare with') as HTMLSelectElement;
    if (reference.options.length > 1) {
      fireEvent.change(reference, { target: { value: '1' } });
    }
    fireEvent.contextMenu(screen.getAllByText(/scan=1/)[0]);
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Copy sequence' }));
    fireEvent.contextMenu(screen.getAllByText(/scan=1/)[0]);
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Use as reference spectrum' }));
    fireEvent.click(screen.getAllByText('bare')[0]);
    fireEvent.contextMenu(screen.getAllByText('bare')[0]);
    fireEvent.mouseDown(document.body);

    fireEvent.click(screen.getByRole('tab', { name: 'UniProt' }));
    fireEvent.change(screen.getByLabelText('Accession'), { target: { value: 'Q22222' } });
    fireEvent.change(document.getElementById('digest-mass-type')!, {
      target: { value: 'AVERAGE' },
    });
    fireEvent.change(screen.getByLabelText('Length to'), { target: { value: '4' } });
    fireEvent.blur(screen.getByLabelText('Length to'));
    fireEvent.click(screen.getByRole('button', { name: 'Query UniProt' }));
    await screen.findByText(/TrEMBL/);
    fireEvent.click(screen.getByText('MKWVTFISLLR'));
    fireEvent.contextMenu(screen.getByText('MKWVTFISLLR'));
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Calculate in the Peptide tab' }));
    fireEvent.click(screen.getByRole('tab', { name: 'UniProt' }));
    fireEvent.contextMenu(screen.getByText('MKWVTFISLLR'));
    fireEvent.click(
      await screen.findByRole('menuitem', {
        name: 'Annotate the selected spectrum with this peptide',
      }),
    );

    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Help' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'UniProt website' }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Help' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'PRIDE Archive website' }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Help' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'ProForma notation (PSI)' }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Options' }));
    fireEvent.mouseEnter(screen.getByText('Text size').closest('li')!);
    fireEvent.click(await screen.findByRole('menuitem', { name: /Larger text/ }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Options' }));
    fireEvent.mouseEnter(screen.getByText('Text size').closest('li')!);
    fireEvent.click(await screen.findByRole('menuitem', { name: /Smaller text/ }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Options' }));
    fireEvent.mouseEnter(screen.getByText('Text size').closest('li')!);
    fireEvent.click(await screen.findByRole('menuitem', { name: /Default text size/ }));
    fireEvent.keyDown(window, { key: 'F1' });
    await screen.findByRole('complementary');
    fireEvent.click(screen.getAllByRole('option')[1]);
    fireEvent.keyDown(window, { key: 'o', ctrlKey: true, metaKey: false });
    expect(window.open).toHaveBeenCalled();
  });

  it('cancels a PRIDE download and shows a project without a DOI', async () => {
    render(<App />);
    fireEvent.click(screen.getByRole('tab', { name: 'PRIDE' }));
    const query = document.getElementById('pride-query') as HTMLInputElement;
    fireEvent.change(query, { target: { value: 'PXD000001' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    await screen.findByText('run.mgf');
    fireEvent.change(query, { target: { value: 'hemoglobin' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    await screen.findByText('PXD000002');
    fireEvent.click(screen.getByText('PXD000002'));
    await screen.findByText('slow.mgf');
    fireEvent.doubleClick(screen.getByText('slow.mgf'));
    const cancel = await screen.findByRole('button', { name: 'Cancel' });
    fireEvent.click(cancel);
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Cancel' })).toBeNull());
    fireEvent.click(document.querySelectorAll('.help-button')[3]);
  });
});
