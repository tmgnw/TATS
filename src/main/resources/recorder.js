/*
 * Injected into the page being recorded. Idempotent: safe to inject many times
 * (e.g. re-injected after every navigation). It installs capture-phase listeners
 * that record user actions into window.__recorder.events, which the Java side
 * drains periodically via executeScript.
 */
(function () {
  if (window.__recorderInstalled) { return; }
  window.__recorderInstalled = true;
  if (!window.__recorder) { window.__recorder = { events: [] }; }

  // Build an XPath for an element. Prefers @id (stable & short); otherwise walks
  // up the tree using positional indexes, anchoring on the nearest ancestor id.
  function getXPath(el) {
    if (!el || el.nodeType !== 1) { return ''; }
    if (el.id) { return '//*[@id="' + el.id + '"]'; }
    if (el === document.body) { return '/html/body'; }
    if (el === document.documentElement) { return '/html'; }
    var ix = 1;
    var sib = el.previousElementSibling;
    while (sib) {
      if (sib.tagName === el.tagName) { ix++; }
      sib = sib.previousElementSibling;
    }
    var parent = el.parentElement;
    var prefix = parent ? getXPath(parent) : '';
    return prefix + '/' + el.tagName.toLowerCase() + '[' + ix + ']';
  }

  // A short human-readable description, shown in the steps table.
  function labelFor(el) {
    var txt = (el.innerText || el.textContent || '').trim();
    if (txt && txt.length > 0 && txt.length <= 40) { return txt; }
    if (el.getAttribute && el.getAttribute('placeholder')) { return el.getAttribute('placeholder'); }
    if (el.name) { return el.name; }
    if (el.id) { return el.id; }
    return el.tagName ? el.tagName.toLowerCase() : '';
  }

  // Text-entry elements are recorded on 'change' (final value), not 'click'.
  function isEditable(el) {
    var tag = (el.tagName || '').toLowerCase();
    if (tag === 'textarea' || tag === 'select') { return true; }
    if (tag === 'input') {
      var ty = (el.type || 'text').toLowerCase();
      return !(ty === 'checkbox' || ty === 'radio' || ty === 'button' ||
               ty === 'submit' || ty === 'reset' || ty === 'file');
    }
    return false;
  }

  function push(action, xpath, value, label) {
    try {
      window.__recorder.events.push({
        action: action,
        xpath: xpath,
        value: value || '',
        label: label || ''
      });
    } catch (e) { /* ignore */ }
  }

  document.addEventListener('click', function (e) {
    var t = e.target;
    if (!t) { return; }
    if (isEditable(t)) { return; } // text fields captured on 'change' instead
    push('CLICK', getXPath(t), '', labelFor(t));
  }, true);

  document.addEventListener('change', function (e) {
    var t = e.target;
    if (!t) { return; }
    var tag = (t.tagName || '').toLowerCase();
    if (tag === 'select') {
      push('SELECT', getXPath(t), t.value, labelFor(t));
    } else if (tag === 'input' || tag === 'textarea') {
      var ty = (t.type || 'text').toLowerCase();
      if (ty === 'checkbox' || ty === 'radio') { return; } // covered by click
      push('SET_TEXT', getXPath(t), t.value, labelFor(t));
    }
  }, true);
})();
