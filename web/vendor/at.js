// Array.prototype.at for browser engines before Chrome 92. PDF.js needs it.
(function (g) {
  [g.Array, g.String, Object.getPrototypeOf(g.Int8Array)].forEach(function (C) {
    if (!C.prototype.at) Object.defineProperty(C.prototype, 'at', { value: function (n) { n = Math.trunc(n) || 0; return this[n < 0 ? this.length + n : n]; }, writable: true, configurable: true });
  });
})(self);
