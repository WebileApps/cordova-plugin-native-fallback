# Implementation Plan: Tenant-Based Error Page

## Overview

This plan implements the tenant-based error page feature for the `cordova-plugin-native-fallback` plugin. The implementation adds a `setErrorPageHtml()` JavaScript API, extends both Android and iOS native layers to store and render tenant-specific HTML, and injects a retry script for consistent retry behavior. Tasks are ordered so that the JS interface is built first, then native implementations, and finally tests to validate correctness properties.

## Tasks

- [x] 1. Add `setErrorPageHtml` to the JavaScript interface
  - [x] 1.1 Add `setErrorPageHtml` method to `plugin/www/native-fallback.js`
    - Add the `setErrorPageHtml(html, success, error)` function that calls `cordova.exec(success, error, "NativeFallback", "setErrorPageHtml", [html])`
    - Follow the same pattern as the existing `triggerErrorFallback` method
    - _Requirements: 2.1, 5.3_

- [x] 2. Implement Android native `setErrorPageHtml` support
  - [x] 2.1 Add `execute()` method and tenant HTML field to `NativeFallback.java`
    - Add `private String tenantErrorHtml = null;` field
    - Add `private static final int MAX_HTML_SIZE = 524288;` constant (512 KB)
    - Override `public boolean execute(String action, JSONArray args, CallbackContext callbackContext)`
    - Handle "setErrorPageHtml" action: validate parameter is non-null string, check size limit, store or clear
    - Return error callback with appropriate messages for null/non-string/oversized inputs
    - Add required imports: `org.apache.cordova.CallbackContext`, `org.json.JSONArray`, `org.json.JSONException`
    - _Requirements: 2.2, 2.3, 2.5, 2.6, 2.7, 5.6_

  - [x] 2.2 Modify `showErrorPage()` on Android to render tenant HTML with retry script
    - Check if `tenantErrorHtml` is non-null and non-empty
    - If tenant HTML exists: append retry script block (`retry()` and `window.NativeFallbackRetry()` functions) and load via `loadDataWithBaseURL`
    - If no tenant HTML: render the existing default error page (current behavior unchanged)
    - Retry script: `<script>function retry(){window.location.href='app://retry';}window.NativeFallbackRetry=function(){window.location.href='app://retry';};</script>`
    - _Requirements: 3.1, 3.2, 3.3, 4.4, 4.5_

- [x] 3. Implement iOS native `setErrorPageHtml:` support
  - [x] 3.1 Add `setErrorPageHtml:` command method and tenant HTML property to `NativeFallback.m`
    - Add `@property (nonatomic, strong) NSString *tenantErrorHtml;` to the interface
    - Implement `- (void)setErrorPageHtml:(CDVInvokedUrlCommand *)command`
    - Validate parameter: check it is an NSString, check for nil/NSNull
    - If empty string: clear `tenantErrorHtml`, return `CDVCommandStatus_OK`
    - If length > 524288: return `CDVCommandStatus_ERROR` with size limit message
    - Otherwise: store in `tenantErrorHtml`, return `CDVCommandStatus_OK`
    - _Requirements: 2.2, 2.3, 2.5, 2.6, 2.7, 5.6_

  - [x] 3.2 Modify `showErrorPage:` on iOS to render tenant HTML with retry script
    - Check if `self.tenantErrorHtml` is non-nil and has length > 0
    - If tenant HTML exists: append retry script block and load via `loadHTMLString:baseURL:`
    - If no tenant HTML: render the existing default error page (current behavior unchanged)
    - Use the same retry script as Android for consistency
    - _Requirements: 3.1, 3.2, 3.3, 4.4, 4.5, 5.4_

- [x] 4. Checkpoint - Verify core implementation
  - Ensure all tests pass, ask the user if questions arise.

- [x] 5. Set up testing infrastructure and write property-based tests
  - [x] 5.1 Set up fast-check testing infrastructure
    - Create `plugin/tests/` directory with a test file (e.g., `plugin/tests/setErrorPageHtml.property.test.js`)
    - Add test dependencies: `fast-check` and a test runner (e.g., `jest` or `vitest`)
    - Configure test script in `plugin/package.json`
    - Create helper functions that simulate the plugin's validation and rendering logic in JavaScript for testability
    - _Requirements: 2.1_

  - [ ]* 5.2 Write property test for mode resolution (Property 1)
    - **Property 1: Mode Resolution**
    - For any string, mode resolution returns "html" only for case-insensitive "html"; all other inputs return "alert"
    - Generator: random strings including case variants of "html"/"alert", empty, whitespace, Unicode
    - **Validates: Requirements 1.2, 1.3, 1.4, 1.5**

  - [ ]* 5.3 Write property test for valid HTML storage round-trip (Property 2)
    - **Property 2: Valid HTML Storage Round-Trip**
    - For any string of length 1–524,288, storing then reading returns the exact same string
    - Generator: random strings of valid length with HTML-like content
    - **Validates: Requirements 2.2, 2.7**

  - [ ]* 5.4 Write property test for non-string parameter rejection (Property 3)
    - **Property 3: Non-String Parameter Rejection**
    - For any non-string value (numbers, booleans, arrays, objects, null, undefined), setErrorPageHtml invokes error callback and does not modify stored HTML
    - Generator: `fc.anything()` filtered to non-string types, plus explicit null/undefined
    - **Validates: Requirements 2.5, 2.6**

  - [ ]* 5.5 Write property test for oversized HTML rejection (Property 4)
    - **Property 4: Oversized HTML Rejection**
    - For any string > 524,288 characters, setErrorPageHtml invokes error callback and does not modify stored HTML
    - Generator: strings of length 524,289+ (capped at reasonable test size)
    - **Validates: Requirements 5.6**

  - [ ]* 5.6 Write property test for tenant HTML rendering with retry script injection (Property 5)
    - **Property 5: Tenant HTML Rendering with Retry Script Injection**
    - For any non-empty HTML string stored, rendered output contains the original HTML and a script block with `retry()` and `window.NativeFallbackRetry()`
    - Generator: random non-empty HTML strings
    - **Validates: Requirements 3.1, 3.3, 4.4**

  - [ ]* 5.7 Write property test for retry URL interception specificity (Property 6)
    - **Property 6: Retry URL Interception Specificity**
    - For any URL string, interception returns true iff URL === "app://retry"; all others return false
    - Generator: random URL strings including "app://retry", "app://retry/", "APP://RETRY", other schemes
    - **Validates: Requirements 4.1**

- [x] 6. Final checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional and can be skipped for faster MVP
- Each task references specific requirements for traceability
- Checkpoints ensure incremental validation
- Property tests validate universal correctness properties from the design document using fast-check
- The JavaScript interface, Android native, and iOS native implementations can be developed in parallel
- No changes to `plugin.xml` are required since `setErrorPageHtml` is dispatched through the existing Cordova exec mechanism

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1", "5.1"] },
    { "id": 1, "tasks": ["2.1", "3.1"] },
    { "id": 2, "tasks": ["2.2", "3.2", "5.2", "5.3", "5.4", "5.5"] },
    { "id": 3, "tasks": ["5.6", "5.7"] }
  ]
}
```
