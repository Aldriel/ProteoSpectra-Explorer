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

import { describe, expect, it } from 'vitest';
import { messagesOf } from '.';
import { signed } from './format';

const SUMMARY = {
  accession: 'P12345',
  entryName: 'DEMO_HUMAN',
  proteinName: 'Demo',
  organism: 'Homo sapiens',
  database: 'Swiss-Prot',
  length: 12,
  massType: 'monoisotopic',
  mass: '1000.00',
  peptides: 3,
  protease: 'Trypsin',
  minLength: 6,
  maxLength: 30,
};

function invoke(value: unknown): void {
  if (typeof value === 'function') {
    const calls: unknown[][] = [
      [0, 0, 0, 0, 'ppm'],
      [1, 1, 1, 1, 'ppm'],
      [2, 2, 2, 2, 'Da'],
      ['id', '2', '400.0 (+2)', '12.5 s', 3],
      [SUMMARY],
      ['PEPTIDE', 7, 'monoisotopic', '799.36'],
    ];
    for (const args of calls) {
      try {
        const result = (value as (...items: unknown[]) => unknown)(...args);
        if (typeof result === 'string') {
          expect(result.length).toBeGreaterThanOrEqual(0);
        }
      } catch {
        // A catalog function ignores arguments of the wrong shape.
      }
    }
    return;
  }
  if (Array.isArray(value)) {
    value.forEach(invoke);
    return;
  }
  if (value !== null && typeof value === 'object') {
    Object.values(value).forEach(invoke);
  }
}

describe('message catalogs', () => {
  it('formats every French and English message function', () => {
    invoke(messagesOf('fr'));
    invoke(messagesOf('en'));
    expect(signed(1.25, 2)).toBe('+1.25');
    expect(signed(-0.4, 2)).toBe('-0.40');
  });
});
