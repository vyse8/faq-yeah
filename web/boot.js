// Written for very old browser engines, which cannot run app.js. Tells the person how to fix it instead of showing a broken screen.
(function () {
  if (window.App && Element.prototype.replaceChildren) return;
  document.body.innerHTML = '<div style="padding:24px;font:18px/1.5 sans-serif;color:#fff;background:#000;height:100%;width:100%"><h2>One update needed</h2><p>FAQ Yeah uses Android System WebView to show guides, and the version on this device is too old.</p><p>Open the Play Store, search for <b>Android System WebView</b>, update it, then open FAQ Yeah again. Your guides are safe.</p></div>';
})();
