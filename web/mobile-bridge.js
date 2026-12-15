/*
 * Capacitor native bridge (no-op when running in a regular web browser).
 */
(function () {
  const cap = window.Capacitor;
  if (!cap || typeof cap.isNativePlatform !== 'function' || !cap.isNativePlatform()) {
    return;
  }

  document.documentElement.classList.add('nx-native');

  const plugins = cap.Plugins || {};
  const StatusBar = plugins.StatusBar;
  const SplashScreen = plugins.SplashScreen;
  const App = plugins.App;
  const platform = typeof cap.getPlatform === 'function' ? cap.getPlatform() : '';

  function syncSafeAreaFallback() {
    if (platform !== 'android' || !document.body) return;
    const probe = document.createElement('div');
    probe.style.cssText = 'position:fixed;visibility:hidden;pointer-events:none;padding-top:env(safe-area-inset-top);padding-bottom:env(safe-area-inset-bottom);';
    document.body.appendChild(probe);
    const cs = getComputedStyle(probe);
    const topPx = parseFloat(cs.paddingTop) || 0;
    const bottomPx = parseFloat(cs.paddingBottom) || 0;
    probe.remove();
    if (topPx < 8) document.documentElement.style.setProperty('--nx-safe-top', '34px');
    if (bottomPx < 4) document.documentElement.style.setProperty('--nx-safe-bottom', '14px');
  }

  function syncStatusBar() {
    if (!StatusBar) return;
    const isLight = document.documentElement.dataset.theme === 'light';
    const bg = getComputedStyle(document.documentElement).getPropertyValue('--bg').trim() || (isLight ? '#F4F5FB' : '#06070D');
    try {
      // Style.Light = dark text on light background; Style.Dark = light text on dark background
      StatusBar.setStyle({ style: isLight ? 'LIGHT' : 'DARK' }).catch(() => {});
      StatusBar.setBackgroundColor({ color: bg }).catch(() => {});
    } catch (e) { /* ignore on unsupported platforms */ }
  }

  new MutationObserver(syncStatusBar).observe(document.documentElement, {
    attributes: true,
    attributeFilter: ['data-theme', 'data-palette'],
  });

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', () => { syncSafeAreaFallback(); syncStatusBar(); });
  } else {
    syncSafeAreaFallback();
    syncStatusBar();
  }

  window.addEventListener('load', () => {
    setTimeout(() => {
      if (SplashScreen && typeof SplashScreen.hide === 'function') {
        SplashScreen.hide().catch(() => {});
      }
    }, 150);
  });

  if (App && typeof App.addListener === 'function') {
    App.addListener('backButton', ({ canGoBack }) => {
      const lb = document.querySelector('.lightbox');
      if (lb) { lb.remove(); return; }
      const overlay = document.querySelector('.overlay');
      if (overlay) { overlay.remove(); return; }
      const openMenu = document.querySelector('.menu');
      if (openMenu) { openMenu.remove(); return; }
      const h = location.hash || '#/home';
      if (canGoBack && h !== '#/home' && h !== '#/login' && h !== '') {
        history.back();
        return;
      }
      if (typeof App.minimizeApp === 'function') {
        App.minimizeApp().catch(() => {});
      }
    });
  }
})();
