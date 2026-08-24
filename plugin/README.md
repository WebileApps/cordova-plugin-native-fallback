# Cordova Native Fallback Plugin

A Cordova plugin that provides a native UI fallback when your application fails to load its web content due to a network error.

This plugin automatically detects when the Cordova WebView cannot reach a remote URL and displays either a native alert dialog or a custom HTML page, prompting the user to retry the connection. This prevents users from seeing a blank or broken page.

## Supported Platforms

*   Android
*   iOS

## Installation

```bash
cordova plugin add cordova-plugin-native-fallback
```

## How It Works

The plugin hooks into the native WebView's error handling on both Android and iOS:

1. It listens for main-frame navigation errors (e.g., device offline, server unreachable).
2. When an error is detected, it suppresses the browser's default error page.
3. It shows a fallback UI based on the configured mode (see Configuration below).
4. When the user taps "Retry", the plugin reloads the app's start URL from `config.xml`.

## Configuration

Add these preferences to your `config.xml`:

```xml
<!-- Fallback mode: "alert" (default) or "html" -->
<preference name="NativeFallbackMode" value="alert" />

<!-- Optional: custom HTML to display in "html" mode -->
<preference name="NativeFallbackHtml" value="<html>...</html>" />
```

### NativeFallbackMode

| Value | Behavior |
|-------|----------|
| `alert` (default) | Shows a native OS alert dialog with a Retry button. The WebView background is set to a dark color to avoid flashing white. |
| `html` | Loads an offline HTML page into the WebView. Uses the built-in page unless `NativeFallbackHtml` is set. |

Mode resolution is case-insensitive and whitespace-trimmed. Any value other than `html` falls back to `alert`.

### NativeFallbackHtml

When `NativeFallbackMode` is `html`, you can supply your own HTML content via this preference. The plugin automatically injects a retry script that exposes `window.NativeFallbackRetry()`. Your HTML should call this function to trigger a retry:

```html
<button onclick="NativeFallbackRetry()">Try Again</button>
```

**Security note:** The `NativeFallbackHtml` content is loaded directly into the WebView via `loadDataWithBaseURL`. Since it is supplied through `config.xml` (which is bundled with the app at build time), it is treated as trusted application content. Do not populate this preference with user-supplied or remotely-fetched HTML at runtime.

### Retry Behavior

When retry is triggered (either via the native alert button or `NativeFallbackRetry()`):
- The plugin loads the app's start URL as defined in `config.xml`.
- If the start URL is empty or not configured, it navigates to `about:blank`.

## JavaScript API

### Manual Trigger

For scenarios where your application detects content loading failures through its own logic:

```javascript
cordova.plugins.nativeFallback.triggerErrorFallback(
  function() { console.log("Fallback triggered"); },
  function(err) { console.log("Error: " + err); }
);
```

### Runtime HTML Update

You can update the fallback HTML at runtime:

```javascript
cordova.plugins.nativeFallback.setErrorPageHtml(
  "<html><body><h1>Offline</h1><button onclick='NativeFallbackRetry()'>Retry</button></body></html>",
  function() { console.log("HTML updated"); },
  function(err) { console.log("Error: " + err); }
);
```

## Platform Notes

### Android

The plugin replaces the default `SystemWebViewClient` to intercept navigation errors and the `app://retry` custom scheme. It handles both the modern `onReceivedError(WebView, WebResourceRequest, WebResourceError)` (API 23+) and the deprecated `onReceivedError(WebView, int, String, String)` (pre-API 23) callbacks.

### iOS

The plugin sets itself as the `WKNavigationDelegate` on the WebView and forwards all unhandled delegate methods to Cordova's original navigation delegate. This preserves Cordova's internal page-load tracking and navigation behavior.

## License

Apache-2.0
