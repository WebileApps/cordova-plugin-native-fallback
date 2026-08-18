# Design Document: Offline Fallback Alert

## Overview

This design describes the transformation of the cordova-plugin-native-fallback plugin from its current basic alert-only behavior into a configurable offline fallback system. The plugin currently intercepts WebView navigation errors and shows a native alert with inconsistent titles/messages between Android and iOS, white backgrounds, and dynamic error text. The target state introduces:

1. A `NativeFallbackMode` config.xml preference ("alert" or "html")
2. Standardized native alert with consistent text across platforms and dark background
3. A styled static HTML error page mode with CSS-rendered Wi-Fi icon and retry button
4. An `app://retry` URL interception mechanism for HTML-mode retry
5. A `NativeFallbackHtml` config.xml preference for developer-provided custom error pages with automatic retry script injection

The design preserves the existing Cordova plugin architecture (CordovaPlugin on Android, CDVPlugin on iOS) and extends it with new capabilities while maintaining backward compatibility — the default behavior remains a native alert, now standardized.

### Design Decision: Preference-Based Custom HTML vs JavaScript API

The original design included a `setErrorPageHtml` JavaScript API for tenant customization. This was replaced with a `NativeFallbackHtml` config.xml preference for the following reasons:

- **Cordova app architecture**: The host app cannot reliably call JavaScript APIs before the plugin initializes and intercepts errors. If the app is offline on first launch, the JS bridge may never be ready.
- **Simplicity**: config.xml preferences are the standard Cordova mechanism for plugin configuration and require no JavaScript initialization.
- **Deterministic behavior**: The custom HTML is available immediately at plugin initialization, eliminating race conditions between JS API calls and error interception.
- **Size consideration**: While config.xml preferences are typically short strings, HTML content can be stored as a preference value. Developers with very large HTML pages should keep the content concise or use the default styled page.

## Architecture

```mermaid
flowchart TD
    subgraph Plugin Initialization
        A[Plugin loads via onload=true] --> B[Read NativeFallbackMode from config.xml]
        B --> B2[Read NativeFallbackHtml from config.xml]
        B2 --> C{Mode value?}
        C -->|"alert" or missing/invalid| D[Store mode = ALERT]
        C -->|"html"| E[Store mode = HTML]
    end

    subgraph Error Interception
        F[WebView Navigation Error] --> G{Main frame?}
        G -->|No| H[Ignore]
        G -->|Yes| I{Current mode?}
        I -->|ALERT| J[Load dark blank page + Show native alert]
        I -->|HTML| K{NativeFallbackHtml set?}
        K -->|Yes, non-empty| L[Inject retry script into custom HTML + Load]
        K -->|No / empty / whitespace| M[Load default Offline HTML page]
    end

    subgraph Retry Flow - Alert Mode
        J --> N[User taps Retry]
        N --> O[Navigate to Start_URL]
    end

    subgraph Retry Flow - HTML Mode
        M --> P[User taps Retry button]
        L --> P
        P --> Q["retry() sets location to app://retry"]
        Q --> R[Native URL interception]
        R --> O
    end

    subgraph JavaScript API
        U["triggerErrorFallback()"] --> I
    end
```

### Platform Architecture

Both platforms follow the same logical flow but use platform-specific APIs:

| Concern | Android | iOS |
|---------|---------|-----|
| Error interception | `SystemWebViewClient.onReceivedError` | `WKNavigationDelegate.didFailProvisionalNavigation` |
| Preference reading | `preferences.getString("NativeFallbackMode", "alert")` | `[self.commandDelegate.settings objectForKey:@"nativefallbackmode"]` |
| Custom HTML pref | `preferences.getString("NativeFallbackHtml", "")` | `[self.commandDelegate.settings objectForKey:@"nativefallbackhtml"]` |
| Blank page loading | `loadDataWithBaseURL("data:text/html,", html, ...)` | `loadHTMLString:baseURL:nil` |
| URL interception | `shouldOverrideUrlLoading` | `decidePolicyForNavigationAction` |
| Native alert | `AlertDialog.Builder` | `UIAlertController` |
| HTML page loading | `loadDataWithBaseURL` | `loadHTMLString` |
| JS API bridge | `CordovaPlugin.execute(action, args, callbackContext)` | `CDVPlugin` command handling |

**Note on iOS preference keys**: Cordova on iOS lowercases all preference keys when reading from `commandDelegate.settings`. The key `NativeFallbackHtml` in config.xml becomes `nativefallbackhtml` at runtime.

## Components and Interfaces

### 1. NativeFallback Plugin Class (Android & iOS)

The main plugin class is extended with:

**New State:**
- `fallbackMode` — enum/string storing "alert" or "html" (resolved at init)
- `customFallbackHtml` — nullable string storing HTML from `NativeFallbackHtml` preference (read at init)
- `startUrl` — existing, unchanged

**Initialization:**

```
initialize/pluginInitialize:
  - Read NativeFallbackMode preference
  - Normalize (trim, lowercase, validate)
  - Store resolved mode
  - Read NativeFallbackHtml preference
  - Store as customFallbackHtml (or null if empty/whitespace)
  - Register URL interception handler (for "app://retry")
```

**Core Methods:**

```
handleNavigationError(failingUrl):
  - Branch on fallbackMode
  - If ALERT: loadDarkBlankPage() then showNativeErrorDialog()
  - If HTML: loadOfflineHtmlPage()

loadDarkBlankPage():
  - Load minimal HTML with background #12141c

showNativeErrorDialog():
  - Title: "Connection Error"
  - Message: "Unable to load content. Please check your internet connection and try again."
  - Button: "Retry" → navigateToStartUrl()
  - Non-dismissable

loadOfflineHtmlPage():
  - If customFallbackHtml is non-null and non-blank: injectRetryScript(customFallbackHtml)
  - Else: use default HTML constant (already contains retry script inline)
  - Load into WebView

injectRetryScript(html):
  - Find </body> tag (case-insensitive) → insert <script> before it
  - If no </body> → append <script> at end
  - Return modified HTML

navigateToStartUrl():
  - If startUrl is null/empty → navigate to "about:blank"
  - Else → navigate to startUrl

handleRetryUrl():
  - Intercept "app://retry" navigation
  - Cancel navigation
  - Call navigateToStartUrl()
```

**JS API Commands:**
```
execute(action, args, callbackContext):
  - "triggerErrorFallback" → handleNavigationError(null)
```

### 2. URL Interception Layer

**Android:** Override `shouldOverrideUrlLoading` in the custom `SystemWebViewClient`:
```java
@Override
public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
    if ("app".equals(request.getUrl().getScheme()) && 
        "retry".equals(request.getUrl().getHost())) {
        navigateToStartUrl();
        return true;
    }
    return super.shouldOverrideUrlLoading(view, request);
}
```

**iOS:** Implement `decidePolicyForNavigationAction` in the `WKNavigationDelegate`:
```objc
- (void)webView:(WKWebView *)webView 
    decidePolicyForNavigationAction:(WKNavigationAction *)navigationAction 
    decisionHandler:(void (^)(WKNavigationActionPolicy))decisionHandler {
    NSURL *url = navigationAction.request.URL;
    if ([[url scheme] isEqualToString:@"app"] && [[url host] isEqualToString:@"retry"]) {
        [self navigateToStartUrl];
        decisionHandler(WKNavigationActionPolicyCancel);
        return;
    }
    decisionHandler(WKNavigationActionPolicyAllow);
}
```

### 3. JavaScript Interface (native-fallback.js)

Simplified module — only exposes `triggerErrorFallback`:

```javascript
module.exports = {
  triggerErrorFallback: function (success, error) {
    cordova.exec(success, error, "NativeFallback", "triggerErrorFallback", []);
  }
};
```

### 4. Plugin Configuration (plugin.xml)

Add preference declarations:
```xml
<preference name="NativeFallbackMode" default="alert" />
<preference name="NativeFallbackHtml" default="" />
```

### 5. Example config.xml Usage

```xml
<widget id="com.example.app" ...>
    <!-- Choose HTML mode -->
    <preference name="NativeFallbackMode" value="html" />
    
    <!-- Optional: provide custom HTML (retry script injected automatically) -->
    <preference name="NativeFallbackHtml" value="&lt;html&gt;&lt;body style='background:#000;color:#fff;text-align:center;padding-top:100px'&gt;&lt;h1&gt;Offline&lt;/h1&gt;&lt;p&gt;No connection available.&lt;/p&gt;&lt;button onclick='retry()'&gt;Try Again&lt;/button&gt;&lt;/body&gt;&lt;/html&gt;" />
</widget>
```

**Important**: HTML content in config.xml preference values must be XML-encoded (e.g., `<` as `&lt;`, `>` as `&gt;`, `"` as `&quot;`). Cordova automatically decodes these entities when reading preference values at runtime.

### 6. Default Offline HTML Page (Embedded Constant)

The default HTML page is stored as a string constant in both platform implementations. It contains:
- Viewport meta tag
- Inline CSS (dark theme, Wi-Fi icon, typography)
- CSS-rendered disconnected Wi-Fi icon (arcs + dot + slash)
- "You're offline" badge
- "Unable to load content" heading
- Descriptive paragraph
- Gradient retry button calling `retry()`
- Inline `<script>` defining `retry()` and `NativeFallbackRetry()`

### 7. Retry Script (Injected into Custom HTML)

```javascript
<script>
function retry() { window.location.href = "app://retry"; }
function NativeFallbackRetry() { window.location.href = "app://retry"; }
window.retry = retry;
window.NativeFallbackRetry = NativeFallbackRetry;
</script>
```

This script is automatically appended to custom HTML from the `NativeFallbackHtml` preference, ensuring the retry mechanism works regardless of the custom page content.

## Data Models

### Configuration State

| Field | Type | Source | Default | Description |
|-------|------|--------|---------|-------------|
| `fallbackMode` | Enum: ALERT, HTML | config.xml `NativeFallbackMode` | ALERT | Determines which fallback UI to show |
| `startUrl` | String (nullable) | config.xml `<content>` | null | URL to navigate to on retry |
| `customFallbackHtml` | String (nullable) | config.xml `NativeFallbackHtml` | null | Custom HTML for branded error page |

### Mode Resolution Logic

```
Input: raw preference string from config.xml
Output: ALERT or HTML

1. If input is null → return ALERT
2. Trim leading/trailing whitespace
3. Convert to lowercase
4. If equals "html" → return HTML
5. If equals "alert" → return ALERT
6. Otherwise → return ALERT (invalid value defaults to alert)
```

### Custom HTML Resolution Logic

```
Input: raw NativeFallbackHtml preference string from config.xml
Output: stored customFallbackHtml (String or null)

1. If input is null → store null
2. Trim leading/trailing whitespace
3. If trimmed string is empty → store null
4. Otherwise → store the original (untrimmed) string
```

### Retry Script Injection Logic

```
Input: customHtml (String, non-null, non-blank)
Output: modified HTML with retry script appended

1. Define retryScript = "<script>function retry(){...}...</script>"
2. Find last occurrence of "</body>" (case-insensitive) in customHtml
3. If found → insert retryScript immediately before "</body>"
4. If not found → append retryScript to end of customHtml
5. Return modified HTML
```

### URL Interception Model

| URL Pattern | Action |
|-------------|--------|
| `app://retry` | Cancel navigation, invoke `navigateToStartUrl()` |
| All other URLs | Allow normal navigation processing |


## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system — essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

### Property 1: Mode Resolution Correctness

*For any* input string (including null), the mode resolution function SHALL return HTML if and only if the input, after trimming whitespace and converting to lowercase, equals "html". For all other inputs (including null, empty string, "alert" variations, and arbitrary strings), it SHALL return ALERT.

**Validates: Requirements 2.2, 2.3, 2.4, 2.5**

### Property 2: Custom HTML Resolution

*For any* input string, the custom HTML resolution function SHALL return null if the input is null, empty, or consists only of whitespace characters. For any input string that contains at least one non-whitespace character, it SHALL return a non-null value preserving the original content.

**Validates: Requirements 2.8, 2.10**

### Property 3: Retry Script Injection Preserves Original Content

*For any* non-empty HTML string, after applying retry script injection, the resulting string SHALL contain the entirety of the original HTML content (no characters removed or altered from the original).

**Validates: Requirements 2.9**

### Property 4: Retry Script Injection Guarantees Function Availability

*For any* non-empty HTML string, after applying retry script injection, the resulting string SHALL contain both a `retry()` function definition and a `NativeFallbackRetry()` function definition that set `window.location.href` to "app://retry".

**Validates: Requirements 2.9, 5.1, 5.2**

### Property 5: Retry Script Injection Placement

*For any* HTML string containing a `</body>` tag, after applying retry script injection, the retry script SHALL appear before the `</body>` tag. For any HTML string without a `</body>` tag, the retry script SHALL appear at the end of the string.

**Validates: Requirements 2.9**

## Error Handling

### Navigation Error Handling

| Scenario | Behavior |
|----------|----------|
| Navigation error on main frame | Invoke configured fallback (alert or html mode) |
| Navigation error on sub-resource | Silently ignored, no fallback triggered |
| Navigation error after retry | Re-display the fallback (re-entrant safe) |

### Configuration Error Handling

| Scenario | Behavior |
|----------|----------|
| NativeFallbackMode missing | Default to ALERT mode |
| NativeFallbackMode invalid value | Default to ALERT mode |
| NativeFallbackHtml missing | Use default Offline_HTML_Page |
| NativeFallbackHtml empty/whitespace | Use default Offline_HTML_Page |
| NativeFallbackHtml contains no `</body>` | Retry script appended at end of string |

### Runtime Error Handling

| Scenario | Platform | Behavior |
|----------|----------|----------|
| Activity is finishing/destroyed (Android) | Android | Skip dialog display, log warning |
| Dialog show throws exception (Android) | Android | Catch exception, log error to stderr |
| WebView is null at retry time | Both | No-op, prevent NPE/crash |
| Start_URL is null/empty | Both | Navigate to "about:blank" |
| Root view controller is nil (iOS) | iOS | Skip alert presentation |
| Another alert already presented (iOS) | iOS | Dismiss existing, present new alert |

### Thread Safety

- All UI operations (dialog display, WebView loading) MUST execute on the main/UI thread
- Android: `cordova.getActivity().runOnUiThread()`
- iOS: `dispatch_async(dispatch_get_main_queue(), ...)`

## Testing Strategy

### Unit Tests

Unit tests cover specific examples and edge cases for the pure logic functions:

**Mode Resolution:**
- `null` → ALERT
- `""` → ALERT
- `"alert"` → ALERT
- `"html"` → HTML
- `"  HTML  "` → HTML (whitespace + case)
- `"ALERT"` → ALERT (uppercase)
- `"foo"` → ALERT (invalid)
- `"htmlx"` → ALERT (partial match)

**Custom HTML Resolution:**
- `null` → null
- `""` → null
- `"   "` → null (whitespace only)
- `"\t\n"` → null (whitespace only)
- `"<html>...</html>"` → stored as-is

**Retry Script Injection:**
- HTML with `</body>` → script inserted before it
- HTML without `</body>` → script appended at end
- HTML with uppercase `</BODY>` → script inserted before it (case-insensitive)

**Default HTML Page Content:**
- Contains background-color: #12141c
- Contains viewport meta tag
- Contains "You're offline" label
- Contains "Unable to load content" heading
- Contains retry() function definition
- Contains NativeFallbackRetry() function definition

**Alert Mode:**
- Title is "Connection Error"
- Message is the fixed string (no error codes)
- Single "Retry" button

### Property-Based Tests

Property-based tests use [fast-check](https://github.com/dubzzz/fast-check) (JavaScript) to verify universal properties across generated inputs. Each property test runs a minimum of 100 iterations.

**Test Configuration:**
- Library: fast-check
- Minimum iterations: 100 per property
- Tag format: `Feature: offline-fallback-alert, Property {N}: {description}`

**Property 1: Mode Resolution Correctness**
- Generator: arbitrary strings (including nulls, whitespace, mixed case, Unicode)
- Assertion: result is HTML ↔ trimmed lowercase input equals "html"; otherwise ALERT
- Tag: `Feature: offline-fallback-alert, Property 1: Mode resolution correctness`

**Property 2: Custom HTML Resolution**
- Generator: nullable strings including whitespace-only variants
- Assertion: result is null ↔ input is null/empty/whitespace-only; else non-null
- Tag: `Feature: offline-fallback-alert, Property 2: Custom HTML resolution`

**Property 3: Retry Script Injection Preserves Original Content**
- Generator: arbitrary non-empty strings (valid HTML, fragments, plain text)
- Assertion: result contains the original input as a substring
- Tag: `Feature: offline-fallback-alert, Property 3: Retry script injection preserves original content`

**Property 4: Retry Script Injection Guarantees Function Availability**
- Generator: arbitrary non-empty strings
- Assertion: result contains `function retry()` and `function NativeFallbackRetry()`
- Tag: `Feature: offline-fallback-alert, Property 4: Retry script injection guarantees function availability`

**Property 5: Retry Script Injection Placement**
- Generator: arbitrary strings, some containing `</body>` (any case), some without
- Assertion: if input contains `</body>`, script appears before last `</body>` in output; if not, script is at end
- Tag: `Feature: offline-fallback-alert, Property 5: Retry script injection placement`

### Integration Tests

Integration tests verify platform-specific wiring (not suitable for PBT):

- Android: `onReceivedError` callback triggers fallback for main-frame errors
- Android: `shouldOverrideUrlLoading` intercepts `app://retry`
- iOS: `didFailProvisionalNavigation` triggers fallback
- iOS: `decidePolicyForNavigationAction` intercepts `app://retry`
- Both: `triggerErrorFallback` JS API invokes the correct fallback mode
- Both: Retry navigates to Start_URL from config.xml
- Both: Sub-resource errors are ignored

### Test File Organization

```
plugin/
  test/
    unit/
      modeResolution.test.js
      customHtmlResolution.test.js
      retryScriptInjection.test.js
      defaultHtmlContent.test.js
    property/
      modeResolution.property.test.js
      customHtmlResolution.property.test.js
      retryScriptInjection.property.test.js
    integration/
      android.test.js
      ios.test.js
```
