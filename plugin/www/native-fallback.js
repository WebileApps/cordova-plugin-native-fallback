module.exports = {
  triggerErrorFallback: function (success, error) {
    cordova.exec(success, error, "NativeFallback", "triggerErrorFallback", []);
  },
  setErrorPageHtml: function (html, success, error) {
    cordova.exec(success, error, "NativeFallback", "setErrorPageHtml", [html]);
  }
};