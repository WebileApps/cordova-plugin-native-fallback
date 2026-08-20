'use strict';

const fc = require('fast-check');
const { resolveMode } = require('../../src/js/fallback-utils');

/**
 * Feature: offline-fallback-alert, Property 1: Mode resolution correctness
 * Validates: Requirements 2.2, 2.3, 2.4, 2.5
 */
describe('Feature: offline-fallback-alert, Property 1: Mode resolution correctness', () => {
  it('returns "html" if and only if input is a string whose trimmed lowercase equals "html"; otherwise returns "alert"', () => {
    const arbitraryInput = fc.oneof(
      fc.constant(null),
      fc.constant(undefined),
      fc.constant(''),
      fc.constant('   '),
      fc.constant('\t\n'),
      fc.string(),
      fc.unicodeString(),
      fc.constant('html'),
      fc.constant('HTML'),
      fc.constant('  Html  '),
      fc.constant('hTmL'),
      fc.constant('htmlx'),
      fc.constant('xhtml'),
      fc.integer(),
      fc.boolean(),
      fc.constant(0),
      fc.constant({}),
      fc.constant([])
    );

    fc.assert(
      fc.property(arbitraryInput, (input) => {
        const result = resolveMode(input);

        const expectedHtml =
          typeof input === 'string' && input.trim().toLowerCase() === 'html';

        if (expectedHtml) {
          expect(result).toBe('html');
        } else {
          expect(result).toBe('alert');
        }
      }),
      { numRuns: 200 }
    );
  });
});
