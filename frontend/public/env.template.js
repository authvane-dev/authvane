(function (window) {
  window.__env = window.__env || {};
  window.__env.apiUrl = '${FRONTEND_API_URL}';
  window.__env.production = ${FRONTEND_PRODUCTION};
  window.__env.turnstileSiteKey = '${AUTHVANE_TURNSTILE_SITE_KEY}';
  window.__env.platformSignupEnabled = ${FRONTEND_PLATFORM_SIGNUP_ENABLED};
  window.__env.emailDeliveryEnabled = ${FRONTEND_EMAIL_DELIVERY_ENABLED};
})(this);
