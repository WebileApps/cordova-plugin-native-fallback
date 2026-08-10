# Design Document: Tenant-Based Error Page

## Overview

This design extends the `cordova-plugin-native-fallback` plugin to support dynamic, tenant-specific HTML error pages. The current plugin intercepts WebView navigation errors and shows either a native alert or a hardcoded HTML error page. This enhancement introduces a `setErrorPageHtml()` JavaScript API that allows IRIS to push tenant-branded HTML content at runtime, which the plugin stores in memory and renders when navigation errors occur in "html" mode.

The design preserves full backward compatibility — the default behavior remains unchanged (native alert mode), and existing deployments require no code changes. The new behavior is opt-in via the `NativeFallbackMode` config.xml preference and the `setErrorPageHtml()` API.

### Key Design Decisions

1. **In-memory storage over file persistence**: Tenant HTML is held in a native String/NSString field for the app session. This avoids file system permissions complexity and ensures stale content doesn't survive across sessions.
2. **Injected retry script**: The plugin appends a `<script>` block to tenant HTML that defines both a `retry()` function (navigating to `app://retry`) and a `window.NativeFallbackRetry()` function. This keeps the tenant HTML simple while ensuring retry works consistently.
3. **URL interception for retry**: Both platforms intercept `app://retry` at the WebView client level, cancel the navigation, and load the start URL. This is more reliable than JavaScript-to-native bridge calls for retry since the WebView may be in an error state.
4. **Default to alert mode**: When the preference is missing or invalid, the plugin falls back to the alert mode to maintain backward compatibility.

## Architecture

```mermaid
flowchart TD
    subgraph "JavaScript Layer"
        A[IRIS App Code] -->|setErrorPageHtml| B[native-fallback.js]
        B -->|cordova.exec| C[Cordova Bridge]
    end

    subgraph "Native Layer (Android / iOS)"
        C --> D[NativeFallback Plugin]
        D --> E{Read NativeFallbackMode}
        E -->|"html"| F[HTML Mode Handler]
        E -->|"alert" / default| G[Alert Mode Handler]
        
        F --> H{Tenant HTML stored?}
        H -->|Yes| I[Render Tenant HTML + Retry Script]
        H -->|No| J[Render Default HTML Error Page]
        
        G --> K[Show Native Alert Dialog]
        
        I --> L[WebView displays tenant page]
        J --> L
        K --> M[Native Alert with Retry button]
    end

    subgraph "Retry Flow"
        L -->|"app://retry" navigation| N[URL Interceptor]
        N --> O[Load Start URL from config.xml]
        M -->|Retry tapped| O
    end
```

### Component Interaction Sequence

```mermaid
sequenceDiagram
    participant IRIS as IRIS App
    participant JS as native-fallback.js
    participant Bridge as Cordova Bridge
    participant Plugin as NativeFallback (Native)
    participant WV as WebView

    Note over IRIS,WV: Initialization
    Plugin->>Plugin: Read NativeFallbackMode from config.xml
    Plugin->>Plugin: Parse start URL from config.xml
    Plugin->>WV: Attach WebViewClient / NavigationDelegate

    Note over IRIS,WV: Tenant HTML Setup
    IRIS->>JS: setErrorPageHtml(htmlString)
    JS->>Bridge: cordova.exec("setErrorPageHtml", [htmlString])
    Bridge->>Plugin: execute("setErrorPageHtml", args)
    Plugin->>Plugin: Store htmlString in memory
    Plugin-->>IRIS: success callback

    Note over IRIS,WV: Navigation Error (HTML mode)
    WV->>Plugin: onReceivedError / didFailProvisionalNavigation
    Plugin->>Plugin: Check mode == "html" && tenant HTML exists
    Plugin->>WV: loadHTMLString(tenantHtml + retryScript)

    Note over IRIS,WV: Retry
    WV->>Plugin: shouldOverrideUrlLoading("app://retry")
    Plugin->>Plugin: Cancel navigation
    Plugin->>WV: loadUrl(startUrl)
```

## Components and Interfaces

### 1. JavaScript Interface (`www/native-fallback.js`)

```javascript
module.exports = {
  /**
   * Triggers the error fallback manually (existing method).
   */
  triggerErrorFallback: function (success, error) {
    cordova.exec(success, error, "NativeFallback", "triggerErrorFallback", []);
  },

  /**
   * Sets the tenant-specific HTML content to display on navigation errors.
   * @param {string} html - HTML string (1 char to 512KB). Empty string clears stored HTML.
   * @param {Function} success - Called on successful storage.
   * @param {Function} error - Called with error message on invalid input.
   */
  setErrorPageHtml: function (html, success, error) {
    cordova.exec(success, error, "NativeFallback", "setErrorPageHtml", [html]);
  }
};
```

### 2. Android Native (`NativeFallback.java`)

**New fields:**
- `private String tenantErrorHtml = null;` — stores the tenant HTML content in memory
- `private static final int MAX_HTML_SIZE = 524288;` — 512 KB limit

**New method: `execute()`**
Handles the `setErrorPageHtml` action through the Cordova plugin action dispatch:
- Validates the parameter is a non-null string
- If empty string: clears `tenantErrorHtml`, returns success
- If string length > `MAX_HTML_SIZE`: returns error callback
- Otherwise: stores the string in `tenantErrorHtml`, returns success

**Modified method: `showErrorPage()`**
- If `tenantErrorHtml != null` and non-empty: renders tenant HTML with appended retry script
- Otherwise: renders the existing default error HTML (current behavior)

**Retry script injection:**
```javascript
<script>
function retry() { window.location.href = 'app://retry'; }
window.NativeFallbackRetry = function() { window.location.href = 'app://retry'; };
</script>
```

### 3. iOS Native (`NativeFallback.m`)

**New property:**
- `@property (nonatomic, strong) NSString *tenantErrorHtml;` — stores tenant HTML

**New method: `setErrorPageHtml:`**
Command delegate method that handles the `setErrorPageHtml` action:
- Validates the parameter is an NSString
- If empty: clears `tenantErrorHtml`, returns `CDVCommandStatus_OK`
- If length > 524288: returns `CDVCommandStatus_ERROR` with size message
- Otherwise: stores string, returns `CDVCommandStatus_OK`

**Modified method: `showErrorPage:`**
- If `tenantErrorHtml` is non-nil and non-empty: loads tenant HTML + retry script
- Otherwise: loads the existing default error HTML

### 4. Configuration (`config.xml` preference)

```xml
<preference name="NativeFallbackMode" value="html" />
```

Values: `"alert"` (default), `"html"` (enables tenant HTML error pages).

### 5. Plugin Declaration (`plugin.xml`)

No structural changes to plugin.xml needed. The `setErrorPageHtml` action is dispatched through the existing Cordova plugin mechanism (`cordova.exec` → `execute()` on Android / command delegate on iOS).

## Data Models

### Tenant HTML Storage

| Field | Type | Platform | Lifecycle |
|-------|------|----------|-----------|
| `tenantErrorHtml` | `String` (Java) / `NSString*` (ObjC) | Both | App process session |
| `fallbackMode` | `String` / `NSString*` | Both | App process session (read once at init) |
| `startUrl` | `String` / `NSString*` | Both | App process session (read once at init) |

### setErrorPageHtml Parameter Validation

| Input | Behavior |
|-------|----------|
| Valid string (1 char – 512 KB) | Store in memory, success callback |
| Empty string `""` | Clear stored HTML, success callback |
| `null` / `undefined` | Error callback: "Parameter is required and must be a string" |
| Non-string type | Error callback: "Expected parameter of type string" |
| String > 512 KB | Error callback: "HTML content exceeds maximum size of 512 KB" |

### Retry Script (Injected into Tenant HTML)

The following script block is appended before the closing `</body>` tag (or at the end if no `</body>` found):

```html
<script>
function retry() { window.location.href = 'app://retry'; }
window.NativeFallbackRetry = function() { window.location.href = 'app://retry'; };
</script>
```

### Mode Resolution Logic

```
Input preference value → lowercase → match?
  "html" → HTML mode
  "alert" → Alert mode
  "" / whitespace → Alert mode (default)
  null / missing → Alert mode (default)
  anything else → Alert mode (default)
```

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system — essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: Mode Resolution

*For any* string value used as the NativeFallbackMode preference, the mode resolution function SHALL return "html" if and only if the input is a case-insensitive match for "html"; for all other inputs (including null, empty, whitespace-only, or any other string), it SHALL return "alert".

**Validates: Requirements 1.2, 1.3, 1.4, 1.5**

### Property 2: Valid HTML Storage Round-Trip

*For any* string with a length between 1 and 524,288 characters (512 KB), calling `setErrorPageHtml` with that string and then reading the stored tenant HTML SHALL return the exact same string without truncation or modification.

**Validates: Requirements 2.2, 2.7**

### Property 3: Non-String Parameter Rejection

*For any* value that is not of type string (including numbers, booleans, arrays, objects, null, and undefined), calling `setErrorPageHtml` with that value SHALL invoke the error callback and SHALL NOT modify the currently stored tenant HTML.

**Validates: Requirements 2.5, 2.6**

### Property 4: Oversized HTML Rejection

*For any* string with a length exceeding 524,288 characters (512 KB), calling `setErrorPageHtml` SHALL invoke the error callback with a size-limit error message and SHALL NOT modify the currently stored tenant HTML.

**Validates: Requirements 5.6**

### Property 5: Tenant HTML Rendering with Retry Script Injection

*For any* non-empty HTML string stored via `setErrorPageHtml`, when an error page is rendered in "html" mode, the output loaded into the WebView SHALL contain the original tenant HTML content AND a `<script>` block defining both a `retry()` function and a `window.NativeFallbackRetry()` function that navigate to "app://retry".

**Validates: Requirements 3.1, 3.3, 4.4**

### Property 6: Retry URL Interception Specificity

*For any* URL string, the plugin's URL interception logic SHALL return true (intercept and cancel) if and only if the URL is exactly equal to "app://retry"; for all other URLs, it SHALL return false (allow normal navigation).

**Validates: Requirements 4.1**

## Error Handling

### Parameter Validation Errors

| Scenario | Platform Behavior | Error Message |
|----------|------------------|---------------|
| `setErrorPageHtml(null)` | Error callback | "Parameter is required and must be a string" |
| `setErrorPageHtml(undefined)` | Error callback | "Parameter is required and must be a string" |
| `setErrorPageHtml(123)` | Error callback | "Expected parameter of type string" |
| `setErrorPageHtml(longString)` (> 512 KB) | Error callback | "HTML content exceeds maximum size of 512 KB" |

### Navigation Error Handling

| Scenario | Behavior |
|----------|----------|
| Navigation error + html mode + tenant HTML stored | Render tenant HTML with retry script |
| Navigation error + html mode + no tenant HTML | Render default built-in error page |
| Navigation error + alert mode | Show native alert dialog |
| Retry triggered + start URL available | Navigate to start URL |
| Retry triggered + start URL unavailable | Navigate to "about:blank" |
| Retry triggered while previous retry loading | Cancel in-progress, start new navigation |

### Platform-Specific Error Handling

**Android:**
- `onReceivedError` is only handled for `isForMainFrame() == true` to avoid reacting to sub-resource errors
- WebView client errors are caught and dispatched to appropriate handler based on mode

**iOS:**
- `didFailProvisionalNavigation` handles initial load failures (the most common network error case)
- The original navigation delegate is preserved and forwarded to for non-error delegate methods

## Testing Strategy

### Unit Tests (Example-Based)

Unit tests cover specific scenarios, edge cases, and integration points:

1. **Mode initialization**: Verify plugin reads preference at init
2. **Empty string clears storage**: Call with `""`, verify tenant HTML is cleared
3. **Default page fallback**: HTML mode with no stored content shows default page
4. **Start URL fallback**: Retry with no start URL navigates to "about:blank"
5. **NativeFallbackRetry function**: Verify injected script includes `window.NativeFallbackRetry`
6. **Alert mode behavior**: Verify alert shows title "Connection Error" and "Retry" button

### Property-Based Tests

Property-based tests verify universal properties across generated inputs. The testing library should be **fast-check** (JavaScript) for the JS interface layer, with platform-specific unit tests for native code.

Each property test:
- Runs minimum **100 iterations**
- References its design document property in a tag comment
- Generates random inputs appropriate to the property

| Property | Generator Strategy |
|----------|-------------------|
| Property 1: Mode Resolution | Random strings including case variants of "html"/"alert", empty, whitespace, Unicode |
| Property 2: Valid HTML Storage Round-Trip | Random strings of length 1–524,288 with HTML-like content |
| Property 3: Non-String Rejection | Random non-string values: integers, floats, booleans, arrays, objects, null, undefined |
| Property 4: Oversized HTML Rejection | Random strings of length 524,289+ (capped at reasonable test size) |
| Property 5: Tenant HTML + Retry Script | Random HTML strings, verify output contains original + script block |
| Property 6: Retry URL Interception | Random URL strings including "app://retry", "app://retry/", "APP://RETRY", other schemes |

### Integration Tests

Integration tests verify cross-platform behavior and WebView interactions:

1. Full error flow on Android (error → mode check → render)
2. Full error flow on iOS (error → mode check → render)
3. Retry flow via `app://retry` URL interception on both platforms
4. `setErrorPageHtml` round-trip through Cordova bridge on both platforms
5. Tenant HTML persistence across WebView navigations within same session

### Test Configuration

```
Property-based test tag format:
// Feature: tenant-based-error-page, Property {N}: {property title}
```

