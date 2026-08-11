# Requirements Document

## Introduction

This feature enhances the cordova-plugin-native-fallback plugin to support tenant-based error page rendering. Currently, the plugin shows either a native alert dialog or a hardcoded HTML error page when a network error occurs. This enhancement allows the HTML error page content to be provided dynamically by IRIS (the backend server) on a per-tenant basis, making the error experience configurable and brandable for each tenant deployment.

## Glossary

- **Plugin**: The cordova-plugin-native-fallback Cordova plugin that intercepts WebView navigation errors and displays fallback UI
- **IRIS**: The backend server system that serves tenant-specific configuration and content to the mobile application
- **Tenant**: A distinct organizational entity whose branding and configuration are managed by IRIS
- **NativeFallbackMode**: A config.xml preference that determines which error display strategy the Plugin uses
- **Error_Page**: The UI displayed to the user when the WebView fails to load content due to a network error
- **HTML_Content**: The tenant-specific HTML string provided by IRIS to be rendered as the Error_Page
- **WebView**: The native browser component (Android WebView or iOS WKWebView) used by Cordova to render web content
- **Preference_Store**: The Cordova preferences system that stores key-value configuration from config.xml

## Requirements

### Requirement 1: Fallback Mode Configuration

**User Story:** As a developer, I want to configure the error fallback behavior via config.xml, so that I can choose between a native alert dialog and a tenant-specific HTML error page without code changes.

#### Acceptance Criteria

1. THE Plugin SHALL read the NativeFallbackMode preference from config.xml when the plugin is initialized on app launch
2. WHEN a WebView navigation error is intercepted and the NativeFallbackMode preference is set to "alert" (case-insensitive), THE Plugin SHALL display a native alert dialog as the Error_Page
3. WHEN a WebView navigation error is intercepted and the NativeFallbackMode preference is set to "html" (case-insensitive), THE Plugin SHALL display an HTML-rendered Error_Page within the WebView
4. WHEN the NativeFallbackMode preference is absent from config.xml, THE Plugin SHALL default to the "alert" mode
5. IF the NativeFallbackMode preference contains a value that is not "alert" or "html" (case-insensitive comparison), including an empty or whitespace-only string, THEN THE Plugin SHALL default to the "alert" mode
6. THE Plugin SHALL apply the configured fallback mode consistently across both Android and iOS platforms

### Requirement 2: Tenant HTML Content Storage

**User Story:** As a developer, I want the plugin to store tenant-specific HTML content received from IRIS, so that the correct branded error page can be displayed when a network error occurs.

#### Acceptance Criteria

1. THE Plugin SHALL provide a JavaScript interface method named `setErrorPageHtml` that accepts an HTML_Content string parameter and follows Cordova plugin calling conventions with success and error callbacks
2. WHEN the `setErrorPageHtml` method is called with an HTML_Content parameter that is of type string and has a length of 1 character or more, THE Plugin SHALL persist the HTML_Content in native memory for the duration of the current application process lifecycle and invoke the success callback with no arguments
3. WHEN the `setErrorPageHtml` method is called with an empty string, THE Plugin SHALL clear any previously stored HTML_Content from native memory and invoke the success callback with no arguments
4. THE Plugin SHALL retain the stored HTML_Content across WebView navigations within the same application process lifecycle, where the process lifecycle begins at app launch and ends when the operating system terminates the app process
5. IF the `setErrorPageHtml` method receives a null or undefined parameter, THEN THE Plugin SHALL invoke the error callback with an error message indicating that the HTML_Content parameter is required and must be a string
6. IF the `setErrorPageHtml` method receives a parameter that is not of type string, THEN THE Plugin SHALL invoke the error callback with an error message indicating the expected parameter type
7. THE Plugin SHALL accept HTML_Content strings up to 1 MB (1,048,576 characters) in length without truncation

### Requirement 3: Tenant HTML Error Page Display

**User Story:** As a user, I want to see my organization's branded error page when a network error occurs, so that the experience feels consistent with my tenant's identity.

#### Acceptance Criteria

1. WHILE the NativeFallbackMode is set to "html" AND HTML_Content has been stored via `setErrorPageHtml`, WHEN a main-frame navigation error occurs, THE Plugin SHALL render the stored HTML_Content in the WebView by replacing the failed page content
2. WHILE the NativeFallbackMode is set to "html" AND no HTML_Content has been stored via `setErrorPageHtml`, WHEN a main-frame navigation error occurs, THE Plugin SHALL display the built-in default HTML error page
3. WHEN the tenant-provided HTML_Content is rendered, THE Plugin SHALL append a JavaScript snippet that defines a global `retry()` function navigating to the `app://retry` internal URL, enabling the HTML_Content to invoke retry by calling `retry()`
4. WHEN the user activates the retry mechanism in the tenant HTML_Content, THE Plugin SHALL navigate the WebView to the application start URL defined in config.xml
5. WHEN `setErrorPageHtml` is called with an HTML string, THE Plugin SHALL store the HTML_Content in memory for the duration of the application session, limited to a maximum size of 256 KB
6. IF `setErrorPageHtml` is called with an empty string or null value, THEN THE Plugin SHALL clear any previously stored HTML_Content and revert to using the built-in default HTML error page on subsequent errors

### Requirement 4: Retry Mechanism for Tenant HTML

**User Story:** As a user, I want to retry loading the application from the tenant error page, so that I can recover when connectivity is restored.

#### Acceptance Criteria

1. WHEN a navigation to the exact URL "app://retry" is initiated from within the rendered HTML_Content, THE Plugin SHALL intercept the navigation request and cancel it without loading "app://retry" in the WebView
2. WHEN a navigation to "app://retry" is intercepted, THE Plugin SHALL load the application start URL as defined in config.xml within 500 milliseconds of interception
3. IF the application start URL is not available from config.xml at the time of retry, THEN THE Plugin SHALL navigate to "about:blank" instead of the start URL
4. THE Plugin SHALL expose a JavaScript function named `NativeFallbackRetry()` on the global `window` object that is callable from within the rendered HTML_Content
5. WHEN `NativeFallbackRetry()` is called from within the rendered HTML_Content, THE Plugin SHALL navigate to the application start URL as defined in config.xml, using the same navigation behavior as the "app://retry" URL interception
6. IF a retry is triggered while a previous retry navigation is still loading, THEN THE Plugin SHALL cancel the in-progress navigation and initiate a new navigation to the application start URL

### Requirement 5: Cross-Platform Consistency

**User Story:** As a developer, I want the tenant-based error page feature to behave consistently on both Android and iOS, so that I can rely on a single configuration approach for both platforms.

#### Acceptance Criteria

1. WHEN the NativeFallbackMode preference is set to "html" in config.xml, THE Plugin SHALL read and apply that preference on both Android and iOS, resulting in the HTML error page being displayed upon a navigation error on each platform
2. WHEN the NativeFallbackMode preference is set to "alert" (or left unset) in config.xml, THE Plugin SHALL display a native alert dialog with a "Retry" button upon a navigation error on both Android and iOS
3. WHEN `setErrorPageHtml` is called via the JavaScript interface with an HTML string, THE Plugin SHALL accept the same function signature and parameters on both Android and iOS without requiring platform-specific calling code
4. WHEN the Plugin renders tenant HTML content on either platform, THE Plugin SHALL use the same HTML template structure, CSS rules, and embedded assets so that the visible layout, text content, and interactive elements are equivalent on both Android WebView and iOS WKWebView
5. WHEN a user taps a retry control that navigates to "app://retry", THE Plugin SHALL intercept that URL on both Android and iOS and navigate the WebView to the application start URL defined in config.xml
6. IF the `setErrorPageHtml` JavaScript call provides an HTML string exceeding 512 KB, THEN THE Plugin SHALL reject the call with an error callback on both Android and iOS

### Requirement 6: Alert Mode Behavior

**User Story:** As a developer, I want the native alert mode to continue working as the default behavior, so that existing deployments are not affected by this enhancement.

#### Acceptance Criteria

1. WHILE the NativeFallbackMode is set to "alert", WHEN a main-frame navigation error occurs in the WebView, THE Plugin SHALL load a blank page with a dark background (color #12141c) and then display a non-dismissible native platform alert dialog with the title "Connection Error" and a message indicating the content could not be loaded
2. WHILE the NativeFallbackMode is set to "alert", THE Plugin SHALL display a "Retry" button as the only action in the native alert dialog
3. WHEN the user taps the "Retry" button in the native alert dialog, THE Plugin SHALL navigate the WebView to the application start URL as defined in config.xml
4. IF the NativeFallbackMode preference is not configured in config.xml, THEN THE Plugin SHALL default to "alert" mode
