/**
 * Helper functions that simulate the plugin's validation and rendering logic
 * in JavaScript for property-based testability.
 *
 * These functions replicate the native-layer behavior described in the design
 * document so that correctness properties can be verified via fast-check without
 * requiring the Cordova bridge or native runtimes.
 */

const MAX_HTML_SIZE = 524288; // 512 KB

const RETRY_SCRIPT =
  '<script>function retry(){window.location.href=\'app://retry\';}' +
  'window.NativeFallbackRetry=function(){window.location.href=\'app://retry\';};</script>';

/**
 * Resolves the fallback mode from a NativeFallbackMode preference value.
 * Returns "html" only for case-insensitive "html"; all other inputs return "alert".
 *
 * @param {*} preferenceValue - The raw preference value from config.xml
 * @returns {"html"|"alert"}
 */
function resolveMode(preferenceValue) {
  if (typeof preferenceValue === 'string' && preferenceValue.trim().toLowerCase() === 'html') {
    return 'html';
  }
  return 'alert';
}

/**
 * Simulates the setErrorPageHtml validation and storage logic.
 *
 * @param {*} html - The parameter passed to setErrorPageHtml
 * @param {string|null} currentStoredHtml - The currently stored tenant HTML (or null)
 * @returns {{ success: boolean, error?: string, storedHtml: string|null }}
 */
function validateAndStoreHtml(html, currentStoredHtml) {
  // null or undefined
  if (html === null || html === undefined) {
    return {
      success: false,
      error: 'Parameter is required and must be a string',
      storedHtml: currentStoredHtml
    };
  }

  // Non-string type
  if (typeof html !== 'string') {
    return {
      success: false,
      error: 'Expected parameter of type string',
      storedHtml: currentStoredHtml
    };
  }

  // Empty string clears storage
  if (html === '') {
    return {
      success: true,
      storedHtml: null
    };
  }

  // Oversized string
  if (html.length > MAX_HTML_SIZE) {
    return {
      success: false,
      error: 'HTML content exceeds maximum size of 512 KB',
      storedHtml: currentStoredHtml
    };
  }

  // Valid string - store it
  return {
    success: true,
    storedHtml: html
  };
}

/**
 * Simulates the error page rendering logic.
 * When tenant HTML is stored and non-empty, returns the HTML with the retry script appended.
 * When no tenant HTML is stored, returns null to indicate default page should be used.
 *
 * @param {string|null} tenantHtml - The stored tenant HTML (or null if none stored)
 * @returns {string|null} The rendered HTML with retry script, or null for default page
 */
function renderErrorPage(tenantHtml) {
  if (tenantHtml && tenantHtml.length > 0) {
    return tenantHtml + RETRY_SCRIPT;
  }
  return null;
}

/**
 * Determines whether a URL should be intercepted as a retry request.
 * Returns true only for the exact URL "app://retry".
 *
 * @param {string} url - The URL to check
 * @returns {boolean}
 */
function shouldInterceptUrl(url) {
  return url === 'app://retry';
}

module.exports = {
  MAX_HTML_SIZE,
  RETRY_SCRIPT,
  resolveMode,
  validateAndStoreHtml,
  renderErrorPage,
  shouldInterceptUrl
};
