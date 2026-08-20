# Requirements Document

## Introduction

This feature enhances the cordova-plugin-native-fallback plugin to provide configurable offline fallback behavior. Currently, both platforms show a basic native alert with inconsistent titles, dynamic error messages, and white backgrounds. The target state adds a `NativeFallbackMode` config.xml preference that lets developers choose between a standardized native alert (default) or a styled static HTML error page. Both modes use a dark background (#12141c), consistent cross-platform text, and reliable retry navigation. The HTML mode introduces an `app://retry` URL interception mechanism and exposes global JavaScript retry functions. A `NativeFallbackHtml` config.xml preference allows developers to inject custom error page HTML with automatic retry script injection, replacing the default styled page.

## Glossary

- **Plugin**: The cordova-plugin-native-fallback Cordova plugin that intercepts WebView navigation errors and displays fallback UI to the user
- **WebView**: The native browser component (Android WebView or iOS WKWebView) used by Cordova to render web content
- **NativeFallbackMode**: A config.xml preference that determines which offline fallback strategy the Plugin uses; valid values are "alert" (default) or "html"
- **NativeFallbackHtml**: A config.xml preference that contains custom HTML content to be used as the offline error page when mode is "html"; overrides the default Offline_HTML_Page
- **Offline_Alert**: A native platform dialog (Android AlertDialog or iOS UIAlertController) displayed when a navigation error occurs and the mode is "alert"
- **Offline_HTML_Page**: A static HTML page rendered in the WebView when a navigation error occurs and the mode is "html"
- **Navigation_Error**: A failure event triggered when the WebView cannot load main-frame content, typically caused by lack of internet connectivity
- **Start_URL**: The application entry point URL derived from the `<content>` element in config.xml
- **Retry_Action**: The user-initiated action to reload the Start_URL after a Navigation_Error
- **Retry_Script**: A JavaScript block defining the global `retry()` and `NativeFallbackRetry()` functions that navigate to "app://retry"

## Requirements

### Requirement 1: Offline Detection via Navigation Error Interception

**User Story:** As a developer, I want the plugin to detect when the app cannot load content due to no internet, so that a meaningful fallback is shown instead of a blank or broken page.

#### Acceptance Criteria

1. WHEN a main-frame Navigation_Error occurs in the WebView on Android, THE Plugin SHALL intercept the error using the WebViewClient onReceivedError callback (for API level 23+ via WebResourceRequest, and the deprecated overload for lower API levels) and invoke the fallback handler with the failing URL
2. WHEN a main-frame Navigation_Error occurs in the WebView on iOS, THE Plugin SHALL intercept the error using the WKNavigationDelegate didFailProvisionalNavigation callback and invoke the fallback handler with the error object
3. WHEN a sub-resource loading error occurs (non-main-frame request on Android as determined by WebResourceRequest.isForMainFrame returning false), THE Plugin SHALL not trigger any fallback behavior
4. WHEN a Navigation_Error is intercepted, THE Plugin SHALL invoke the configured fallback mode (Offline_Alert or Offline_HTML_Page) on the main/UI thread

### Requirement 2: Fallback Mode Configuration

**User Story:** As a developer, I want to configure the offline fallback behavior via config.xml, so that I can choose between a native alert and a static HTML page without code changes.

#### Acceptance Criteria

1. THE Plugin SHALL read the NativeFallbackMode preference from config.xml during plugin initialization (pluginInitialize on iOS, initialize on Android) and store the resolved mode for the app session
2. WHEN the NativeFallbackMode preference value equals "alert" (case-insensitive, after trimming leading and trailing whitespace), THE Plugin SHALL use the Offline_Alert mode
3. WHEN the NativeFallbackMode preference value equals "html" (case-insensitive, after trimming leading and trailing whitespace), THE Plugin SHALL use the Offline_HTML_Page mode
4. IF the NativeFallbackMode preference is absent from config.xml, THEN THE Plugin SHALL default to Offline_Alert mode
5. IF the NativeFallbackMode preference contains a value that does not match "alert" or "html" (case-insensitive, after trimming), THEN THE Plugin SHALL default to Offline_Alert mode
6. THE plugin.xml SHALL declare the NativeFallbackMode preference so that it is available to both platforms via the standard Cordova preferences API
7. THE Plugin SHALL read the NativeFallbackHtml preference from config.xml during plugin initialization and store the value as the custom HTML content for the session
8. WHILE the NativeFallbackMode is "html" AND the NativeFallbackHtml preference is set to a non-empty, non-whitespace-only string, THE Plugin SHALL render the NativeFallbackHtml content instead of the default Offline_HTML_Page
9. WHEN the Plugin renders NativeFallbackHtml content, THE Plugin SHALL append the Retry_Script to the HTML before loading it into the WebView
10. IF the NativeFallbackHtml preference is absent, empty, or consists only of whitespace, THEN THE Plugin SHALL fall back to the default Offline_HTML_Page
11. THE plugin.xml SHALL declare the NativeFallbackHtml preference so that it is available to both platforms via the standard Cordova preferences API

### Requirement 3: Native Alert Display

**User Story:** As a user, I want to see a clear alert when I have no internet, so that I understand why the app content is not loading and can retry.

#### Acceptance Criteria

1. WHILE the NativeFallbackMode is "alert", WHEN a Navigation_Error is intercepted, THE Plugin SHALL load a blank page with background color #12141c into the WebView using loadDataWithBaseURL (Android) or loadHTMLString (iOS) before displaying the alert dialog
2. WHILE the NativeFallbackMode is "alert", WHEN a Navigation_Error is intercepted, THE Plugin SHALL display a native platform alert dialog with the title "Connection Error"
3. THE Offline_Alert SHALL display the fixed message "Unable to load content. Please check your internet connection and try again." without including any dynamic error codes or error descriptions
4. THE Offline_Alert SHALL include exactly one action button labeled "Retry" and SHALL NOT be dismissable by tapping outside the dialog, pressing the hardware back button (Android), or any gesture other than the Retry button
5. WHEN the user taps the "Retry" button on the Offline_Alert, THE Plugin SHALL dismiss the dialog and navigate the WebView to the Start_URL
6. IF the Start_URL is null or empty at the time of retry, THEN THE Plugin SHALL navigate the WebView to "about:blank"
7. IF the retry navigation results in another Navigation_Error, THEN THE Plugin SHALL display the Offline_Alert again following the same behavior

### Requirement 4: Static HTML Error Page Display

**User Story:** As a user, I want to see a styled offline page when my organization has configured HTML mode, so that the error experience is informative and visually consistent with the app.

#### Acceptance Criteria

1. WHILE the NativeFallbackMode is "html", WHEN a Navigation_Error is intercepted, THE Plugin SHALL render the Offline_HTML_Page within the WebView using loadDataWithBaseURL (Android) or loadHTMLString (iOS) to replace the failed content
2. THE Offline_HTML_Page SHALL use background color #12141c on the body element and set the page font-family to -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif
3. THE Offline_HTML_Page SHALL display a CSS-rendered disconnected Wi-Fi icon consisting of three arc elements, a center dot, and a diagonal slash line, all colored #ff5252, within a circular container with background rgba(255, 82, 82, 0.12)
4. THE Offline_HTML_Page SHALL display the uppercase label "You're offline" with font-size 12px, letter-spacing 2px, color #ff8a8a, background rgba(255, 82, 82, 0.12), and a 1px solid border of rgba(255, 82, 82, 0.3)
5. THE Offline_HTML_Page SHALL display the heading "Unable to load content" as an h1 element with font-size 22px, font-weight 700, and color #ffffff
6. THE Offline_HTML_Page SHALL display the paragraph "It looks like you don't have an internet connection right now. Please check your Wi-Fi or mobile data and try again." with font-size 14.5px, line-height 1.7, and color #a4a8b5
7. THE Offline_HTML_Page SHALL include a "Retry" button styled with max-width 320px, width 100%, padding 16px 32px, border-radius 30px, font-size 16px, font-weight 700, color #ffffff, and a linear-gradient background from #2b5fd9 to #1aa39a
8. THE Offline_HTML_Page SHALL set the viewport meta tag to "width=device-width, initial-scale=1, user-scalable=no"
9. THE Offline_HTML_Page "Retry" button SHALL call the global `retry()` JavaScript function when clicked

### Requirement 5: Retry Mechanism via URL Interception

**User Story:** As a user, I want to retry loading the app from the offline error page, so that I can recover once my internet connection is restored.

#### Acceptance Criteria

1. THE Plugin SHALL define a global JavaScript function `retry()` in the Offline_HTML_Page that sets `window.location.href` to "app://retry"
2. THE Plugin SHALL define a global JavaScript function `NativeFallbackRetry()` on the `window` object in the Offline_HTML_Page that sets `window.location.href` to "app://retry"
3. WHEN the WebView navigates to the URL "app://retry" on Android, THE Plugin SHALL intercept it via shouldOverrideUrlLoading, cancel the navigation (return true), and load the Start_URL into the WebView
4. WHEN the WebView navigates to the URL "app://retry" on iOS, THE Plugin SHALL intercept it via decidePolicyForNavigationAction (or equivalent WKNavigationDelegate method), cancel the navigation, and load the Start_URL into the WebView
5. IF the Start_URL is null or empty at the time "app://retry" is intercepted, THEN THE Plugin SHALL navigate the WebView to "about:blank"
6. IF loading the Start_URL after a retry results in another Navigation_Error, THEN THE Plugin SHALL display the Offline_HTML_Page again

### Requirement 6: Cross-Platform Consistency

**User Story:** As a developer, I want the offline fallback behavior to be consistent on both Android and iOS, so that I can rely on a single config.xml preference for both platforms.

#### Acceptance Criteria

1. THE Plugin SHALL use the title "Connection Error" for the native alert dialog on both Android and iOS
2. THE Plugin SHALL use the message "Unable to load content. Please check your internet connection and try again." for the native alert dialog on both Android and iOS
3. THE Plugin SHALL use the button label "Retry" for the native alert dialog on both Android and iOS
4. WHEN the NativeFallbackMode is "html", THE Plugin SHALL produce identical HTML content (structure, CSS, text, and JavaScript) on both Android and iOS
5. THE Plugin SHALL use the same dark background color #12141c for the blank page (alert mode) and the Offline_HTML_Page body on both platforms
6. THE Plugin SHALL initialize automatically on app launch via `onload=true` in plugin.xml on both Android and iOS, requiring no explicit JavaScript initialization call from the host app

### Requirement 7: Plugin JavaScript API

**User Story:** As a developer, I want a JavaScript API to programmatically trigger the fallback, so that I can test or invoke the offline behavior from my app logic.

#### Acceptance Criteria

1. THE Plugin SHALL expose a `triggerErrorFallback` method on the JavaScript interface (`cordova.plugins.nativeFallback.triggerErrorFallback`) that programmatically invokes the configured fallback behavior (alert or html) as if a Navigation_Error had occurred
2. WHEN `triggerErrorFallback` is called, THE Plugin SHALL display the fallback UI corresponding to the current NativeFallbackMode setting
