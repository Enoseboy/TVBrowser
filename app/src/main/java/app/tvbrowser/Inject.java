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
                  st.textContent = ':focus-visible { outline: 3px solid rgba(194,232,255,0.9) !important; outline-offset: 3px !important; }';
                  (document.head || document.documentElement).appendChild(st);
                }
              } catch (e) {}
              var selector = '[onclick]:not([tabindex]), [role="button"]:not([tabindex]), [role="link"]:not([tabindex]), [role="tab"]:not([tabindex]), [role="menuitem"]:not([tabindex]), [role="checkbox"]:not([tabindex]), [role="switch"]:not([tabindex]), [role="radio"]:not([tabindex]), [role="option"]:not([tabindex]), [role="menuitemcheckbox"]:not([tabindex]), [role="menuitemradio"]:not([tabindex]), [role="combobox"]:not([tabindex]), [role="textbox"]:not([tabindex]), [role="searchbox"]:not([tabindex]), summary:not([tabindex])';
              function fix(root) {
                try {
                  if (root.matches && root.matches(selector)) root.setAttribute('tabindex', '0');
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
              var FOCUSABLE = 'a[href], area[href], button, input:not([type="hidden"]), select, textarea, [tabindex], [contenteditable="true"], [role="button"], [role="link"], [role="tab"], [role="menuitem"], [role="checkbox"], [role="switch"], [role="radio"], [role="option"], [role="combobox"], [role="textbox"], [role="searchbox"], summary, [onclick]';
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
                var origin = window.__tvb_lastRect || null;
                var best = null;
                var bestScore = 1e18;
                for (var i = 0; i < list.length; i++) {
                  var el = list[i];
                  if (el.disabled) continue;
                  if (el.getAttribute && el.getAttribute('aria-hidden') === 'true') continue;
                  var r = visibleRect(el);
                  if (!r) continue;
                  var score;
                  if (origin) {
                    var ok = false;
                    var primary = 0;
                    var secondary = 0;
                    var ox = (origin.left + origin.right) / 2;
                    var oy = (origin.top + origin.bottom) / 2;
                    var cx = (r.left + r.right) / 2;
                    var cy = (r.top + r.bottom) / 2;
                    if (dy > 0) { ok = r.top >= origin.bottom - 6; primary = r.top - origin.bottom; secondary = Math.abs(cx - ox); }
                    else if (dy < 0) { ok = r.bottom <= origin.top + 6; primary = origin.top - r.bottom; secondary = Math.abs(cx - ox); }
                    else if (dx > 0) { ok = r.left >= origin.right - 6; primary = r.left - origin.right; secondary = Math.abs(cy - oy); }
                    else { ok = r.right <= origin.left + 6; primary = origin.left - r.right; secondary = Math.abs(cy - oy); }
                    if (!ok) continue;
                    if (primary < 0) primary = 0;
                    score = primary * 1000 + secondary;
                  } else {
                    if (dy > 0) score = r.top * 10000 + r.left;
                    else if (dy < 0) score = -r.bottom * 10000 + r.left;
                    else if (dx > 0) score = r.left * 10000 + r.top;
                    else score = -r.right * 10000 + r.top;
                  }
                  if (score < bestScore) { bestScore = score; best = el; }
                }
                if (!best && origin) {
                  window.__tvb_lastRect = null;
                  return pickFromNone(dx, dy);
                }
                if (!best) return false;
                try { best.focus({ preventScroll: true }); } catch (e) { try { best.focus(); } catch (e2) {} }
                try { best.scrollIntoView({ block: 'nearest', inline: 'nearest' }); } catch (e) {}
                return true;
              }
              document.addEventListener('keydown', function (ev) {
                if (ev.defaultPrevented) return;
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
              }, false);
              document.addEventListener('keydown', function (ev) {
                if (ev.defaultPrevented) return;
                var isEnter = ev.key === 'Enter' || ev.keyCode === 13;
                if (!isEnter) return;
                var el = document.activeElement;
                if (!el || !el.tagName) return;
                var tag = el.tagName.toUpperCase();
                if (tag === 'A' || tag === 'BUTTON' || tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;
                var role = (el.getAttribute && el.getAttribute('role')) || '';
                if (tag === 'SUMMARY') { try { el.click(); ev.preventDefault(); ev.stopPropagation(); } catch (e) {} return; }
                if ((el.hasAttribute && el.hasAttribute('onclick')) || /button|link|tab|menuitem|checkbox|switch|radio|option|combobox/.test(role)) {
                  try { el.click(); ev.preventDefault(); ev.stopPropagation(); } catch (e) {}
                }
              }, false);
            })();
            """;

    static final String JS_MOUSE = """
            (function () {
              if (window.__tvb) return;
              var NS = window.__tvb = {};
              var st = { x: Math.floor(window.innerWidth / 2), y: Math.floor(window.innerHeight / 2), visible: false,
                         last: null, lastDoc: null, lastWin: null, speed: 1, dragging: false, drag: null };

              function ensure() {
                var el = document.getElementById('__tvb_cursor');
                if (el) return el;
                el = document.createElement('div');
                el.id = '__tvb_cursor';
                el.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;z-index:2147483647;pointer-events:none;display:none;';
                var ring = document.createElement('div');
                ring.style.cssText = 'position:absolute;left:-21px;top:-21px;width:42px;height:42px;box-sizing:border-box;border-radius:50%;border:4px solid #ffffff;box-shadow:0 0 0 2px rgba(0,0,0,0.8), inset 0 0 0 2px rgba(0,0,0,0.8);';
                var dot = document.createElement('div');
                dot.style.cssText = 'position:absolute;left:-4px;top:-4px;width:8px;height:8px;border-radius:50%;background:#ffffff;box-shadow:0 0 0 2px rgba(0,0,0,0.8);';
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
                st.dragging = false;
                st.nativeDrag = false;
                st.drag = null;
                var el = document.getElementById('__tvb_cursor');
                if (el) el.style.display = 'none';
              };
              NS.setSpeed = function (v) { st.speed = (v > 0) ? v : 1; };

              // Element under the pointer; drills into same-origin iframes. cross=true when a cross-origin frame blocks us.
              function hitAt(x, y) {
                var win = window, doc = document, el = null, cx = x, cy = y, cross = false;
                for (var depth = 0; depth < 6; depth++) {
                  el = doc.elementFromPoint(cx, cy);
                  if (!el || !el.tagName) break;
                  var tag = el.tagName.toUpperCase();
                  if (tag === 'IFRAME' || tag === 'FRAME') {
                    var sub = null;
                    try { sub = el.contentDocument || (el.contentWindow && el.contentWindow.document); } catch (e) { sub = null; }
                    if (!sub) { cross = true; break; }
                    var r = el.getBoundingClientRect();
                    cx = cx - r.left - (el.clientLeft || 0);
                    cy = cy - r.top - (el.clientTop || 0);
                    doc = sub;
                    win = sub.defaultView || win;
                    continue;
                  }
                  break;
                }
                return { el: el, doc: doc, win: win, x: cx, y: cy, cross: cross };
              }

              function fire(hit, type, extra) {
                if (!hit || !hit.el) return;
                var o = { bubbles: true, cancelable: true, view: hit.win, clientX: hit.x, clientY: hit.y, button: 0, detail: 1 };
                if (extra) for (var k in extra) o[k] = extra[k];
                try {
                  if (type.indexOf('pointer') === 0 && typeof hit.win.PointerEvent === 'function') hit.el.dispatchEvent(new hit.win.PointerEvent(type, o));
                  else hit.el.dispatchEvent(new hit.win.MouseEvent(type, o));
                } catch (e) {}
              }

              function edgeScroll(dx, dy) {
                var sx = Math.round(window.innerWidth * 0.14);
                var sy = Math.round(window.innerHeight * 0.14);
                try { window.scrollBy(dx * sx, dy * sy); } catch (e) {}
              }

              function hover() {
                var hit = hitAt(st.x, st.y);
                if (!hit.el) return;
                var moved = (st.last !== hit.el || st.lastDoc !== hit.doc);
                if (moved && st.last) {
                  var prev = { el: st.last, doc: st.lastDoc, win: st.lastWin, x: st.x, y: st.y };
                  fire(prev, 'pointerout', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                  fire(prev, 'pointerleave', { bubbles: false, pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                  fire(prev, 'mouseout', { buttons: 0 });
                  fire(prev, 'mouseleave', { bubbles: false, buttons: 0 });
                }
                fire(hit, 'pointermove', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: st.dragging ? 1 : 0 });
                fire(hit, 'mousemove', { buttons: st.dragging ? 1 : 0 });
                if (moved) {
                  st.last = hit.el; st.lastDoc = hit.doc; st.lastWin = hit.win;
                  fire(hit, 'pointerover', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                  fire(hit, 'pointerenter', { bubbles: false, pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                  fire(hit, 'mouseover', { buttons: 0 });
                  fire(hit, 'mouseenter', { bubbles: false, buttons: 0 });
                }
              }

              NS.move = function (dx, dy, rep) {
                if (!st.visible) NS.show();
                var base = Math.max(22, Math.min(window.innerWidth, window.innerHeight) * 0.062) * (st.speed || 1);
                var step = base * (1 + Math.min(rep || 0, 8) * 0.22);
                var maxX = window.innerWidth - 1;
                var maxY = window.innerHeight - 1;
                var nx = st.x + dx * step;
                var ny = st.y + dy * step;
                if (!st.dragging) {
                  if (nx < 0) { if (dx < 0 && (rep || 0) >= 2) edgeScroll(-1, 0); nx = 0; }
                  if (nx > maxX) { if (dx > 0 && (rep || 0) >= 2) edgeScroll(1, 0); nx = maxX; }
                  if (ny < 0) { if (dy < 0 && (rep || 0) >= 2) edgeScroll(0, -1); ny = 0; }
                  if (ny > maxY) { if (dy > 0 && (rep || 0) >= 2) edgeScroll(0, 1); ny = maxY; }
                } else {
                  nx = Math.max(0, Math.min(nx, maxX));
                  ny = Math.max(0, Math.min(ny, maxY));
                }
                st.x = nx;
                st.y = ny;
                render();
                if (st.nativeDrag) {
                  if (window.TVBHost && window.TVBHost.touch) window.TVBHost.touch(2, st.x, st.y, window.innerWidth, window.innerHeight);
                  return;
                }
                if (st.dragging) dragMove(); else hover();
              };

              function dragMove() {
                var d = st.drag;
                if (!d || !d.el) return;
                var cur = hitAt(st.x, st.y);
                var hit = { el: d.el, doc: d.doc, win: d.win,
                            x: (cur.doc === d.doc) ? cur.x : st.x,
                            y: (cur.doc === d.doc) ? cur.y : st.y };
                fire(hit, 'pointermove', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 1 });
                fire(hit, 'mousemove', { buttons: 1 });
              }

              // Long-press OK: hold the mouse button down at the current pointer position (drag start).
              NS.down = function () {
                var hit = hitAt(st.x, st.y);
                if (!hit.el) return false;
                var nativeCtl = false;
                try { nativeCtl = !!(hit.el.matches && hit.el.matches('input[type="range"],input[type="color"],select,video,canvas')); } catch (e) {}
                if (hit.cross || nativeCtl) {
                  // Native controls / cross-origin frames ignore synthetic events: drag with real touch.
                  st.nativeDrag = true;
                  if (window.TVBHost && window.TVBHost.touch) window.TVBHost.touch(0, st.x, st.y, window.innerWidth, window.innerHeight);
                  return true;
                }
                st.dragging = true;
                st.drag = hit;
                fire(hit, 'pointerdown', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 1 });
                fire(hit, 'mousedown', { buttons: 1 });
                try { if (hit.el.focus) hit.el.focus({ preventScroll: true }); } catch (e) { try { hit.el.focus(); } catch (e2) {} }
                return true;
              };
              NS.up = function () {
                if (st.nativeDrag) {
                  st.nativeDrag = false;
                  if (window.TVBHost && window.TVBHost.touch) window.TVBHost.touch(1, st.x, st.y, window.innerWidth, window.innerHeight);
                  return true;
                }
                var d = st.drag;
                st.dragging = false;
                st.drag = null;
                if (!d || !d.el) return false;
                var cur = hitAt(st.x, st.y);
                var hit = { el: d.el, doc: d.doc, win: d.win,
                            x: (cur.doc === d.doc) ? cur.x : st.x,
                            y: (cur.doc === d.doc) ? cur.y : st.y };
                fire(hit, 'pointerup', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                fire(hit, 'mouseup', { buttons: 0 });
                hover();
                return true;
              };

              NS.click = function () {
                var hit = hitAt(st.x, st.y);
                if (!hit.el) return;
                if (window.TVBHost && window.TVBHost.tapAt) {
                  // Chromium receives a real touch; native controls, canvas and videos can require trusted input.
                  window.TVBHost.tapAt(st.x, st.y, window.innerWidth, window.innerHeight);
                  return;
                }
                fire(hit, 'pointerdown', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 1 });
                fire(hit, 'mousedown', { buttons: 1 });
                try { if (hit.el.focus) hit.el.focus({ preventScroll: true }); } catch (e) { try { hit.el.focus(); } catch (e2) {} }
                fire(hit, 'pointerup', { pointerId: 1, pointerType: 'mouse', isPrimary: true, buttons: 0 });
                fire(hit, 'mouseup', { buttons: 0 });
                fire(hit, 'click', { buttons: 0 });
              };

              window.addEventListener('resize', function () {
                st.x = Math.max(0, Math.min(st.x, window.innerWidth - 1));
                st.y = Math.max(0, Math.min(st.y, window.innerHeight - 1));
                render();
              });
            })();
            """;

    /** Inspects document.activeElement (drilling into same-origin iframes); returns JSON {kind,hint,value} for text-like fields. */
    static final String JS_ACTIVE_INPUT = """
            (function () {
              try {
                var a = document.activeElement;
                var guard = 0;
                while (a && a.tagName && a.tagName.toUpperCase() === 'IFRAME' && guard < 4) {
                  var d = null;
                  try { d = a.contentDocument; } catch (e) { d = null; }
                  if (!d || !d.activeElement) break;
                  a = d.activeElement;
                  guard++;
                }
                if (!a) return '';
                var tag = (a.tagName || '').toUpperCase();
                var kind = '';
                if (tag === 'INPUT') {
                  var ty = (a.getAttribute('type') || 'text').toLowerCase();
                  if (ty === 'checkbox' || ty === 'radio' || ty === 'button' || ty === 'submit' || ty === 'reset'
                      || ty === 'file' || ty === 'image' || ty === 'hidden' || ty === 'range' || ty === 'color'
                      || ty === 'date' || ty === 'time' || ty === 'month' || ty === 'week' || ty === 'datetime-local') return '';
                  var im = (a.getAttribute('inputmode') || '').toLowerCase();
                  kind = (ty === 'number' || ty === 'tel' || im === 'numeric' || im === 'tel'
                      || im === 'decimal' || im === 'digits') ? 'num' : 'text';
                } else if (tag === 'TEXTAREA') {
                  kind = 'text';
                } else if (a.isContentEditable) {
                  kind = 'text';
                } else {
                  return '';
                }
                window.__tvb_input = a;
                var hint = a.getAttribute('placeholder') || a.getAttribute('aria-label') || a.getAttribute('name') || '';
                var val = ('value' in a && a.value != null) ? String(a.value) : (a.textContent || '');
                return JSON.stringify({ kind: kind, hint: hint, value: val });
              } catch (e) { return ''; }
            })()
            """;

    /** JS that writes the given text into the captured input, React/Vue friendly (native value setter + input/change events). */
    static String jsSetInputValue(String text) {
        String quoted;
        try {
            quoted = org.json.JSONObject.quote(text == null ? "" : text);
        } catch (Exception e) {
            quoted = "\"\"";
        }
        return "(function () {"
                + "var e = window.__tvb_input; if (!e) return false;"
                + "try {"
                + "var v = " + quoted + ";"
                + "if (e.isContentEditable && !('value' in e)) { e.textContent = v; }"
                + "else {"
                + "var tag = (e.tagName || '').toUpperCase();"
                + "var proto = tag === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;"
                + "var desc = Object.getOwnPropertyDescriptor(proto, 'value');"
                + "if (desc && desc.set) desc.set.call(e, v); else e.value = v;"
                + "}"
                + "e.dispatchEvent(new Event('input', { bubbles: true }));"
                + "e.dispatchEvent(new Event('change', { bubbles: true }));"
                + "window.__tvb_lastRect = (window.__tvbRectOf ? window.__tvbRectOf(e) : null);"
                + "try { e.blur(); } catch (err2) {}"
                + "return true;"
                + "} catch (err) { return false; }"
                + "})()";
    }

    /** Remembers the edited field's box (for "next field" D-pad picking) and blurs it, so arrow keys navigate again. */
    static final String JS_BLUR_INPUT = """
            (function () {
              try {
                if (!window.__tvbRectOf) {
                  window.__tvbRectOf = function (e) {
                    var r = e.getBoundingClientRect();
                    return { left: r.left, top: r.top, right: r.right, bottom: r.bottom };
                  };
                }
                var e = window.__tvb_input;
                if (!e) return false;
                window.__tvb_lastRect = window.__tvbRectOf(e);
                try { e.blur(); } catch (err) {}
                return true;
              } catch (err2) { return false; }
            })()
            """;

    /** Reports text-input focus to the app (window.TVBHost.onInputFocus) so our own keypad can be shown on TV. */
    static final String JS_INPUT_HOOK = """
            (function () {
              if (window.__tvbInputHook) return;
              window.__tvbInputHook = true;
              function report(el) {
                try {
                  if (!el || !el.tagName) return;
                  var tag = el.tagName.toUpperCase();
                  var kind = '';
                  if (tag === 'INPUT') {
                    var ty = (el.getAttribute('type') || 'text').toLowerCase();
                    if (ty === 'checkbox' || ty === 'radio' || ty === 'button' || ty === 'submit' || ty === 'reset'
                        || ty === 'file' || ty === 'image' || ty === 'hidden' || ty === 'range' || ty === 'color'
                        || ty === 'date' || ty === 'time' || ty === 'month' || ty === 'week' || ty === 'datetime-local') return;
                    var im = (el.getAttribute('inputmode') || '').toLowerCase();
                    kind = (ty === 'number' || ty === 'tel' || im === 'numeric' || im === 'tel'
                        || im === 'decimal' || im === 'digits') ? 'num' : 'text';
                  } else if (tag === 'TEXTAREA' || el.isContentEditable) {
                    kind = 'text';
                  } else {
                    return;
                  }
                  window.__tvb_input = el;
                  if (!window.TVBHost || !window.TVBHost.onInputFocus) return;
                  var hint = el.getAttribute('placeholder') || el.getAttribute('aria-label') || el.getAttribute('name') || '';
                  var val = ('value' in el && el.value != null) ? String(el.value) : (el.textContent || '');
                  window.TVBHost.onInputFocus(kind, hint, val);
                } catch (e) {}
              }
              function hookDoc(doc) {
                try {
                  if (!doc || doc.__tvbHooked) return;
                  doc.__tvbHooked = true;
                  doc.addEventListener('focusin', function (ev) {
                    try {
                      var el = ev.target;
                      if (window.__tvbSuppressInputUntil && Date.now() < window.__tvbSuppressInputUntil) {
                        try { setTimeout(function () { try { el.blur(); } catch (e2) {} }, 0); } catch (e3) {}
                        return;
                      }
                      report(el);
                    } catch (e) {}
                  }, true);
                } catch (e) {}
              }
              window.__tvbScanFrames = function () {
                hookDoc(document);
                try {
                  var frames = document.querySelectorAll('iframe, frame');
                  for (var i = 0; i < frames.length; i++) {
                    try { if (frames[i].contentDocument) hookDoc(frames[i].contentDocument); } catch (e) {}
                  }
                } catch (e) {}
              };
              window.__tvbScanFrames();
            })();
            """;

    /** Night mode (CSS invert filter), page zoom and the reader-mode overlay. */
    static final String JS_EXTRAS = """
            (function () {
              if (window.__tvbExtras) return;
              window.__tvbExtras = true;

              window.__tvbDark = function (on) {
                var st = document.getElementById('__tvb_dark_css');
                if (on) {
                  if (!st) {
                    st = document.createElement('style');
                    st.id = '__tvb_dark_css';
                    st.textContent = 'html{filter:invert(1) hue-rotate(180deg) !important;background:#fff !important;}'
                      + 'img,video,canvas,iframe,picture,svg,[style*="background-image"]{filter:invert(1) hue-rotate(180deg) !important;}';
                    (document.head || document.documentElement).appendChild(st);
                  }
                } else if (st && st.parentNode) {
                  st.parentNode.removeChild(st);
                }
                var rd = document.getElementById('__tvb_reader');
                if (rd) rd.style.filter = on ? 'invert(1) hue-rotate(180deg)' : '';
                return !!on;
              };

              window.__tvbZoom = function (f) {
                try {
                  var v = (f && f !== 1) ? String(f) : '';
                  if (document.body) document.body.style.zoom = v;
                } catch (e) {}
                return f;
              };

              function escHtml(s) {
                return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
              }

              window.__tvbReader = {
                active: function () { return !!document.getElementById('__tvb_reader'); },
                off: function () {
                  var o = document.getElementById('__tvb_reader');
                  if (o && o.parentNode) o.parentNode.removeChild(o);
                  if (window.TVBHost && window.TVBHost.onReaderExit) { try { window.TVBHost.onReaderExit(); } catch (e) {} }
                  return false;
                },
                on: function () {
                  try {
                    var old = document.getElementById('__tvb_reader');
                    if (old && old.parentNode) old.parentNode.removeChild(old);
                    function textScore(el) {
                      var ps = el.querySelectorAll('p, h1, h2, h3, li, blockquote, pre');
                      var s = 0;
                      for (var i = 0; i < ps.length; i++) {
                        var t = (ps[i].innerText || ps[i].textContent || '').trim();
                        if (t.length >= 12) s += t.length;
                      }
                      return s;
                    }
                    var best = null, bestScore = 0;
                    var cands = document.querySelectorAll('article, main, [role="main"], .article, .content, .post, .entry-content, .rich_media_content, #content, #article');
                    for (var i = 0; i < cands.length; i++) {
                      var sc = textScore(cands[i]);
                      if (sc > bestScore) { bestScore = sc; best = cands[i]; }
                    }
                    if (!best || bestScore < 200) {
                      var divs = document.querySelectorAll('div, section');
                      var lim = Math.min(divs.length, 1200);
                      for (var j = 0; j < lim; j++) {
                        var el = divs[j];
                        var pc = el.getElementsByTagName('p').length;
                        if (pc < 2) continue;
                        var sc2 = textScore(el) - pc * 15;
                        if (sc2 > bestScore) { bestScore = sc2; best = el; }
                      }
                    }
                    var root = best || document.body;
                    var blocks = root.querySelectorAll('h1, h2, h3, h4, p, li, blockquote, pre, img');
                    var html = '';
                    var count = 0;
                    for (var k = 0; k < blocks.length; k++) {
                      var b = blocks[k];
                      var tag = b.tagName.toLowerCase();
                      if (tag === 'img') {
                        if (b.src && b.naturalWidth >= 150) html += '<p><img src="' + escHtml(b.src) + '" style="max-width:100%;height:auto;border-radius:8px"></p>';
                        continue;
                      }
                      var txt = (b.innerText || b.textContent || '').trim();
                      if (txt.length < 2) continue;
                      if (txt.length > 3000) txt = txt.slice(0, 3000) + '…';
                      if (tag === 'h1' || tag === 'h2' || tag === 'h3' || tag === 'h4') html += '<h2>' + escHtml(txt) + '</h2>';
                      else if (tag === 'li') html += '<p>• ' + escHtml(txt) + '</p>';
                      else if (tag === 'blockquote') html += '<blockquote>' + escHtml(txt) + '</blockquote>';
                      else if (tag === 'pre') html += '<pre>' + escHtml(txt) + '</pre>';
                      else html += '<p>' + escHtml(txt) + '</p>';
                      count++;
                    }
                    if (count < 3) {
                      var bodyText = (document.body.innerText || '').trim();
                      if (bodyText.length < 40) return 0;
                      html = '';
                      count = 0;
                      var parts = bodyText.split('\\n');
                      for (var p = 0; p < parts.length && count < 400; p++) {
                        var line = parts[p].trim();
                        if (line.length < 2) continue;
                        html += '<p>' + escHtml(line) + '</p>';
                        count++;
                      }
                    }
                    var title = (document.title || '').trim();
                    var overlay = document.createElement('div');
                    overlay.id = '__tvb_reader';
                    overlay.tabIndex = 0;
                    overlay.style.cssText = 'position:fixed;left:0;top:0;right:0;bottom:0;z-index:2147483646;background:#0b0b0d;color:#f5f5f7;overflow-y:auto;outline:none !important;box-shadow:none !important;padding:28px 32px 90px;box-sizing:border-box;font-family:-apple-system,"SF Pro Display","Helvetica Neue","PingFang SC",sans-serif;';
                    overlay.innerHTML =
                      '<style>#__tvb_reader h2{font-size:1.05em;color:#f5f5f7;margin:26px 0 10px;line-height:1.4;font-weight:700}'
                      + '#__tvb_reader blockquote{border-left:4px solid rgba(255,255,255,.35);margin:14px 0;padding:6px 16px;color:#c7c7cc}'
                      + '#__tvb_reader pre{white-space:pre-wrap;background:rgba(255,255,255,.08);padding:12px 14px;border-radius:12px;font-size:0.8em}'
                      + '#__tvb_reader p{margin:0 0 18px}#__tvb_reader img{max-width:100%;border-radius:12px}'
                      + '#__tvb_reader a.rbtn{display:inline-block;color:#f5f5f7;background:rgba(255,255,255,.14);text-decoration:none;font-size:16px;padding:8px 16px;border-radius:999px;margin-left:10px}'
                      + '</style>'
                      + '<div style="max-width:860px;margin:0 auto">'
                      + '<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:18px">'
                      + '<span style="color:#98989f;font-weight:600;font-size:16px;letter-spacing:0.08em">阅读模式</span>'
                      + '<span><a id="__tvb_reader_minus" class="rbtn" href="javascript:void(0)">A-</a>'
                      + '<a id="__tvb_reader_plus" class="rbtn" href="javascript:void(0)">A+</a>'
                      + '<a id="__tvb_reader_exit" class="rbtn" href="javascript:void(0)">退出（返回键）</a></span>'
                      + '</div>'
                      + '<div style="font-size:28px;font-weight:700;color:#f5f5f7;line-height:1.4;margin-bottom:20px">' + escHtml(title || '阅读模式') + '</div>'
                      + '<div id="__tvb_reader_body" style="font-size:22px;line-height:1.9;color:#e5e5ea">' + html + '</div>'
                      + '</div>';
                    document.documentElement.appendChild(overlay);
                    if (document.getElementById('__tvb_dark_css')) overlay.style.filter = 'invert(1) hue-rotate(180deg)';
                    var bodyEl = document.getElementById('__tvb_reader_body');
                    var fs = 22;
                    var setFs = function (v) {
                      fs = Math.max(16, Math.min(40, v));
                      if (bodyEl) bodyEl.style.fontSize = fs + 'px';
                    };
                    var ex = document.getElementById('__tvb_reader_exit');
                    if (ex) ex.addEventListener('click', function (ev) { ev.preventDefault(); window.__tvbReader.off(); });
                    var pm = document.getElementById('__tvb_reader_minus');
                    if (pm) pm.addEventListener('click', function (ev) { ev.preventDefault(); setFs(fs - 3); });
                    var pp = document.getElementById('__tvb_reader_plus');
                    if (pp) pp.addEventListener('click', function (ev) { ev.preventDefault(); setFs(fs + 3); });
                    if (!window.__tvbReaderKeys) {
                      window.__tvbReaderKeys = true;
                      document.addEventListener('keydown', function (ev) {
                        var o = document.getElementById('__tvb_reader');
                        if (!o) return;
                        var k = ev.keyCode;
                        var ex = document.getElementById('__tvb_reader_exit');
                        if (k === 40 || k === 34) {
                          if (document.activeElement === ex) { try { o.focus(); } catch (e) {} }
                          o.scrollTop += o.clientHeight * 0.8;
                          ev.preventDefault(); ev.stopPropagation();
                        } else if (k === 38 || k === 33) {
                          if (o.scrollTop <= 0 && ex) { try { ex.focus(); } catch (e) {} }
                          else o.scrollTop -= o.clientHeight * 0.8;
                          ev.preventDefault(); ev.stopPropagation();
                        }
                      }, true);
                    }
                    overlay.focus();
                    return count;
                  } catch (e) { return 0; }
                }
              };
            })();
            """;

    static String jsZoom(float f) {
        return "(function(){try{var v=" + (f == 1f ? "''" : "'" + f + "'") + ";if(document.body)document.body.style.zoom=v;}catch(e){}})()";
    }
}
