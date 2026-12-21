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
import type {
  AnnotationResult,
  PeptideReport,
  PrideFile,
  PrideProject,
  Spectrum,
} from './model/types';

const peptide: PeptideReport = {
  proForma: 'PEPTIDE',
  sequence: 'PEPTIDE',
  length: 7,
  massType: 'MONOISOTOPIC',
  neutralMass: 799.35996,
  chargeStates: [
    { charge: 1, mz: 800.367 },
    { charge: 2, mz: 400.687 },
  ],
  fragments: [
    { type: 'B', ordinal: 1, charge: 1, mz: 98.06, label: 'b1' },
    { type: 'Y', ordinal: 1, charge: 1, mz: 148.06, label: 'y1' },
  ],
};

const spectrum = (id: string, peptideSequence: string | null): Spectrum => ({
  id,
  msLevel: 2,
  precursor: { mz: 400.687, charge: 2 },
  retentionTime: 12.5,
  peptideSequence,
  peaks: [
    { mz: 148.0604, intensity: 20 },
    { mz: 263.0874, intensity: 40 },
    { mz: 574.271, intensity: 70 },
  ],
});

const spectra = [spectrum('scan=2001', 'PEPTIDE'), spectrum('scan=2002', 'ELVISLIVESK')];

const annotation: AnnotationResult = {
  peptide: 'PEPTIDE',
  annotations: [
    {
      peak: spectra[0].peaks[0],
      ion: { type: 'Y', ordinal: 1, charge: 1, mz: 148.06, label: 'y1' },
      errorPpm: 1.2,
      label: 'y1',
    },
  ],
  theoreticalIonCount: 12,
  explainedIntensityRatio: 0.8,
  ionCoverage: 0.75,
};

const project: PrideProject = {
  accession: 'PXD000001',
  title: 'Demo',
  description: 'A demo project',
  submissionDate: '2012-01-01',
  publicationDate: '2012-02-01',
  doi: '10.6019/PXD000001',
  keywords: ['human'],
  organisms: ['Homo sapiens'],
  instruments: ['LTQ'],
  submitters: ['A. User'],
};

const files: PrideFile[] = [
  { name: 'run.mgf', category: 'PEAK', sizeBytes: 30, downloadUri: 'https://ftp/run.mgf' },
  {
    name: 'large.mgf',
    category: 'PEAK',
    sizeBytes: 62_914_560,
    downloadUri: 'https://ftp/large.mgf',
  },
  { name: 'unknown.mgf', category: 'PEAK', sizeBytes: 0, downloadUri: 'https://ftp/unknown.mgf' },
  { name: 'run.raw', category: 'RAW', sizeBytes: 999, downloadUri: 'https://ftp/run.raw' },
];

const digest = {
  protein: {
    accession: 'P12345',
    entryName: 'DEMO_HUMAN',
    proteinName: 'Demo protein',
    geneName: 'DEMO',
    organism: 'Homo sapiens',
    taxonId: 9606,
    sequence: 'MKWVTFISLLRPKAAEK',
    reviewed: true,
  },
  protease: 'TRYPSIN',
  minLength: 6,
  maxLength: 30,
  massType: 'MONOISOTOPIC',
  proteinMass: 2045.1,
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
  skippedPeptides: 1,
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function installFetch() {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const path = url.includes('/api/') ? url.slice(url.indexOf('/api/') + 4) : url;
      if (!url.includes('/api/')) {
        return new Response('{"spectra":[]}', { status: 200 });
      }
      const method = init?.method ?? 'GET';
      if (path.startsWith('/peptide/decoy')) {
        return json({ sequence: 'EDITPEP' });
      }
      if (path.startsWith('/peptide')) {
        if (path.includes('sequence=PEPXIDE')) {
          return json({ error: 'bad peptide', kind: 'PARSING' }, 400);
        }
        return json(peptide);
      }
      if (path.startsWith('/spectra/parse')) {
        const name = new URL(url, 'http://localhost').searchParams.get('name') ?? '';
        const issues = name.includes('error')
          ? [{ severity: 'ERROR', location: 'line 1', message: 'bad peak' }]
          : [];
        return json({ spectra, issues });
      }
      if (path.startsWith('/spectra/annotate')) {
        return json(annotation);
      }
      if (path.startsWith('/spectra/theoretical')) {
        return json(spectrum('theoretical', 'PEPTIDE'));
      }
      if (path.startsWith('/spectra/compare')) {
        return json({ cosine: 0.91, matchedPeaks: 3 });
      }
      if (path.startsWith('/pride/spectrum')) {
        return json({ spectra: [spectra[0]], issues: [] });
      }
      if (path.startsWith('/uniprot/')) {
        if (path.includes('Q99999')) {
          return json({ error: 'missing', kind: 'NOT_FOUND' }, 404);
        }
        return json(digest);
      }
      if (path.startsWith('/pride/projects?')) {
        const query = new URL(url, 'http://localhost').searchParams.get('q') ?? '';
        const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
        if (query === 'none') {
          return json({ query, page, projects: [], lastPage: true });
        }
        const projects = Array.from({ length: page === 0 ? 25 : 1 }, (_, i) => ({
          ...project,
          accession: `PXD00000${i + 1}`,
          title: `Project ${i + 1}`,
        }));
        return json({ query, page, projects, lastPage: page > 0 });
      }
      if (path.includes('/files/size')) {
        const name = new URL(url, 'http://localhost').searchParams.get('name') ?? '';
        if (name.startsWith('large')) {
          return json({ sizeBytes: 62_914_560 });
        }
        if (name.startsWith('unknown')) {
          return json({ sizeBytes: -1 });
        }
        return json({ sizeBytes: 30 });
      }
      if (path.includes('/files') && !path.includes('/size')) {
        return json(files);
      }
      if (path.startsWith('/pride/projects/')) {
        return json(project);
      }
      if (path.startsWith('/pride/downloads') && method === 'POST') {
        return json({
          id: 'd1',
          accession: 'PXD000001',
          fileName: 'run.mgf',
          state: 'DOWNLOADING',
          receivedBytes: 0,
          totalBytes: 30,
          errorKind: null,
          error: null,
        });
      }
      if (path.includes('/pride/downloads/') && path.endsWith('/spectra')) {
        return json({ spectra, issues: [] });
      }
      if (path.includes('/pride/downloads/') && path.endsWith('/file')) {
        return new Response('raw', { status: 200 });
      }
      if (path.includes('/pride/downloads/') && method === 'DELETE') {
        return json({
          id: 'd1',
          accession: 'PXD000001',
          fileName: 'run.mgf',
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
          fileName: 'run.mgf',
          state: 'DONE',
          receivedBytes: 30,
          totalBytes: 30,
          errorKind: null,
          error: null,
        });
      }
      return json({ error: 'unexpected ' + path }, 500);
    }),
  );
}

beforeEach(() => {
  localStorage.setItem('proteospectra.locale', 'en');
  installFetch();
});

function renderApp() {
  return render(<App />);
}

describe('App', () => {
  it('computes a peptide, a decoy and reports a bad sequence', async () => {
    renderApp();
    fireEvent.change(screen.getByLabelText('Sequence (ProForma)'), {
      target: { value: 'PEPTIDE' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Calculate' }));
    await screen.findByText(/neutral mass/);
    fireEvent.click(screen.getByRole('button', { name: 'Reverse' }));
    fireEvent.click(screen.getByRole('button', { name: 'Shuffle' }));
    fireEvent.click(screen.getByLabelText(/Oxidation/));
    fireEvent.click(screen.getByLabelText(/^a$/i));
    fireEvent.change(screen.getByLabelText('Max charge'), { target: { value: '4' } });
    fireEvent.blur(screen.getByLabelText('Max charge'));
    fireEvent.change(document.getElementById('peptide-mass-type')!, {
      target: { value: 'AVERAGE' },
    });
    fireEvent.change(screen.getByLabelText('Sequence (ProForma)'), {
      target: { value: 'PEPXIDE' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Calculate' }));
    await screen.findByRole('status');
  });

  it('opens samples, annotates, compares and zooms the chart', async () => {
    renderApp();
    fireEvent.click(screen.getByRole('tab', { name: 'Spectra' }));
    fireEvent.click(await screen.findByRole('button', { name: /01-demo-peptides/ }));
    await screen.findAllByText(/scan=2001/);
    fireEvent.click(screen.getAllByText(/scan=2002/)[0]);
    fireEvent.change(document.getElementById('tolerance')!, { target: { value: 'nope' } });
    fireEvent.click(screen.getByRole('button', { name: 'Annotate' }));
    fireEvent.change(document.getElementById('tolerance')!, { target: { value: '20,5' } });
    fireEvent.change(document.getElementById('annotation-peptide')!, {
      target: { value: 'PEPTIDE' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Annotate' }));
    await screen.findByText(/y1/);
    fireEvent.click(screen.getByText('y1'));
    fireEvent.click(screen.getByRole('button', { name: 'Theoretical spectrum' }));
    await screen.findByText(/Cosine similarity/);
    fireEvent.change(screen.getByLabelText(/Mirror: the reference/), {
      target: { value: 'OVERLAY' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Remove' }));
    const chart = screen.getByRole('img', { name: /Spectrum/ });
    fireEvent.mouseDown(chart, { button: 0, clientX: 120, clientY: 80, detail: 1 });
    fireEvent.mouseMove(window, { clientX: 220, clientY: 80 });
    fireEvent.mouseUp(window, { clientX: 220, clientY: 80 });
    fireEvent.mouseDown(chart, { button: 0, clientX: 160, clientY: 80, detail: 1 });
    fireEvent.mouseUp(window, { clientX: 160, clientY: 80 });
    fireEvent.wheel(chart, { deltaY: -40, clientX: 160, clientY: 80 });
    fireEvent.mouseDown(chart, { button: 0, clientX: 160, clientY: 80, detail: 2 });
    fireEvent.click(screen.getByRole('button', { name: 'Full view' }));
    fireEvent.change(screen.getByLabelText('PRIDE USI'), {
      target: { value: 'mzspec:PXD1:run:scan:1:PEPTIDE/2' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Download' }));
    await screen.findAllByText(/scan=2001/);
    const file = new File(['BEGIN IONS'], 'errors.mgf', { type: 'text/plain' });
    const inputs = document.querySelectorAll('input[type=file]');
    fireEvent.change(inputs[0], { target: { files: [file] } });
    await waitFor(() => expect(screen.getByText(/Reading problems/)).toBeTruthy());
    fireEvent.click(screen.getByText(/Reading problems/));
    fireEvent.change(screen.getByLabelText('Reading'), { target: { value: 'STRICT' } });
    fireEvent.contextMenu(screen.getAllByText(/scan=2001/)[0]);
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Calculate in the Peptide tab' }));
    await screen.findByLabelText('Sequence (ProForma)');
  });

  it('queries UniProt and copies a peptide', async () => {
    renderApp();
    fireEvent.click(screen.getByRole('tab', { name: 'UniProt' }));
    fireEvent.change(screen.getByLabelText('Accession'), { target: { value: 'P12345' } });
    fireEvent.change(screen.getByLabelText('Enzyme'), { target: { value: 'LYS_C' } });
    fireEvent.change(screen.getByLabelText('Missed cleavages'), { target: { value: '2' } });
    fireEvent.blur(screen.getByLabelText('Missed cleavages'));
    fireEvent.change(screen.getByLabelText('Length'), { target: { value: '8' } });
    fireEvent.blur(screen.getByLabelText('Length'));
    fireEvent.click(screen.getByRole('button', { name: 'Query UniProt' }));
    await screen.findByText(/MKWVTFISLLR/);
    fireEvent.doubleClick(screen.getByText('MKWVTFISLLR'));
    fireEvent.click(screen.getByRole('tab', { name: 'UniProt' }));
    fireEvent.contextMenu(screen.getByText('MKWVTFISLLR'));
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Copy sequence' }));
    fireEvent.change(screen.getByLabelText('Accession'), { target: { value: 'Q99999' } });
    fireEvent.click(screen.getByRole('button', { name: 'Query UniProt' }));
    await waitFor(() => expect(screen.getByRole('status').textContent).toMatch(/not found|error/i));
  });

  it('searches PRIDE, downloads files and confirms a large file', async () => {
    renderApp();
    fireEvent.click(screen.getByRole('tab', { name: 'PRIDE' }));
    const query = document.getElementById('pride-query') as HTMLInputElement;
    fireEvent.change(query, { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.change(query, { target: { value: 'none' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    await screen.findByText(/No project matches/);
    fireEvent.change(query, { target: { value: 'hemoglobin' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    await screen.findByText('PXD000001');
    fireEvent.click(screen.getByRole('button', { name: 'Next ▶' }));
    await screen.findByText(/Page 2/);
    fireEvent.click(screen.getByRole('button', { name: '◀ Previous' }));
    fireEvent.change(query, { target: { value: 'PXD000001' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    await screen.findByText('run.mgf');
    fireEvent.click(screen.getByText('10.6019/PXD000001'));
    fireEvent.click(screen.getByLabelText('Readable files only'));
    fireEvent.click(screen.getByLabelText('Readable files only'));
    fireEvent.click(screen.getByText('run.mgf'));
    fireEvent.click(screen.getByRole('button', { name: 'Open in the Spectra tab' }));
    await screen.findAllByText(/scan=2001/);
    fireEvent.click(screen.getByRole('tab', { name: 'PRIDE' }));
    fireEvent.click(screen.getByText('large.mgf'));
    fireEvent.click(screen.getByRole('button', { name: 'Open in the Spectra tab' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Download' }));
    fireEvent.click(screen.getByRole('tab', { name: 'PRIDE' }));
    fireEvent.click(screen.getByText('unknown.mgf'));
    fireEvent.click(screen.getByRole('button', { name: 'Open in the Spectra tab' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Cancel' }));
    fireEvent.click(screen.getByRole('tab', { name: 'PRIDE' }));
    fireEvent.click(screen.getByText('run.raw'));
    fireEvent.click(screen.getByRole('button', { name: 'Download…' }));
    await waitFor(() => expect(HTMLAnchorElement.prototype.click).toHaveBeenCalled());
  });

  it('opens menus, help, dialogs and shortcuts', async () => {
    renderApp();
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'File' }));
    fireEvent.mouseEnter(screen.getByText('Open a sample file').closest('li')!);
    fireEvent.click(await screen.findByRole('menuitem', { name: /01-demo-peptides/ }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Options' }));
    fireEvent.mouseEnter(screen.getByText('Language').closest('li')!);
    fireEvent.click(await screen.findByRole('menuitemradio', { name: 'Français' }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Options' }));
    fireEvent.mouseEnter(screen.getByText('Taille du texte').closest('li')!);
    fireEvent.click(await screen.findByRole('menuitemradio', { name: 'Grande' }));
    fireEvent.keyDown(window, { key: 'F1' });
    await screen.findByRole('complementary', { name: 'Guide d’utilisation' });
    fireEvent.change(document.getElementById('help-search')!, { target: { value: 'zzzz-no-hit' } });
    fireEvent.click(screen.getByRole('button', { name: 'Effacer' }));
    fireEvent.change(document.getElementById('help-search')!, { target: { value: 'tolérance' } });
    fireEvent.click(screen.getAllByRole('option')[0]);
    fireEvent.keyDown(window, { key: 'f', ctrlKey: true });
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.keyDown(window, { key: '2', code: 'Digit2', altKey: true });
    fireEvent.keyDown(window, { key: '=', ctrlKey: true });
    fireEvent.keyDown(window, { key: '-', ctrlKey: true });
    fireEvent.keyDown(window, { key: '0', ctrlKey: true });
    fireEvent.keyDown(window, { key: 'o', ctrlKey: true });
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Aide' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'Raccourcis clavier' }));
    fireEvent.click(screen.getByRole('button', { name: 'Fermer' }));
    fireEvent.mouseDown(screen.getByRole('menuitem', { name: 'Aide' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'À propos de ProteoSpectra-Explorer' }));
    fireEvent.keyDown(window, { key: 'Escape' });
    fireEvent.click(document.querySelectorAll('.help-button')[0]);
    fireEvent.click(document.querySelectorAll('.help-button')[1]);
    fireEvent.click(document.querySelector('.close-button') as HTMLButtonElement);
  });
});
