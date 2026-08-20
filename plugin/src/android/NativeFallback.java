package com.example.nativefallback;

import org.apache.cordova.CallbackContext;
import org.apache.cordova.CordovaInterface;
import org.apache.cordova.CordovaPlugin;
import org.apache.cordova.CordovaWebView;
import org.apache.cordova.engine.SystemWebViewClient;
import org.apache.cordova.engine.SystemWebViewEngine;
import org.apache.cordova.ConfigXmlParser;

import org.json.JSONArray;
import org.json.JSONException;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Build;
import android.view.KeyEvent;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;

import org.json.JSONArray;
import org.json.JSONException;

public class NativeFallback extends CordovaPlugin {

    private String startUrl;
    private String fallbackMode;
    private String customFallbackHtml;

    private static final String MODE_ALERT = "alert";
    private static final String MODE_HTML = "html";

    private static final String RETRY_SCRIPT =
        "<script>\n" +
        "function retry() { window.location.href = \"app://retry\"; }\n" +
        "function NativeFallbackRetry() { window.location.href = \"app://retry\"; }\n" +
        "window.retry = retry;\n" +
        "window.NativeFallbackRetry = NativeFallbackRetry;\n" +
        "</script>";

    private static final String DEFAULT_OFFLINE_HTML =
        "<!DOCTYPE html>" +
        "<html>" +
        "<head>" +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no\">" +
        "<style>" +
        "* { margin: 0; padding: 0; box-sizing: border-box; }" +
        "body {" +
        "  background-color: #12141c;" +
        "  font-family: -apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, sans-serif;" +
        "  display: flex;" +
        "  align-items: center;" +
        "  justify-content: center;" +
        "  min-height: 100vh;" +
        "  padding: 24px;" +
        "  text-align: center;" +
        "}" +
        ".container {" +
        "  display: flex;" +
        "  flex-direction: column;" +
        "  align-items: center;" +
        "  max-width: 400px;" +
        "  width: 100%;" +
        "}" +
        ".icon-container {" +
        "  width: 120px;" +
        "  height: 120px;" +
        "  border-radius: 50%;" +
        "  background: rgba(255, 82, 82, 0.12);" +
        "  display: flex;" +
        "  align-items: center;" +
        "  justify-content: center;" +
        "  margin-bottom: 32px;" +
        "  position: relative;" +
        "}" +
        ".wifi-icon {" +
        "  position: relative;" +
        "  width: 50px;" +
        "  height: 40px;" +
        "}" +
        ".arc {" +
        "  position: absolute;" +
        "  border: 3px solid #ff5252;" +
        "  border-radius: 50%;" +
        "  border-bottom-color: transparent;" +
        "  border-left-color: transparent;" +
        "  border-right-color: transparent;" +
        "}" +
        ".arc1 {" +
        "  width: 50px;" +
        "  height: 50px;" +
        "  top: 0;" +
        "  left: 0;" +
        "}" +
        ".arc2 {" +
        "  width: 36px;" +
        "  height: 36px;" +
        "  top: 7px;" +
        "  left: 7px;" +
        "}" +
        ".arc3 {" +
        "  width: 22px;" +
        "  height: 22px;" +
        "  top: 14px;" +
        "  left: 14px;" +
        "}" +
        ".dot {" +
        "  position: absolute;" +
        "  width: 8px;" +
        "  height: 8px;" +
        "  background: #ff5252;" +
        "  border-radius: 50%;" +
        "  bottom: 2px;" +
        "  left: 50%;" +
        "  transform: translateX(-50%);" +
        "}" +
        ".slash {" +
        "  position: absolute;" +
        "  width: 3px;" +
        "  height: 55px;" +
        "  background: #ff5252;" +
        "  top: 50%;" +
        "  left: 50%;" +
        "  transform: translate(-50%, -50%) rotate(45deg);" +
        "}" +
        ".badge {" +
        "  font-size: 12px;" +
        "  letter-spacing: 2px;" +
        "  color: #ff8a8a;" +
        "  background: rgba(255, 82, 82, 0.12);" +
        "  border: 1px solid rgba(255, 82, 82, 0.3);" +
        "  padding: 8px 16px;" +
        "  border-radius: 20px;" +
        "  text-transform: uppercase;" +
        "  margin-bottom: 20px;" +
        "}" +
        "h1 {" +
        "  font-size: 22px;" +
        "  font-weight: 700;" +
        "  color: #ffffff;" +
        "  margin-bottom: 12px;" +
        "}" +
        "p {" +
        "  font-size: 14.5px;" +
        "  line-height: 1.7;" +
        "  color: #a4a8b5;" +
        "  margin-bottom: 36px;" +
        "}" +
        ".retry-btn {" +
        "  max-width: 320px;" +
        "  width: 100%;" +
        "  padding: 16px 32px;" +
        "  border-radius: 30px;" +
        "  font-size: 16px;" +
        "  font-weight: 700;" +
        "  color: #ffffff;" +
        "  background: linear-gradient(135deg, #2b5fd9, #1aa39a);" +
        "  border: none;" +
        "  cursor: pointer;" +
        "}" +
        "</style>" +
        "</head>" +
        "<body>" +
        "<div class=\"container\">" +
        "<div class=\"icon-container\">" +
        "<div class=\"wifi-icon\">" +
        "<div class=\"arc arc1\"></div>" +
        "<div class=\"arc arc2\"></div>" +
        "<div class=\"arc arc3\"></div>" +
        "<div class=\"dot\"></div>" +
        "</div>" +
        "<div class=\"slash\"></div>" +
        "</div>" +
        "<div class=\"badge\">You're offline</div>" +
        "<h1>Unable to load content</h1>" +
        "<p>It looks like you don't have an internet connection right now. Please check your Wi-Fi or mobile data and try again.</p>" +
        "<button class=\"retry-btn\" onclick=\"retry()\">Retry</button>" +
        "</div>" +
        "<script>" +
        "function retry() { window.location.href = \"app://retry\"; }" +
        "function NativeFallbackRetry() { window.location.href = \"app://retry\"; }" +
        "window.retry = retry;" +
        "window.NativeFallbackRetry = NativeFallbackRetry;" +
        "</script>" +
        "</body>" +
        "</html>";

    @Override
    public void initialize(CordovaInterface cordova, CordovaWebView webView) {
        super.initialize(cordova, webView);

        // Get the start URL from config.xml
        ConfigXmlParser parser = new ConfigXmlParser();
        parser.parse(cordova.getActivity());
        startUrl = parser.getLaunchUrl();

        // Read and resolve NativeFallbackMode preference
        String rawMode = preferences.getString("NativeFallbackMode", "alert");
        if (rawMode != null) {
            String normalized = rawMode.trim().toLowerCase();
            if ("html".equals(normalized)) {
                fallbackMode = MODE_HTML;
            } else {
                fallbackMode = MODE_ALERT;
            }
        } else {
            fallbackMode = MODE_ALERT;
        }

        // Read and resolve NativeFallbackHtml preference
        String rawHtml = preferences.getString("NativeFallbackHtml", "");
        if (rawHtml != null && !rawHtml.trim().isEmpty()) {
            customFallbackHtml = rawHtml;
        } else {
            customFallbackHtml = null;
        }

        if (webView.getEngine() instanceof SystemWebViewEngine) {
            SystemWebViewEngine engine = (SystemWebViewEngine) webView.getEngine();
            WebView androidWebView = (WebView) engine.getView();

            androidWebView.setWebViewClient(new SystemWebViewClient(engine) {

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        String url = request.getUrl().toString();
                        if (url.equals("app://retry")) {
                            String targetUrl = startUrl != null ? startUrl : "about:blank";
                            view.loadUrl(targetUrl);
                            return true;
                        }
                    }
                    return super.shouldOverrideUrlLoading(view, request);
                }

                @Override
                @SuppressWarnings("deprecation")
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    if (url.equals("app://retry")) {
                        String targetUrl = startUrl != null ? startUrl : "about:blank";
                        view.loadUrl(targetUrl);
                        return true;
                    }
                    return super.shouldOverrideUrlLoading(view, url);
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        if (request.isForMainFrame()) {
                            view.stopLoading();
                            String failingUrl = request.getUrl().toString();
                            handleNavigationError(failingUrl);
                            return;
                        }
                    }
                    super.onReceivedError(view, request, error);
                }

                @Override
                @SuppressWarnings("deprecation")
                public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                        view.stopLoading();
                        handleNavigationError(failingUrl);
                        return;
                    }
                    super.onReceivedError(view, errorCode, description, failingUrl);
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    Uri url = request.getUrl();
                    if ("app".equals(url.getScheme()) && "retry".equals(url.getHost())) {
                        navigateToStartUrl();
                        return true;
                    }
                    return super.shouldOverrideUrlLoading(view, request);
                }
            });
        }
    }

    @Override
    public boolean execute(String action, JSONArray args, CallbackContext callbackContext) throws JSONException {
        if ("triggerErrorFallback".equals(action)) {
            cordova.getActivity().runOnUiThread(() -> {
                handleNavigationError(null);
            });
            callbackContext.success();
            return true;
        }
        return false;
    }

    private void handleNavigationError(String failingUrl) {
        if (MODE_HTML.equals(fallbackMode)) {
            loadOfflineHtmlPage();
        } else {
            loadDarkBlankPage();
            showNativeErrorDialog();
        }
    }

    private void loadDarkBlankPage() {
        if (webView != null && webView.getEngine() instanceof SystemWebViewEngine) {
            SystemWebViewEngine engine = (SystemWebViewEngine) webView.getEngine();
            WebView androidWebView = (WebView) engine.getView();
            String blankHtml = "<html><body style='background-color:#12141c;'></body></html>";
            androidWebView.loadDataWithBaseURL("about:blank", blankHtml, "text/html", "UTF-8", null);
        }
    }

    private void showNativeErrorDialog() {
        if (cordova.getActivity() == null || cordova.getActivity().isFinishing()) {
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            if (cordova.getActivity().isDestroyed()) {
                return;
            }
        }

        try {
            AlertDialog dialog = new AlertDialog.Builder(cordova.getActivity())
                    .setTitle("Connection Error")
                    .setMessage("Unable to load content. Please check your internet connection and try again.")
                    .setPositiveButton("Retry", (dialogInterface, which) -> {
                        navigateToStartUrl();
                    })
                    .setCancelable(false)
                    .create();

            // Block back button dismissal
            dialog.setOnKeyListener((dialogInterface, keyCode, event) -> {
                return keyCode == KeyEvent.KEYCODE_BACK;
            });

            dialog.show();
        } catch (Exception e) {
            System.err.println("Error showing dialog: " + e.getMessage());
        }
    }

    private void loadOfflineHtmlPage() {
        if (webView != null && webView.getEngine() instanceof SystemWebViewEngine) {
            SystemWebViewEngine engine = (SystemWebViewEngine) webView.getEngine();
            WebView androidWebView = (WebView) engine.getView();

            String htmlToLoad;
            if (customFallbackHtml != null) {
                htmlToLoad = injectRetryScript(customFallbackHtml);
            } else {
                htmlToLoad = DEFAULT_OFFLINE_HTML;
            }

            androidWebView.loadDataWithBaseURL("about:blank", htmlToLoad, "text/html", "UTF-8", null);
        }
    }

    private String injectRetryScript(String html) {
        // Find the last occurrence of </body> (case-insensitive)
        String lowerHtml = html.toLowerCase();
        int lastIndex = lowerHtml.lastIndexOf("</body>");

        if (lastIndex != -1) {
            // Insert retry script before the last </body>
            return html.substring(0, lastIndex) + RETRY_SCRIPT + html.substring(lastIndex);
        }

        // No </body> found — append at end
        return html + RETRY_SCRIPT;
    }

    private void navigateToStartUrl() {
        if (webView != null) {
            String urlToLoad = (startUrl != null && !startUrl.isEmpty()) ? startUrl : "about:blank";
            webView.loadUrl(urlToLoad);
        }
    }

    private void showErrorPage(WebView view, int errorCode, String errorMessage, String failingUrl) {
        // Task 2.2: If tenant HTML is stored, render it with the retry script
        if (tenantErrorHtml != null && !tenantErrorHtml.isEmpty()) {
            String retryScript = "<script>function retry(){window.location.href='app://retry';}window.NativeFallbackRetry=function(){window.location.href='app://retry';};</script>";
            String renderedHtml = tenantErrorHtml + retryScript;
            view.loadDataWithBaseURL("about:blank", renderedHtml, "text/html", "UTF-8", null);
            return;
        }
        String errorHtml = "<!DOCTYPE html>"
                + "<html lang=\"en\">"
                + "<head>"
                + "<meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no\">"
                + "<title>Network Error</title>"
                + "<style>"
                + "* { box-sizing: border-box; margin: 0; padding: 0; }"
                + "body {"
                + "  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;"
                + "  background: #12141c;"
                + "  color: #ffffff;"
                + "  height: 100vh;"
                + "  display: flex;"
                + "  flex-direction: column;"
                + "}"
                + ".content {"
                + "  flex: 1;"
                + "  display: flex;"
                + "  flex-direction: column;"
                + "  align-items: center;"
                + "  justify-content: center;"
                + "  padding: 32px;"
                + "  text-align: center;"
                + "}"
                + ".icon-wrap {"
                + "  width: 76px;"
                + "  height: 76px;"
                + "  border-radius: 50%;"
                + "  background: rgba(255, 82, 82, 0.12);"
                + "  display: flex;"
                + "  align-items: center;"
                + "  justify-content: center;"
                + "  margin-bottom: 24px;"
                + "  position: relative;"
                + "}"
                + ".wifi-icon {"
                + "  position: relative;"
                + "  width: 36px;"
                + "  height: 36px;"
                + "}"
                + ".wifi-icon .arc {"
                + "  position: absolute;"
                + "  border: 3px solid transparent;"
                + "  border-top-color: #ff5252;"
                + "  border-radius: 50%;"
                + "  left: 50%;"
                + "  transform: translateX(-50%);"
                + "}"
                + ".wifi-icon .arc1 {"
                + "  width: 34px;"
                + "  height: 34px;"
                + "  top: 4px;"
                + "}"
                + ".wifi-icon .arc2 {"
                + "  width: 22px;"
                + "  height: 22px;"
                + "  top: 10px;"
                + "}"
                + ".wifi-icon .arc3 {"
                + "  width: 12px;"
                + "  height: 12px;"
                + "  top: 16px;"
                + "}"
                + ".wifi-icon .dot {"
                + "  position: absolute;"
                + "  width: 6px;"
                + "  height: 6px;"
                + "  background: #ff5252;"
                + "  border-radius: 50%;"
                + "  bottom: 4px;"
                + "  left: 50%;"
                + "  transform: translateX(-50%);"
                + "}"
                + ".wifi-icon .slash {"
                + "  position: absolute;"
                + "  width: 2px;"
                + "  height: 38px;"
                + "  background: #ff5252;"
                + "  top: -1px;"
                + "  left: 50%;"
                + "  transform: translateX(-50%) rotate(45deg);"
                + "  border-radius: 1px;"
                + "}"
                + "h1 {"
                + "  font-size: 22px;"
                + "  font-weight: 700;"
                + "  margin-bottom: 10px;"
                + "}"
                + ".label {"
                + "  display: inline-block;"
                + "  font-size: 12px;"
                + "  font-weight: 600;"
                + "  letter-spacing: 0.5px;"
                + "  text-transform: uppercase;"
                + "  color: #ff8a8a;"
                + "  background: rgba(255, 82, 82, 0.12);"
                + "  border: 1px solid rgba(255, 82, 82, 0.3);"
                + "  padding: 4px 12px;"
                + "  border-radius: 20px;"
                + "  margin-bottom: 16px;"
                + "}"
                + "p.desc {"
                + "  font-size: 14.5px;"
                + "  color: #a4a8b5;"
                + "  line-height: 1.5;"
                + "  max-width: 320px;"
                + "  margin-bottom: 36px;"
                + "}"
                + ".btn {"
                + "  width: 100%;"
                + "  max-width: 320px;"
                + "  padding: 16px;"
                + "  border: none;"
                + "  border-radius: 30px;"
                + "  font-size: 16px;"
                + "  font-weight: 700;"
                + "  color: #fff;"
                + "  background: linear-gradient(90deg, #2b5fd9, #1aa39a);"
                + "  cursor: pointer;"
                + "  -webkit-tap-highlight-color: transparent;"
                + "}"
                + ".btn:active {"
                + "  opacity: 0.85;"
                + "}"
                + "</style>"
                + "</head>"
                + "<body>"
                + "<div class=\"content\">"
                + "  <div class=\"icon-wrap\">"
                + "    <div class=\"wifi-icon\">"
                + "      <div class=\"arc arc1\"></div>"
                + "      <div class=\"arc arc2\"></div>"
                + "      <div class=\"arc arc3\"></div>"
                + "      <div class=\"dot\"></div>"
                + "      <div class=\"slash\"></div>"
                + "    </div>"
                + "  </div>"
                + "  <span class=\"label\">You're offline</span>"
                + "  <h1>Unable to load content</h1>"
                + "  <p class=\"desc\">It looks like you don't have an internet connection right now. Please check your Wi-Fi or mobile data and try again.</p>"
                + "  <button class=\"btn\" onclick=\"retry()\">Retry</button>"
                + "</div>"
                + "<script>"
                + "function retry() {"
                + "  window.location.href = 'app://retry';"
                + "}"
                + "</script>"
                + "</body>"
                + "</html>";

        view.loadDataWithBaseURL("about:blank", errorHtml, "text/html", "UTF-8", null);
    }
}
