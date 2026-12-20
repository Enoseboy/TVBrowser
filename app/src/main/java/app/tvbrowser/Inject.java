package app.tvbrowser;

/** JavaScript / CSS injected into pages: focus outlines, focus enhancement and the virtual mouse pointer. */
final class Inject {
    private Inject() {}

    static final String JS_FOCUS = """
            (function () {
              if (window.__tvbFocus) return;
              window.__tvbFocus = true;
              try {
                if (!document.getElementById('__tvb_style')) {
                  var st = document.createElement('style');
                  st.id = '__tvb_style';
                  st.textContent = ':focus { outline: 4px solid #ffd633 !important; outline-offset: 2px !important; } a:focus, button:focus, input:focus, select:focus, textarea:focus, [tabindex]:focus { box-shadow: 0 0 0 4px rgba(255,214,51,0.55) !important; }';
                  (document.head || document.documentElement).appendChild(st);
                }
              } catch (e) {}
              var selector = '[onclick]:not([tabindex]), [role="button"]:not([tabindex]), [role="link"]:not([tabindex]), [role="tab"]:not([tabindex]), [role="menuitem"]:not([tabindex])';
              function fix(root) {
                try {
                  var list = root.querySelectorAll ? root.querySelectorAll(selector) : [];
                  for (var i = 0; i < list.length; i++) {
                    if (list[i].hasAttribute && !list[i].hasAttribute('tabindex')) list[i].setAttribute('tabindex', '0');
                  }
                } catch (e) {}
              }
              fix(document);
              try {
                var obs = new MutationObserver(function (muts) {
                  for (var i = 0; i < muts.length; i++) {
                    var added = muts[i].addedNodes;
                    for (var j = 0; j < added.length; j++) {
                      if (added[j].nodeType === 1) fix(added[j]);
                    }
                  }
                });
                obs.observe(document.documentElement, { childList: true, subtree: true });
              } catch (e) {}
              // D-pad focus start: when nothing is focused yet, arrow keys pick the nearest focusable element
              // (after that Chromium's native spatial focus navigation takes over).
              var FOCUSABLE = 'a[href], area[href], button, input:not([type="hidden"]), select, textarea, [tabindex], [contenteditable="true"], [role="button"], [role="link"], [role="tab"], [role="menuitem"], [onclick]';
              function visibleRect(el) {
                try {
                  var r = el.getBoundingClientRect();
                  if (r.width <= 1 || r.height <= 1) return null;
                  if (r.bottom < 0 || r.top > window.innerHeight || r.right < 0 || r.left > window.innerWidth) return null;
                  var cs = window.getComputedStyle(el);
                  if (cs && (cs.visibility === 'hidden' || cs.display === 'none' || cs.opacity === '0')) return null;
                  return r;
                } catch (e) { return null; }
              }
              function pickFromNone(dx, dy) {
                var list = document.querySelectorAll(FOCUSABLE);
                var best = null;
                var bestScore = 1e18;
                for (var i = 0; i < list.length; i++) {
                  var el = list[i];
                  if (el.disabled) continue;
                  if (el.getAttribute && el.getAttribute('aria-hidden') === 'true') continue;
                  var r = visibleRect(el);
                  if (!r) continue;
                  var score;
                  if (dy > 0) score = r.top * 10000 + r.left;
                  else if (dy < 0) score = -r.bottom * 10000 + r.left;
                  else if (dx > 0) score = r.left * 10000 + r.top;
                  else score = -r.right * 10000 + r.top;
                  if (score < bestScore) { bestScore = score; best = el; }
                }
                if (!best) return false;
                try { best.focus({ preventScroll: true }); } catch (e) { try { best.focus(); } catch (e2) {} }
                try { best.scrollIntoView({ block: 'nearest', inline: 'nearest' }); } catch (e) {}
                return true;
              }
              document.addEventListener('keydown', function (ev) {
                var kc = ev.keyCode;
                var dx = 0;
                var dy = 0;
                if (kc === 37) dx = -1;
                else if (kc === 39) dx = 1;
                else if (kc === 38) dy = -1;
                else if (kc === 40) dy = 1;
                else return;
                var ae = document.activeElement;
                if (ae && ae !== document.body && ae !== document.documentElement) return;
                if (pickFromNone(dx, dy)) ev.preventDefault();
              }, true);
              document.addEventListener('keydown', function (ev) {
                var isEnter = ev.key === 'Enter' || ev.keyCode === 13;
                if (!isEnter) return;
                var el = document.activeElement;
                if (!el || !el.tagName) return;
                var tag = el.tagName.toUpperCase();
                if (tag === 'A' || tag === 'BUTTON' || tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;
                var role = (el.getAttribute && el.getAttribute('role')) || '';
                if ((el.hasAttribute && el.hasAttribute('onclick')) || /button|link|tab|menuitem/.test(role)) {
                  try { el.click(); ev.preventDefault(); ev.stopPropagation(); } catch (e) {}
                }
              }, true);
            })();
            """;

    static final String JS_MOUSE = """
            (function () {
              if (window.__tvb) return;
              var NS = window.__tvb = {};
              var st = { x: Math.floor(window.innerWidth / 2), y: Math.floor(window.innerHeight / 2), visible: false, last: null };

              function ensure() {
                var el = document.getElementById('__tvb_cursor');
                if (el) return el;
                el = document.createElement('div');
                el.id = '__tvb_cursor';
                el.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647;pointer-events:none;display:none;';
                var ring = document.createElement('div');
                ring.style.cssText = 'position:absolute;left:-21px;top:-21px;width:42px;height:42px;box-sizing:border-box;border-radius:50%;border:4px solid #ffd633;box-shadow:0 0 0 2px rgba(0,0,0,0.8), inset 0 0 0 2px rgba(0,0,0,0.8);';
                var dot = document.createElement('div');
                dot.style.cssText = 'position:absolute;left:-4px;top:-4px;width:8px;height:8px;border-radius:50%;background:#ffd633;box-shadow:0 0 0 2px rgba(0,0,0,0.8);';
                el.appendChild(ring);
                el.appendChild(dot);
                return el;
              }
              function render() {
                var el = ensure();
                if (!el.parentNode && document.documentElement) document.documentElement.appendChild(el);
                el.style.transform = 'translate(' + st.x + 'px,' + st.y + 'px)';
              }
              NS.show = function () {
                st.visible = true;
                if (!(st.x > 0 && st.x < window.innerWidth)) st.x = Math.floor(window.innerWidth / 2);
                if (!(st.y > 0 && st.y < window.innerHeight)) st.y = Math.floor(window.innerHeight / 2);
                var el = ensure();
                if (!el.parentNode && document.documentElement) document.documentElement.appendChild(el);
                el.style.display = 'block';
                render();
              };
              NS.hide = function () {
                st.visible = false;
                var el = document.getElementById('__tvb_cursor');
                if (el) el.style.display = 'none';
              };
              function edgeScroll(dx, dy) {
                var sx = Math.round(window.innerWidth * 0.14);
                var sy = Math.round(window.innerHeight * 0.14);
                try { window.scrollBy(dx * sx, dy * sy); } catch (e) {}
              }
              function hover() {
                var el = document.elementFromPoint(st.x, st.y);
                if (!el) return;
                try {
                  el.dispatchEvent(new MouseEvent('mousemove', { bubbles: true, cancelable: true, view: window, clientX: st.x, clientY: st.y }));
                } catch (e) {}
                if (el !== st.last) {
                  st.last = el;
                  try { el.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, cancelable: true, view: window, clientX: st.x, clientY: st.y })); } catch (e) {}
                  try { el.dispatchEvent(new MouseEvent('mouseenter', { bubbles: false, cancelable: true, view: window, clientX: st.x, clientY: st.y })); } catch (e) {}
                }
              }
              NS.move = function (dx, dy, rep) {
                if (!st.visible) NS.show();
                var base = Math.max(22, Math.min(window.innerWidth, window.innerHeight) * 0.062);
                var step = base * (1 + Math.min(rep || 0, 8) * 0.22);
                var maxX = window.innerWidth - 1;
                var maxY = window.innerHeight - 1;
                var nx = st.x + dx * step;
                var ny = st.y + dy * step;
                if (nx < 0) { if (dx < 0 && (rep || 0) >= 2) edgeScroll(-1, 0); nx = 0; }
                if (nx > maxX) { if (dx > 0 && (rep || 0) >= 2) edgeScroll(1, 0); nx = maxX; }
                if (ny < 0) { if (dy < 0 && (rep || 0) >= 2) edgeScroll(0, -1); ny = 0; }
                if (ny > maxY) { if (dy > 0 && (rep || 0) >= 2) edgeScroll(0, 1); ny = maxY; }
                st.x = nx;
                st.y = ny;
                render();
                hover();
              };
              NS.click = function () {
                var el = document.elementFromPoint(st.x, st.y);
                if (!el) return;
                var o = { bubbles: true, cancelable: true, view: window, clientX: st.x, clientY: st.y, button: 0, detail: 1 };
                function fire(type, extra) {
                  var d = {};
                  for (var k in o) d[k] = o[k];
                  if (extra) for (var k2 in extra) d[k2] = extra[k2];
                  try {
                    if (type.indexOf('pointer') === 0 && typeof PointerEvent === 'function') el.dispatchEvent(new PointerEvent(type, d));
                    else el.dispatchEvent(new MouseEvent(type, d));
                  } catch (e) {}
                }
                fire('pointerdown', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 1 });
                fire('mousedown', { buttons: 1 });
                try { el.focus({ preventScroll: true }); } catch (e) { try { el.focus(); } catch (e2) {} }
                fire('pointerup', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                fire('mouseup', { buttons: 0 });
                fire('click', { buttons: 0 });
              };
              window.addEventListener('resize', function () {
                st.x = Math.max(0, Math.min(st.x, window.innerWidth - 1));
                st.y = Math.max(0, Math.min(st.y, window.innerHeight - 1));
                render();
              });
            })();
            """;
}
