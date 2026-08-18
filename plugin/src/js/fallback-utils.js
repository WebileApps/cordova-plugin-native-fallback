'use strict';

/**
 * Retry script injected into custom HTML pages.
 * Defines global retry() and NativeFallbackRetry() functions
 * that navigate to "app://retry" for native interception.
 */
var RETRY_SCRIPT = '<script>\n' +
  'function retry() { window.location.href = "app://retry"; }\n' +
  'function NativeFallbackRetry() { window.location.href = "app://retry"; }\n' +
  'window.retry = retry;\n' +
  'window.NativeFallbackRetry = NativeFallbackRetry;\n' +
  '</script>';

/**
 * Resolves the fallback mode from a raw preference string.
 *
 * Returns "html" if the trimmed, lowercased input equals "html".
 * Returns "alert" for all other inputs (including null, undefined,
 * empty string, and invalid values).
 *
 * @param {*} input - Raw NativeFallbackMode preference value
 * @returns {string} "html" or "alert"
 */
function resolveMode(input) {
  if (input == null || typeof input !== 'string') {
    return 'alert';
  }
  var normalized = input.trim().toLowerCase();
  if (normalized === 'html') {
    return 'html';
  }
  return 'alert';
}

/**
 * Resolves the custom HTML preference value.
 *
 * Returns null if the input is null, undefined, not a string,
 * or consists only of whitespace. Otherwise returns the original
 * (untrimmed) input string.
 *
 * @param {*} input - Raw NativeFallbackHtml preference value
 * @returns {string|null} The original string or null
 */
function resolveCustomHtml(input) {
  if (input == null || typeof input !== 'string') {
    return null;
  }
  if (input.trim() === '') {
    return null;
  }
  return input;
}

/**
 * Default offline HTML page displayed when no custom HTML is configured.
 * Self-contained page with inline CSS, a CSS-rendered disconnected Wi-Fi icon,
 * "You're offline" badge, heading, description, and a gradient retry button.
 */
var DEFAULT_OFFLINE_HTML = '<!DOCTYPE html>' +
  '<html>' +
  '<head>' +
  '<meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">' +
  '<style>' +
  '* { margin: 0; padding: 0; box-sizing: border-box; }' +
  'body {' +
  '  background-color: #12141c;' +
  '  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;' +
  '  display: flex;' +
  '  align-items: center;' +
  '  justify-content: center;' +
  '  min-height: 100vh;' +
  '  padding: 24px;' +
  '  text-align: center;' +
  '}' +
  '.container {' +
  '  display: flex;' +
  '  flex-direction: column;' +
  '  align-items: center;' +
  '  max-width: 400px;' +
  '  width: 100%;' +
  '}' +
  '.icon-container {' +
  '  width: 120px;' +
  '  height: 120px;' +
  '  border-radius: 50%;' +
  '  background: rgba(255, 82, 82, 0.12);' +
  '  display: flex;' +
  '  align-items: center;' +
  '  justify-content: center;' +
  '  margin-bottom: 32px;' +
  '  position: relative;' +
  '}' +
  '.wifi-icon {' +
  '  position: relative;' +
  '  width: 50px;' +
  '  height: 40px;' +
  '}' +
  '.arc {' +
  '  position: absolute;' +
  '  border: 3px solid #ff5252;' +
  '  border-radius: 50%;' +
  '  border-bottom-color: transparent;' +
  '  border-left-color: transparent;' +
  '  border-right-color: transparent;' +
  '}' +
  '.arc1 {' +
  '  width: 50px;' +
  '  height: 50px;' +
  '  top: 0;' +
  '  left: 0;' +
  '}' +
  '.arc2 {' +
  '  width: 36px;' +
  '  height: 36px;' +
  '  top: 7px;' +
  '  left: 7px;' +
  '}' +
  '.arc3 {' +
  '  width: 22px;' +
  '  height: 22px;' +
  '  top: 14px;' +
  '  left: 14px;' +
  '}' +
  '.dot {' +
  '  position: absolute;' +
  '  width: 8px;' +
  '  height: 8px;' +
  '  background: #ff5252;' +
  '  border-radius: 50%;' +
  '  bottom: 2px;' +
  '  left: 50%;' +
  '  transform: translateX(-50%);' +
  '}' +
  '.slash {' +
  '  position: absolute;' +
  '  width: 3px;' +
  '  height: 55px;' +
  '  background: #ff5252;' +
  '  top: 50%;' +
  '  left: 50%;' +
  '  transform: translate(-50%, -50%) rotate(45deg);' +
  '}' +
  '.badge {' +
  '  font-size: 12px;' +
  '  letter-spacing: 2px;' +
  '  color: #ff8a8a;' +
  '  background: rgba(255, 82, 82, 0.12);' +
  '  border: 1px solid rgba(255, 82, 82, 0.3);' +
  '  padding: 8px 16px;' +
  '  border-radius: 20px;' +
  '  text-transform: uppercase;' +
  '  margin-bottom: 20px;' +
  '}' +
  'h1 {' +
  '  font-size: 22px;' +
  '  font-weight: 700;' +
  '  color: #ffffff;' +
  '  margin-bottom: 12px;' +
  '}' +
  'p {' +
  '  font-size: 14.5px;' +
  '  line-height: 1.7;' +
  '  color: #a4a8b5;' +
  '  margin-bottom: 36px;' +
  '}' +
  '.retry-btn {' +
  '  max-width: 320px;' +
  '  width: 100%;' +
  '  padding: 16px 32px;' +
  '  border-radius: 30px;' +
  '  font-size: 16px;' +
  '  font-weight: 700;' +
  '  color: #ffffff;' +
  '  background: linear-gradient(135deg, #2b5fd9, #1aa39a);' +
  '  border: none;' +
  '  cursor: pointer;' +
  '}' +
  '</style>' +
  '</head>' +
  '<body>' +
  '<div class="container">' +
  '<div class="icon-container">' +
  '<div class="wifi-icon">' +
  '<div class="arc arc1"></div>' +
  '<div class="arc arc2"></div>' +
  '<div class="arc arc3"></div>' +
  '<div class="dot"></div>' +
  '</div>' +
  '<div class="slash"></div>' +
  '</div>' +
  '<div class="badge">You\'re offline</div>' +
  '<h1>Unable to load content</h1>' +
  '<p>It looks like you don\'t have an internet connection right now. Please check your Wi-Fi or mobile data and try again.</p>' +
  '<button class="retry-btn" onclick="retry()">Retry</button>' +
  '</div>' +
  '<script>' +
  'function retry() { window.location.href = "app://retry"; }' +
  'function NativeFallbackRetry() { window.location.href = "app://retry"; }' +
  'window.retry = retry;' +
  'window.NativeFallbackRetry = NativeFallbackRetry;' +
  '</script>' +
  '</body>' +
  '</html>';

/**
 * Injects the retry script into an HTML string.
 *
 * Finds the last case-insensitive occurrence of </body> and inserts
 * the retry script immediately before it. If no </body> is found,
 * appends the retry script at the end of the string.
 *
 * @param {string} html - HTML string to inject the retry script into
 * @returns {string} Modified HTML with retry script injected
 */
function injectRetryScript(html) {
  // Find the last occurrence of </body> (case-insensitive)
  var bodyCloseRegex = /<\/body>/gi;
  var lastIndex = -1;
  var match;

  while ((match = bodyCloseRegex.exec(html)) !== null) {
    lastIndex = match.index;
  }

  if (lastIndex !== -1) {
    // Insert retry script before the last </body>
    return html.substring(0, lastIndex) + RETRY_SCRIPT + html.substring(lastIndex);
  }

  // No </body> found — append at end
  return html + RETRY_SCRIPT;
}

module.exports = {
  resolveMode: resolveMode,
  resolveCustomHtml: resolveCustomHtml,
  injectRetryScript: injectRetryScript,
  RETRY_SCRIPT: RETRY_SCRIPT,
  DEFAULT_OFFLINE_HTML: DEFAULT_OFFLINE_HTML
};
