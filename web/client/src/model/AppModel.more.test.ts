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

import { describe, expect, it, vi } from 'vitest';
import { messagesOf } from '../i18n';
import { ApiError, type Api } from './api';
import { AppModel } from './AppModel';
import type { PeptideQuery, PrideFile, PrideProject, Spectrum } from './types';

const m = messagesOf('en');

const spectrum = (id: string, peptideSequence: string | null = null): Spectrum => ({
  id,
  msLevel: 2,
  precursor: { mz: 500, charge: 2 },
  retentionTime: null,
  peptideSequence,
  peaks: [{ mz: 100, intensity: 1 }],
});

const query: PeptideQuery = {
  sequence: 'PEPTIDE',
  maxCharge: 1,
  massType: 'MONOISOTOPIC',
  ions: [],
  modifications: [],
};

const project = { accession: 'PXD000001' } as PrideProject;
const file: PrideFile = { name: 'run.mgf', category: 'PEAK', sizeBytes: 1000, downloadUri: 'x' };

const fakeApi = (operations: Partial<Record<keyof Api, unknown>>) =>
  ({
    compareSpectra: vi.fn().mockResolvedValue({ cosine: 0.5, matchedPeaks: 1 }),
    ...operations,
  }) as unknown as Api;

describe('AppModel remaining operations', () => {
  it('loads a sample, annotates, and reports a missing spectrum', async () => {
    const spectra = [spectrum('a', 'PEPTIDE'), spectrum('b', 'PEPTIDE')];
    const api = fakeApi({
      parseSpectra: vi.fn().mockResolvedValue({ spectra, issues: [] }),
      annotate: vi.fn().mockResolvedValue({
        peptide: 'PEPTIDE',
        annotations: [],
        theoreticalIonCount: 1,
        explainedIntensityRatio: 0,
        ionCoverage: 0,
      }),
      theoreticalSpectrum: vi.fn().mockResolvedValue(spectrum('theory', 'PEPTIDE')),
    });
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('{"spectra":[]}', { status: 200 })),
    );
    const model = new AppModel(api);
    await model.annotateSelected('PEPTIDE', { value: 20, unit: 'PPM' });
    expect(model.status.get().render(m)).toContain(m.error.noSpectrumSelected);

    await model.loadSample('/samples/demo.json', 'demo.json', 'LENIENT');
    expect(model.spectra.get()).toHaveLength(2);
    await model.annotateSelected('', { value: 20, unit: 'PPM' });
    model.selectSpectrum(spectra[0]);
    model.chooseReference(spectra[1]);
    model.setComparisonTolerance({ value: 20, unit: 'PPM' });
    model.setComparisonTolerance({ value: 10, unit: 'DA' });
    await model.loadReferenceSpectra(new Blob(), 'empty.mgf', 'LENIENT');
    api.parseSpectra = vi.fn().mockResolvedValue({ spectra: [], issues: [] });
    const empty = new AppModel(api);
    await empty.loadReferenceSpectra(new Blob(), 'empty.mgf', 'LENIENT');
    expect(empty.status.get().render(m)).toContain('empty.mgf');

    await model.loadReferenceSpectra(new Blob(), 'ref.json', 'LENIENT');
    model.chooseReference(spectra[0]);
    model.clearReference();
    await model.showTheoreticalReference('PEPTIDE');
    expect(await model.analyzeDecoy(query, 'REVERSE')).toBeNull();
  });

  it('reads PRIDE pages, sizes and download failures', async () => {
    const api = fakeApi({
      searchPrideProjects: vi
        .fn()
        .mockResolvedValueOnce({ projects: [] })
        .mockResolvedValueOnce({ projects: [project] }),
      fetchPrideProject: vi.fn().mockResolvedValue(project),
      fetchPrideFiles: vi.fn().mockResolvedValue([file]),
      prideFileSize: vi.fn().mockResolvedValue(1200),
      startDownload: vi.fn().mockRejectedValue(new ApiError('nope', 500, 'REMOTE')),
      digestProtein: vi.fn().mockResolvedValue({
        protein: { accession: 'P1' },
        peptides: [],
      }),
      decoyPeptide: vi.fn().mockRejectedValue(new ApiError('bad', 400, 'PARSING')),
      analyzePeptide: vi.fn(),
    });
    const model = new AppModel(api, async () => undefined);
    expect(await model.checkPrideFileSize(file)).toBeNull();
    await model.searchPrideProjects('  none  ', 0);
    expect(model.status.get().render(m)).toContain('none');
    await model.searchPrideProjects('human', 0);
    await model.fetchPrideProject('PXD000001');
    await model.selectPrideProject(project);
    expect(await model.checkPrideFileSize(file)).toBe(1200);
    expect(await model.downloadPrideFile(file, 1200, 'LENIENT')).toBe(false);
    await model.fetchProtein('P1', {
      protease: 'TRYPSIN',
      missedCleavages: 0,
      minLength: 6,
      maxLength: 30,
      massType: 'MONOISOTOPIC',
    });
    expect(await model.analyzeDecoy(query, 'SHUFFLE')).toBeNull();
    model.report(model.status.get());
  });
});
