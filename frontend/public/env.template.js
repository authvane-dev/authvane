(function (window) {
  window.__env = window.__env || {};
  window.__env.apiUrl = '${FRONTEND_API_URL}';
  window.__env.production = ${FRONTEND_PRODUCTION};
  window.__env.turnstileSiteKey = '${AUTHVANE_TURNSTILE_SITE_KEY}';
})(this);
