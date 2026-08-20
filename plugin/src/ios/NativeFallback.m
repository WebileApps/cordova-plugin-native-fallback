#import <Cordova/CDVPlugin.h>
#import <Cordova/CDVConfigParser.h>
#import <WebKit/WebKit.h>

static NSString *const MODE_ALERT = @"alert";
static NSString *const MODE_HTML = @"html";

static NSString *const RETRY_SCRIPT =
    @"<script>\n"
    @"function NativeFallbackRetry() { window.location.href = \"app://retry\"; }\n"
    @"window.NativeFallbackRetry = NativeFallbackRetry;\n"
    @"</script>";

static NSString *const DEFAULT_OFFLINE_HTML =
    @"<!DOCTYPE html>"
    @"<html>"
    @"<head>"
    @"<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no\">"
    @"<style>"
    @"* { margin: 0; padding: 0; box-sizing: border-box; }"
    @"body {"
    @"  background-color: #12141c;"
    @"  font-family: -apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, sans-serif;"
    @"  display: flex;"
    @"  align-items: center;"
    @"  justify-content: center;"
    @"  min-height: 100vh;"
    @"  padding: 24px;"
    @"  text-align: center;"
    @"}"
    @".container {"
    @"  display: flex;"
    @"  flex-direction: column;"
    @"  align-items: center;"
    @"  max-width: 400px;"
    @"  width: 100%;"
    @"}"
    @".icon-container {"
    @"  width: 120px;"
    @"  height: 120px;"
    @"  border-radius: 50%;"
    @"  background: rgba(255, 82, 82, 0.12);"
    @"  display: flex;"
    @"  align-items: center;"
    @"  justify-content: center;"
    @"  margin-bottom: 32px;"
    @"  position: relative;"
    @"}"
    @".wifi-icon {"
    @"  position: relative;"
    @"  width: 50px;"
    @"  height: 40px;"
    @"}"
    @".arc {"
    @"  position: absolute;"
    @"  border: 3px solid #ff5252;"
    @"  border-radius: 50%;"
    @"  border-bottom-color: transparent;"
    @"  border-left-color: transparent;"
    @"  border-right-color: transparent;"
    @"}"
    @".arc1 {"
    @"  width: 50px;"
    @"  height: 50px;"
    @"  top: 0;"
    @"  left: 0;"
    @"}"
    @".arc2 {"
    @"  width: 36px;"
    @"  height: 36px;"
    @"  top: 7px;"
    @"  left: 7px;"
    @"}"
    @".arc3 {"
    @"  width: 22px;"
    @"  height: 22px;"
    @"  top: 14px;"
    @"  left: 14px;"
    @"}"
    @".dot {"
    @"  position: absolute;"
    @"  width: 8px;"
    @"  height: 8px;"
    @"  background: #ff5252;"
    @"  border-radius: 50%;"
    @"  bottom: 2px;"
    @"  left: 50%;"
    @"  transform: translateX(-50%);"
    @"}"
    @".slash {"
    @"  position: absolute;"
    @"  width: 3px;"
    @"  height: 55px;"
    @"  background: #ff5252;"
    @"  top: 50%;"
    @"  left: 50%;"
    @"  transform: translate(-50%, -50%) rotate(45deg);"
    @"}"
    @".badge {"
    @"  font-size: 12px;"
    @"  letter-spacing: 2px;"
    @"  color: #ff8a8a;"
    @"  background: rgba(255, 82, 82, 0.12);"
    @"  border: 1px solid rgba(255, 82, 82, 0.3);"
    @"  padding: 8px 16px;"
    @"  border-radius: 20px;"
    @"  text-transform: uppercase;"
    @"  margin-bottom: 20px;"
    @"}"
    @"h1 {"
    @"  font-size: 22px;"
    @"  font-weight: 700;"
    @"  color: #ffffff;"
    @"  margin-bottom: 12px;"
    @"}"
    @"p {"
    @"  font-size: 14.5px;"
    @"  line-height: 1.7;"
    @"  color: #a4a8b5;"
    @"  margin-bottom: 36px;"
    @"}"
    @".retry-btn {"
    @"  max-width: 320px;"
    @"  width: 100%;"
    @"  padding: 16px 32px;"
    @"  border-radius: 30px;"
    @"  font-size: 16px;"
    @"  font-weight: 700;"
    @"  color: #ffffff;"
    @"  background: linear-gradient(135deg, #2b5fd9, #1aa39a);"
    @"  border: none;"
    @"  cursor: pointer;"
    @"}"
    @"</style>"
    @"</head>"
    @"<body>"
    @"<div class=\"container\">"
    @"<div class=\"icon-container\">"
    @"<div class=\"wifi-icon\">"
    @"<div class=\"arc arc1\"></div>"
    @"<div class=\"arc arc2\"></div>"
    @"<div class=\"arc arc3\"></div>"
    @"<div class=\"dot\"></div>"
    @"</div>"
    @"<div class=\"slash\"></div>"
    @"</div>"
    @"<div class=\"badge\">You're offline</div>"
    @"<h1>Unable to load content</h1>"
    @"<p>It looks like you don't have an internet connection right now. Please check your Wi-Fi or mobile data and try again.</p>"
    @"<button class=\"retry-btn\" onclick=\"NativeFallbackRetry()\">Retry</button>"
    @"</div>"
    @"<script>"
    @"function NativeFallbackRetry() { window.location.href = \"app://retry\"; }"
    @"window.NativeFallbackRetry = NativeFallbackRetry;"
    @"</script>"
    @"</body>"
    @"</html>";

@interface NativeFallback : CDVPlugin <WKNavigationDelegate>

@property (nonatomic, weak) id<WKNavigationDelegate> originalNavigationDelegate;
@property (nonatomic, strong) NSString *startUrl;
@property (nonatomic, strong) NSString *fallbackMode;
@property (nonatomic, strong) NSString *customFallbackHtml;

@end

@implementation NativeFallback

- (void)pluginInitialize {
    WKWebView* webView = (WKWebView*)self.webView;
    self.originalNavigationDelegate = webView.navigationDelegate;
    webView.navigationDelegate = self;

    // Get the start URL from config.xml
    NSString* configPath = [[[NSBundle mainBundle] bundlePath] stringByAppendingPathComponent:@"config.xml"];
    NSURL* configUrl = [NSURL fileURLWithPath:configPath];

    CDVConfigParser* configParser = [[CDVConfigParser alloc] init];
    NSXMLParser* parser = [[NSXMLParser alloc] initWithContentsOfURL:configUrl];
    [parser setDelegate:configParser];
    [parser parse];

    self.startUrl = configParser.startPage;

    // If startUrl doesn't have a scheme, add file:// to it
    if (self.startUrl && ![self.startUrl hasPrefix:@"http://"] && ![self.startUrl hasPrefix:@"https://"] && ![self.startUrl hasPrefix:@"file://"]) {
        self.startUrl = [NSString stringWithFormat:@"file://%@/www/%@", [[NSBundle mainBundle] bundlePath], self.startUrl];
    }

    // Read and resolve NativeFallbackMode preference (Cordova lowercases keys on iOS)
    NSString *rawMode = [self.commandDelegate.settings objectForKey:@"nativefallbackmode"];
    if (rawMode != nil) {
        NSString *normalized = [[rawMode stringByTrimmingCharactersInSet:[NSCharacterSet whitespaceAndNewlineCharacterSet]] lowercaseString];
        if ([normalized isEqualToString:@"html"]) {
            self.fallbackMode = MODE_HTML;
        } else {
            self.fallbackMode = MODE_ALERT;
        }
    } else {
        self.fallbackMode = MODE_ALERT;
    }

    // Read and resolve NativeFallbackHtml preference
    NSString *rawHtml = [self.commandDelegate.settings objectForKey:@"nativefallbackhtml"];
    if (rawHtml != nil && [[rawHtml stringByTrimmingCharactersInSet:[NSCharacterSet whitespaceAndNewlineCharacterSet]] length] > 0) {
        self.customFallbackHtml = rawHtml;
    } else {
        self.customFallbackHtml = nil;
    }
}

#pragma mark - WKNavigationDelegate

- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    // Only handle network-related errors (NSURLErrorDomain), not cancelled navigations
    if ([error.domain isEqualToString:NSURLErrorDomain] && error.code != NSURLErrorCancelled) {
        [self handleNavigationError];
    }

    if ([self.originalNavigationDelegate respondsToSelector:@selector(webView:didFailProvisionalNavigation:withError:)]) {
        [self.originalNavigationDelegate webView:webView didFailProvisionalNavigation:navigation withError:error];
    }
}

- (void)webView:(WKWebView *)webView decidePolicyForNavigationAction:(WKNavigationAction *)navigationAction decisionHandler:(void (^)(WKNavigationActionPolicy))decisionHandler {
    NSURL *url = navigationAction.request.URL;
    if ([[url scheme] isEqualToString:@"app"] && [[url host] isEqualToString:@"retry"]) {
        [self navigateToStartUrl];
        decisionHandler(WKNavigationActionPolicyCancel);
        return;
    }

    // Forward to Cordova's original delegate if it handles this method
    if ([self.originalNavigationDelegate respondsToSelector:@selector(webView:decidePolicyForNavigationAction:decisionHandler:)]) {
        [self.originalNavigationDelegate webView:webView decidePolicyForNavigationAction:navigationAction decisionHandler:decisionHandler];
        return;
    }

    decisionHandler(WKNavigationActionPolicyAllow);
}

#pragma mark - Fallback Handling

- (void)handleNavigationError {
    dispatch_async(dispatch_get_main_queue(), ^{
        if ([MODE_HTML isEqualToString:self.fallbackMode]) {
            [self loadOfflineHtmlPage];
        } else {
            [self loadDarkBlankPage];
            [self showNativeErrorDialog];
        }
    });
}

- (void)loadDarkBlankPage {
    if (self.webView != nil) {
        WKWebView *wkWebView = (WKWebView *)self.webView;
        NSString *blankHtml = @"<html><body style='background-color:#12141c;'></body></html>";
        [wkWebView loadHTMLString:blankHtml baseURL:nil];
    }
}

- (void)showNativeErrorDialog {
    UIViewController *root = UIApplication.sharedApplication.delegate.window.rootViewController;
    if (root == nil) {
        return;
    }

    UIAlertController *alert = [UIAlertController alertControllerWithTitle:@"Connection Error"
        message:@"Unable to load content. Please check your internet connection and try again."
        preferredStyle:UIAlertControllerStyleAlert];

    UIAlertAction *retryAction = [UIAlertAction actionWithTitle:@"Retry"
        style:UIAlertActionStyleDefault
        handler:^(UIAlertAction *action) {
            [self navigateToStartUrl];
        }];
    [alert addAction:retryAction];

    // Dismiss any existing presented view controller before presenting the alert
    if (root.presentedViewController) {
        [root.presentedViewController dismissViewControllerAnimated:NO completion:^{
            [root presentViewController:alert animated:YES completion:nil];
        }];
    } else {
        [root presentViewController:alert animated:YES completion:nil];
    }
}

- (void)loadOfflineHtmlPage {
    if (self.webView != nil) {
        WKWebView *wkWebView = (WKWebView *)self.webView;

        NSString *htmlToLoad;
        if (self.customFallbackHtml != nil) {
            htmlToLoad = [self injectRetryScript:self.customFallbackHtml];
        } else {
            htmlToLoad = DEFAULT_OFFLINE_HTML;
        }

        [wkWebView loadHTMLString:htmlToLoad baseURL:nil];
    }
}

- (NSString *)injectRetryScript:(NSString *)html {
    // Find the last occurrence of </body> (case-insensitive)
    NSString *lowerHtml = [html lowercaseString];
    NSRange lastRange = [lowerHtml rangeOfString:@"</body>" options:NSBackwardsSearch];

    if (lastRange.location != NSNotFound) {
        // Insert retry script before the last </body>
        NSMutableString *result = [NSMutableString stringWithString:html];
        [result insertString:RETRY_SCRIPT atIndex:lastRange.location];
        return result;
    }

    // No </body> found — append at end
    return [html stringByAppendingString:RETRY_SCRIPT];
}

- (void)navigateToStartUrl {
    if (self.webView != nil) {
        NSString *urlToLoad = (self.startUrl != nil && [self.startUrl length] > 0) ? self.startUrl : @"about:blank";
        NSURL *url = [NSURL URLWithString:urlToLoad];
        if (url) {
            [(WKWebView *)self.webView loadRequest:[NSURLRequest requestWithURL:url]];
        }
    }
}

#pragma mark - CDVPlugin Command Handling

- (void)triggerErrorFallback:(CDVInvokedUrlCommand *)command {
    [self handleNavigationError];

    CDVPluginResult *result = [CDVPluginResult resultWithStatus:CDVCommandStatus_OK];
    [self.commandDelegate sendPluginResult:result callbackId:command.callbackId];
}

#pragma mark - Forwarding to Original Delegate

// Forward all WKNavigationDelegate methods we don't explicitly handle to Cordova's delegate.
// This ensures Cordova's internal navigation handling (e.g. page load tracking) isn't broken.

- (void)webView:(WKWebView *)webView didStartProvisionalNavigation:(WKNavigation *)navigation {
    if ([self.originalNavigationDelegate respondsToSelector:@selector(webView:didStartProvisionalNavigation:)]) {
        [self.originalNavigationDelegate webView:webView didStartProvisionalNavigation:navigation];
    }
}

- (void)webView:(WKWebView *)webView didCommitNavigation:(WKNavigation *)navigation {
    if ([self.originalNavigationDelegate respondsToSelector:@selector(webView:didCommitNavigation:)]) {
        [self.originalNavigationDelegate webView:webView didCommitNavigation:navigation];
    }
}

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    if ([self.originalNavigationDelegate respondsToSelector:@selector(webView:didFinishNavigation:)]) {
        [self.originalNavigationDelegate webView:webView didFinishNavigation:navigation];
    }
}

- (void)webView:(WKWebView *)webView didFailNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    if ([self.originalNavigationDelegate respondsToSelector:@selector(webView:didFailNavigation:withError:)]) {
        [self.originalNavigationDelegate webView:webView didFailNavigation:navigation withError:error];
    }
}

- (void)webViewWebContentProcessDidTerminate:(WKWebView *)webView {
    if ([self.originalNavigationDelegate respondsToSelector:@selector(webViewWebContentProcessDidTerminate:)]) {
        [self.originalNavigationDelegate webViewWebContentProcessDidTerminate:webView];
    }
}

- (id)forwardingTargetForSelector:(SEL)aSelector {
    if ([self.originalNavigationDelegate respondsToSelector:aSelector]) {
        return self.originalNavigationDelegate;
    }
    return [super forwardingTargetForSelector:aSelector];
}

- (BOOL)respondsToSelector:(SEL)aSelector {
    return [super respondsToSelector:aSelector] || [self.originalNavigationDelegate respondsToSelector:aSelector];
}

@end
