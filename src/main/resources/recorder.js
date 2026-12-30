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

  var TEXT_TAGS = {
    a: 1, button: 1, label: 1, p: 1, span: 1,
    h1: 1, h2: 1, h3: 1, h4: 1, h5: 1, h6: 1, li: 1, td: 1, th: 1, legend: 1
  };

  function quoteXPath(val) {
    if (val.indexOf("'") === -1) { return "'" + val + "'"; }
    if (val.indexOf('"') === -1) { return '"' + val + '"'; }
    return "concat('" + val.split("'").join("', \"'\", '") + "')";
  }

  function isUnique(xp, el) {
    try {
      var snap = document.evaluate(xp, document, null, XPathResult.ORDERED_NODE_SNAPSHOT_TYPE, null);
      return snap.snapshotLength === 1 && snap.snapshotItem(0) === el;
    } catch (e) {
      return false;
    }
  }

  function attr(el, name) {
    var v = el.getAttribute && el.getAttribute(name);
    return (v !== null && v !== '') ? v : null;
  }

  function normalizedText(el) {
    var txt = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
    return (txt && txt.length <= 50) ? txt : null;
  }

  function tagToken(el) {
    var tag = el.tagName.toLowerCase();
    var isForeign = el.namespaceURI && el.namespaceURI !== 'http://www.w3.org/1999/xhtml';
    return isForeign ? "*[local-name()='" + tag + "']" : tag;
  }

  function semanticXPath(el) {
    var tag = el.tagName.toLowerCase();
    var token = tagToken(el);
    var candidates = [];
    var add = function (xp) { candidates.push(xp); };
    var pred = function (k, v) { return '@' + k + '=' + quoteXPath(v); };

    var testAttrs = ['data-testid', 'data-test', 'data-cy', 'data-qa'];
    for (var i = 0; i < testAttrs.length; i++) {
      var tv = attr(el, testAttrs[i]);
      if (tv) { add('//' + token + '[' + pred(testAttrs[i], tv) + ']'); }
    }

    if (el.id) { add('//*[@id=' + quoteXPath(el.id) + ']'); }

    var type = attr(el, 'type');
    var name = attr(el, 'name');
    var val = (type === 'radio' || type === 'checkbox') ? attr(el, 'value') : null;
    var placeholder = attr(el, 'placeholder');
    var aria = attr(el, 'aria-label');
    var title = attr(el, 'title');
    var href = tag === 'a' ? attr(el, 'href') : null;
    if (href && (href === '#' || href.indexOf('javascript:') === 0)) { href = null; }
    var alt = tag === 'img' ? attr(el, 'alt') : null;
    var forAttr = tag === 'label' ? attr(el, 'for') : null;
    var allowText = !!TEXT_TAGS[tag] || (tag === 'div' && el.children.length === 0);
    var txt = allowText ? normalizedText(el) : null;

    if (type && name) {
      add('//' + token + '[' + pred('type', type) + ' and ' + pred('name', name) + ']');
      if (val) {
        add('//' + token + '[' + pred('type', type) + ' and ' + pred('name', name) + ' and ' + pred('value', val) + ']');
      }
    }
    if (name) { add('//' + token + '[' + pred('name', name) + ']'); }
    if (name && val) { add('//' + token + '[' + pred('name', name) + ' and ' + pred('value', val) + ']'); }
    if (type && placeholder) { add('//' + token + '[' + pred('type', type) + ' and ' + pred('placeholder', placeholder) + ']'); }
    if (placeholder) { add('//' + token + '[' + pred('placeholder', placeholder) + ']'); }
    if (aria) { add('//' + token + '[' + pred('aria-label', aria) + ']'); }
    if (title) { add('//' + token + '[' + pred('title', title) + ']'); }
    if (forAttr) { add('//' + token + '[' + pred('for', forAttr) + ']'); }
    if (href) { add('//' + token + '[' + pred('href', href) + ']'); }
    if (alt) { add('//' + token + '[' + pred('alt', alt) + ']'); }
    if (type && txt) { add('//' + token + '[' + pred('type', type) + ' and normalize-space()=' + quoteXPath(txt) + ']'); }
    if (type) { add('//' + token + '[' + pred('type', type) + ']'); }
    if (txt) { add('//' + token + '[normalize-space()=' + quoteXPath(txt) + ']'); }

    for (var j = 0; j < candidates.length; j++) {
      if (isUnique(candidates[j], el)) { return candidates[j]; }
    }
    return null;
  }

  // Build an XPath for an element. Prefers unique semantic attributes (test ids,
  // @id, @type/@name, @placeholder, @aria-label, short text); falls back to
  // positional indexes anchored on the nearest unique ancestor.
  function getXPath(el) {
    if (!el || el.nodeType !== 1) { return ''; }
    if (el === document.body) { return '/html/body'; }
    if (el === document.documentElement) { return '/html'; }

    var semantic = semanticXPath(el);
    if (semantic) { return semantic; }

    var ix = 1;
    var sib = el.previousElementSibling;
    while (sib) {
      if (sib.tagName === el.tagName) { ix++; }
      sib = sib.previousElementSibling;
    }
    var parent = el.parentElement;
    var prefix = parent ? getXPath(parent) : '';
    return prefix + '/' + tagToken(el) + '[' + ix + ']';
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
    if (!t || t.nodeType !== 1) { return; }
    if (isEditable(t)) { return; } // text fields captured on 'change' instead
    if (t.closest) {
      t = t.closest('button, a, [role="button"]') || t;
    }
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
