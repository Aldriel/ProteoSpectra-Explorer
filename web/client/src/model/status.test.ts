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
import { messagesOf } from '../i18n';
import { ApiError } from './api';
import { fromError } from './status';
import type { ErrorKind } from './types';

const m = messagesOf('en');

describe('status messages', () => {
  it('explains every failure kind, with and without a location', () => {
    const kinds: ErrorKind[] = [
      'PARSING',
      'INVALID_INPUT',
      'NOT_FOUND',
      'REMOTE',
      'NETWORK',
      'UNAVAILABLE',
      'INVALID_STATE',
      'TOO_LARGE',
      'UNEXPECTED',
    ];
    for (const kind of kinds) {
      const text = fromError(new ApiError('detail', 400, kind)).render(m);
      expect(text.length).toBeGreaterThan(0);
      const located = fromError(new ApiError('detail', 400, kind, 'line 2')).render(m);
      if (kind !== 'UNAVAILABLE') {
        expect(located).toContain('line 2');
      }
    }
    expect(fromError(new ApiError('offline', 0, null)).render(m)).toContain(m.error.server);
    expect(fromError(new Error('')).render(m)).toContain(m.error.unexpected);
    expect(fromError('plain').render(m)).toContain('plain');
  });
});
