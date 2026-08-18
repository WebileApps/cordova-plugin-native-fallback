# Implementation Plan: Offline Fallback Alert

## Overview

Transform the cordova-plugin-native-fallback plugin from its current basic alert-only behavior into a configurable offline fallback system. The implementation adds preference-based mode selection (alert/html), standardized cross-platform alert text with dark backgrounds, a styled default HTML error page, `app://retry` URL interception, custom HTML support via `NativeFallbackHtml` preference with automatic retry script injection, and the existing `triggerErrorFallback` JS API wired to the new mode-aware logic.

## Tasks

- [x] 1. Plugin configuration and shared logic
  - [x] 1.1 Add preference declarations to plugin.xml
    - Add `<preference name="NativeFallbackMode" default="alert" />` to plugin.xml
    - Add `<preference name="NativeFallbackHtml" default="" />` to plugin.xml
    - _Requirements: 2.6, 2.11_

  - [x] 1.2 Create shared JavaScript utility module for mode resolution, custom HTML resolution, and retry script injection
    - Create `plugin/src/js/fallback-utils.js` with exported functions: `resolveMode(input)`, `resolveCustomHtml(input)`, and `injectRetryScript(html)`
    - `resolveMode`: returns "html" if trimmed lowercase input equals "html", otherwise "alert"
    - `resolveCustomHtml`: returns null if input is null/empty/whitespace-only, otherwise returns the original string
    - `injectRetryScript`: finds last case-insensitive `</body>` and inserts retry script before it; if not found, appends at end
    - The retry script defines global `retry()` and `NativeFallbackRetry()` functions that set `window.location.href` to "app://retry"
    - _Requirements: 2.2, 2.3, 2.4, 2.5, 2.8, 2.9, 2.10, 5.1, 5.2_

  - [x] 1.3 Define the default Offline HTML page as a string constant in the shared utility module
    - Background color #12141c, viewport meta tag with width=device-width, initial-scale=1, user-scalable=no
    - CSS-rendered disconnected Wi-Fi icon (three arcs, center dot, diagonal slash) colored #ff5252 in a circular container with background rgba(255,82,82,0.12)
    - Uppercase "You're offline" badge with font-size 12px, letter-spacing 2px, color #ff8a8a, background rgba(255,82,82,0.12), border 1px solid rgba(255,82,82,0.3)
    - h1 "Unable to load content" with font-size 22px, font-weight 700, color #ffffff
    - Paragraph text with font-size 14.5px, line-height 1.7, color #a4a8b5
    - Retry button with max-width 320px, width 100%, padding 16px 32px, border-radius 30px, font-size 16px, font-weight 700, color #ffffff, linear-gradient(135deg, #2b5fd9, #1aa39a)
    - Button onclick calls `retry()`
    - Inline script defining `retry()` and `NativeFallbackRetry()` setting location to "app://retry"
    - Font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif
    - _Requirements: 4.1, 4.2, 4.3, 4.4, 4.5, 4.6, 4.7, 4.8, 4.9, 5.1, 5.2, 6.4_

- [x] 2. Set up test infrastructure and write property tests for shared logic
  - [x] 2.1 Set up test framework (Jest + fast-check) in the plugin directory
    - Add jest, fast-check as devDependencies in plugin/package.json
    - Configure jest in package.json or jest.config.js
    - Create test directory structure: plugin/test/unit/ and plugin/test/property/
    - _Requirements: (test infrastructure)_

  - [x] 2.2 Write property test for mode resolution
    - **Property 1: Mode Resolution Correctness**
    - Generate arbitrary strings (including nulls, whitespace, mixed case, Unicode)
    - Assert: result is "html" ↔ trimmed lowercase input equals "html"; otherwise "alert"
    - Tag: `Feature: offline-fallback-alert, Property 1: Mode resolution correctness`
    - **Validates: Requirements 2.2, 2.3, 2.4, 2.5**

  - [ ]* 2.3 Write property test for custom HTML resolution
    - **Property 2: Custom HTML Resolution**
    - Generate nullable strings including whitespace-only variants
    - Assert: result is null ↔ input is null/empty/whitespace-only; else non-null
    - Tag: `Feature: offline-fallback-alert, Property 2: Custom HTML resolution`
    - **Validates: Requirements 2.8, 2.10**

  - [ ]* 2.4 Write property test for retry script injection preserving original content
    - **Property 3: Retry Script Injection Preserves Original Content**
    - Generate arbitrary non-empty strings
    - Assert: result contains the original input as a substring
    - Tag: `Feature: offline-fallback-alert, Property 3: Retry script injection preserves original content`
    - **Validates: Requirements 2.9**

  - [ ]* 2.5 Write property test for retry script injection guaranteeing function availability
    - **Property 4: Retry Script Injection Guarantees Function Availability**
    - Generate arbitrary non-empty strings
    - Assert: result contains `function retry()` and `function NativeFallbackRetry()`
    - Tag: `Feature: offline-fallback-alert, Property 4: Retry script injection guarantees function availability`
    - **Validates: Requirements 2.9, 5.1, 5.2**

  - [ ]* 2.6 Write property test for retry script injection placement
    - **Property 5: Retry Script Injection Placement**
    - Generate strings, some containing `</body>` (any case), some without
    - Assert: if input contains `</body>` (case-insensitive), script appears before last `</body>` in output; if not, script is at end
    - Tag: `Feature: offline-fallback-alert, Property 5: Retry script injection placement`
    - **Validates: Requirements 2.9**

  - [ ]* 2.7 Write unit tests for mode resolution, custom HTML resolution, retry script injection, and default HTML content
    - Test mode resolution edge cases: null→alert, ""→alert, "alert"→alert, "html"→html, "  HTML  "→html, "foo"→alert, "htmlx"→alert
    - Test custom HTML resolution: null→null, ""→null, "   "→null, "\t\n"→null, "<html>...</html>"→stored as-is
    - Test retry script injection: with </body>, without </body>, with uppercase </BODY>
    - Verify default HTML page contains required elements: background-color #12141c, viewport meta, "You're offline", "Unable to load content", retry(), NativeFallbackRetry()
    - _Requirements: 2.2, 2.3, 2.4, 2.5, 2.8, 2.9, 2.10, 4.2, 4.3, 4.4, 4.5, 4.8, 5.1, 5.2_

- [x] 3. Checkpoint - Verify shared logic
  - Ensure all tests pass, ask the user if questions arise.

- [x] 4. Implement Android native layer
  - [x] 4.1 Refactor NativeFallback.java to read preferences and store mode/customHtml state
    - In `initialize()`, read `NativeFallbackMode` via `preferences.getString("NativeFallbackMode", "alert")`
    - Normalize: trim, lowercase, validate — store as `fallbackMode` field (ALERT or HTML enum/string)
    - Read `NativeFallbackHtml` via `preferences.getString("NativeFallbackHtml", "")`
    - Store as `customFallbackHtml` (null if empty/whitespace-only)
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.7, 2.8, 2.10_

  - [x] 4.2 Implement mode-aware error handling in Android onReceivedError
    - Refactor `onReceivedError` to call a `handleNavigationError(failingUrl)` method
    - In `handleNavigationError`: branch on `fallbackMode`
    - ALERT mode: load dark blank page (#12141c background) via `loadDataWithBaseURL` + show standardized native dialog
    - HTML mode: load offline HTML page (custom or default) via `loadDataWithBaseURL`
    - Ensure main-frame-only check remains, sub-resource errors ignored
    - _Requirements: 1.1, 1.3, 1.4, 3.1, 4.1_

  - [x] 4.3 Standardize Android native alert dialog
    - Title: "Connection Error"
    - Message: "Unable to load content. Please check your internet connection and try again." (no dynamic error codes)
    - Single "Retry" button → navigates to startUrl (or "about:blank" if null/empty)
    - Non-dismissable (setCancelable(false), no back-button dismiss)
    - Guard against activity finishing/destroyed
    - _Requirements: 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 6.1, 6.2, 6.3_

  - [x] 4.4 Implement Android HTML mode loading with custom HTML and retry script injection
    - If `customFallbackHtml` is non-null: inject retry script, load into WebView via `loadDataWithBaseURL`
    - If `customFallbackHtml` is null: load default HTML constant via `loadDataWithBaseURL`
    - Retry script injection logic: find last case-insensitive `</body>`, insert script before it; if not found, append at end
    - _Requirements: 2.8, 2.9, 2.10, 4.1, 5.1, 5.2_

  - [x] 4.5 Implement Android `app://retry` URL interception via shouldOverrideUrlLoading
    - Override `shouldOverrideUrlLoading(WebView, WebResourceRequest)`
    - Check if URL scheme is "app" and host is "retry"
    - If matched: cancel navigation (return true), navigate to startUrl (or "about:blank")
    - If not matched: delegate to super
    - _Requirements: 5.3, 5.5, 5.6_

  - [x] 4.6 Wire Android `triggerErrorFallback` JS API to mode-aware handler
    - Add `execute()` method override handling "triggerErrorFallback" action
    - Call `handleNavigationError(null)` to trigger the configured fallback
    - Return success callback
    - _Requirements: 7.1, 7.2_

- [x] 5. Checkpoint - Verify Android implementation
  - Ensure all tests pass, ask the user if questions arise.

- [x] 6. Implement iOS native layer
  - [x] 6.1 Refactor NativeFallback.m to read preferences and store mode/customHtml state
    - In `pluginInitialize`, read `nativefallbackmode` from `self.commandDelegate.settings` (Cordova lowercases keys)
    - Normalize: trim, lowercase, validate — store as `fallbackMode` property
    - Read `nativefallbackhtml` from `self.commandDelegate.settings`
    - Store as `customFallbackHtml` (nil if empty/whitespace-only)
    - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.7, 2.8, 2.10_

  - [x] 6.2 Implement mode-aware error handling in iOS didFailProvisionalNavigation
    - Refactor `didFailProvisionalNavigation` to call a `handleNavigationError` method
    - In `handleNavigationError`: branch on `fallbackMode`
    - ALERT mode: load dark blank page (#12141c background) via `loadHTMLString` + show native alert
    - HTML mode: load offline HTML page (custom or default) via `loadHTMLString`
    - _Requirements: 1.2, 1.4, 3.1, 4.1_

  - [x] 6.3 Standardize iOS native alert controller
    - Title: "Connection Error"
    - Message: "Unable to load content. Please check your internet connection and try again." (no dynamic error codes)
    - Single "Retry" action → navigates to startUrl (or "about:blank" if nil/empty)
    - Non-dismissable (no cancel action, no tap-outside dismiss)
    - Guard against nil root view controller; dismiss existing presented VC if needed
    - _Requirements: 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 6.1, 6.2, 6.3_

  - [x] 6.4 Implement iOS HTML mode loading with custom HTML and retry script injection
    - If `customFallbackHtml` is non-nil: inject retry script, load into WebView via `loadHTMLString:baseURL:nil`
    - If `customFallbackHtml` is nil: load default HTML constant via `loadHTMLString:baseURL:nil`
    - Retry script injection: find last case-insensitive `</body>`, insert script before it; if not found, append at end
    - _Requirements: 2.8, 2.9, 2.10, 4.1, 5.1, 5.2_

  - [x] 6.5 Implement iOS `app://retry` URL interception via decidePolicyForNavigationAction
    - Implement `webView:decidePolicyForNavigationAction:decisionHandler:` in the WKNavigationDelegate
    - Check if URL scheme is "app" and host is "retry"
    - If matched: call `navigateToStartUrl`, call decisionHandler with WKNavigationActionPolicyCancel
    - If not matched: call decisionHandler with WKNavigationActionPolicyAllow
    - _Requirements: 5.4, 5.5, 5.6_

  - [x] 6.6 Wire iOS `triggerErrorFallback` JS API to mode-aware handler
    - Add command handling for "triggerErrorFallback" action in the CDVPlugin
    - Call `handleNavigationError` to trigger the configured fallback
    - Return success plugin result
    - _Requirements: 7.1, 7.2_

- [x] 7. Checkpoint - Verify iOS implementation
  - Ensure all tests pass, ask the user if questions arise.

- [x] 8. Integration wiring and final verification
  - [x] 8.1 Update example config.xml to demonstrate both modes and custom HTML preference
    - Add NativeFallbackMode preference (commented examples for both "alert" and "html")
    - Add NativeFallbackHtml preference example (XML-encoded HTML snippet)
    - _Requirements: 2.6, 2.11_

  - [ ]* 8.2 Write integration tests verifying end-to-end behavior
    - Test that `triggerErrorFallback` invokes the correct fallback mode
    - Test that retry navigates to Start_URL from config.xml
    - Test that sub-resource errors are ignored (Android isForMainFrame check)
    - _Requirements: 1.1, 1.2, 1.3, 5.3, 5.4, 7.1, 7.2_

- [x] 9. Final checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional and can be skipped for faster MVP
- Each task references specific requirements for traceability
- Checkpoints ensure incremental validation
- Property tests validate universal correctness properties from the design document
- Unit tests validate specific examples and edge cases
- The shared JavaScript utility module (task 1.2) extracts pure logic that can be tested independently; both platforms replicate this logic natively but the JS module serves as the reference implementation and is used for testing
- The default HTML page constant (task 1.3) is defined once and embedded as a string constant in both platform implementations
- Android and iOS implementations mirror each other to satisfy cross-platform consistency (Requirement 6)

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1", "1.2"] },
    { "id": 1, "tasks": ["1.3", "2.1"] },
    { "id": 2, "tasks": ["2.2", "2.3", "2.4", "2.5", "2.6", "2.7"] },
    { "id": 3, "tasks": ["4.1", "6.1"] },
    { "id": 4, "tasks": ["4.2", "4.3", "6.2", "6.3"] },
    { "id": 5, "tasks": ["4.4", "4.5", "6.4", "6.5"] },
    { "id": 6, "tasks": ["4.6", "6.6"] },
    { "id": 7, "tasks": ["8.1", "8.2"] }
  ]
}
```
