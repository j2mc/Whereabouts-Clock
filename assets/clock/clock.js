(function () {
  'use strict';

  // ---- Options from the plugin (scalar values in the URL fragment) ----------------------------------------
  var o = {};
  try { o = JSON.parse(decodeURIComponent(location.hash.slice(1) || '%7B%7D')) || {}; } catch (_) { o = {}; }
  function str(v, d) { return typeof v === 'string' ? v : d; }
  function int(v, d) { return typeof v === 'number' && isFinite(v) ? Math.round(v) : d; }
  function hex(v, d) { return typeof v === 'string' && /^#[0-9a-fA-F]{6}$/.test(v) ? v : d; }

  var theme = o.theme === 'midnight' ? 'midnight' : 'antique';
  var slots = [];
  for (var i = 0, n = Math.min(int(o.slotCount, 0), 12); i < n; i++) slots.push(str(o['slot' + i], ''));
  if (!slots.length) slots = ['Home', 'Work', 'School', 'Travelling', 'Lost', 'Mortal peril'];
  var perilSlot = int(o.perilSlot, -1);
  var peril = o.peril === true;
  var people = [];
  for (var h = 0, m = Math.min(int(o.handCount, 0), 9); h < m; h++) {
    people.push({ name: str(o['hand' + h + 'Name'], ''), color: hex(o['hand' + h + 'Color'], '#7A1F2B'), slot: int(o['hand' + h + 'Slot'], -1) });
  }
  document.documentElement.style.setProperty('--background', hex(o.background, '#0E0B08'));

  var SVG = 'http://www.w3.org/2000/svg';
  var N = slots.length, SEG = 360 / N;
  function el(name, attrs, parent) {
    var node = document.createElementNS(SVG, name);
    for (var k in attrs) node.setAttribute(k, attrs[k]);
    if (parent) parent.appendChild(node);
    return node;
  }
  function rad(deg) { return (deg - 90) * Math.PI / 180; } // 0 degrees is twelve o'clock, clockwise.
  function pt(deg, r) { return [Math.cos(rad(deg)) * r, Math.sin(rad(deg)) * r]; }
  function f(x) { return Math.round(x * 100) / 100; }
  function arc(r, a0, a1, clockwise) {
    var p0 = pt(clockwise ? a0 : a1, r), p1 = pt(clockwise ? a1 : a0, r);
    var large = Math.abs(a1 - a0) > 180 ? 1 : 0;
    return 'M' + f(p0[0]) + ' ' + f(p0[1]) + ' A' + r + ' ' + r + ' 0 ' + large + ' ' + (clockwise ? 1 : 0) + ' ' + f(p1[0]) + ' ' + f(p1[1]);
  }
  function seeded(seed) { return function () { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; }; }

  var palette = theme === 'midnight'
    ? { face0: '#1C2747', face1: '#0B1124', ink: '#E9CF86', rule: 'rgba(233,207,134,0.55)', band: 'rgba(233,207,134,0.07)', inner: 'rgba(233,207,134,0.35)', plaque: '#E9CF86' }
    : { face0: '#F6EBCB', face1: '#CDB27A', ink: '#3A2412', rule: 'rgba(58,36,18,0.55)', band: 'rgba(120,70,20,0.08)', inner: 'rgba(58,36,18,0.35)', plaque: '#4A2E14' };

  // ---- The face: drawn once, never repainted -----------------------------------------------------------
  var face = document.getElementById('face');
  var defs = el('defs', {}, face);
  defs.innerHTML =
    '<radialGradient id="wood" cx="0.42" cy="0.35" r="0.75">' +
      '<stop offset="0" stop-color="#6B3F22"/><stop offset="0.55" stop-color="#3E2312"/><stop offset="1" stop-color="#1E0F06"/></radialGradient>' +
    '<linearGradient id="brass" x1="0" y1="0" x2="1" y2="1">' +
      '<stop offset="0" stop-color="#FFF0B8"/><stop offset="0.22" stop-color="#E2B95A"/><stop offset="0.5" stop-color="#8E6421"/>' +
      '<stop offset="0.75" stop-color="#E8C66A"/><stop offset="1" stop-color="#7A5418"/></linearGradient>' +
    '<radialGradient id="dial" cx="0.45" cy="0.4" r="0.7">' +
      '<stop offset="0" stop-color="' + palette.face0 + '"/><stop offset="1" stop-color="' + palette.face1 + '"/></radialGradient>' +
    '<radialGradient id="vignette" cx="0.5" cy="0.5" r="0.5">' +
      '<stop offset="0.7" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity="0.35"/></radialGradient>' +
    '<radialGradient id="glass" cx="0.3" cy="0.22" r="0.65">' +
      '<stop offset="0" stop-color="#fff" stop-opacity="0.18"/><stop offset="0.45" stop-color="#fff" stop-opacity="0.03"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>' +
    '<filter id="paper" x="-5%" y="-5%" width="110%" height="110%">' +
      '<feTurbulence type="fractalNoise" baseFrequency="0.012 0.02" numOctaves="4" seed="7" result="n"/>' +
      '<feColorMatrix in="n" type="matrix" values="0 0 0 0 0.35  0 0 0 0 0.22  0 0 0 0 0.08  0 0 0 0.55 -0.12" result="stain"/>' +
      '<feComposite in="stain" in2="SourceGraphic" operator="in" result="s"/>' +
      '<feMerge><feMergeNode in="SourceGraphic"/><feMergeNode in="s"/></feMerge></filter>' +
    '<radialGradient id="perilglow" cx="0.5" cy="0.5" r="0.5">' +
      '<stop offset="0" stop-color="#FF3B2F" stop-opacity="0.9"/><stop offset="1" stop-color="#FF3B2F" stop-opacity="0"/></radialGradient>';

  // Case, bezel and dial.
  el('circle', { r: 496, fill: 'url(#wood)' }, face);
  el('circle', { r: 490, fill: 'none', stroke: 'rgba(255,220,170,0.12)', 'stroke-width': 3 }, face);
  el('circle', { r: 466, fill: 'url(#brass)' }, face);
  el('circle', { r: 466, fill: 'none', stroke: '#4A300C', 'stroke-width': 2 }, face);
  el('circle', { r: 452, fill: 'url(#dial)', filter: theme === 'antique' ? 'url(#paper)' : '' , stroke: '#5A3A10', 'stroke-width': 3 }, face);
  // Brass studs on the bezel.
  for (var s = 0; s < 48; s++) {
    var sp = pt(s * 7.5, 459);
    el('circle', { cx: f(sp[0]), cy: f(sp[1]), r: s % 4 === 0 ? 3.6 : 2, fill: s % 4 === 0 ? '#FFF3C4' : '#5A3A10', opacity: 0.85 }, face);
  }

  if (theme === 'midnight') {
    var rnd = seeded(42), stars = el('g', { fill: '#F5E6B8' }, face);
    for (var t = 0; t < 140; t++) {
      var sa = rnd() * 360, sr = Math.sqrt(rnd()) * 340;
      var q = pt(sa, sr);
      el('circle', { cx: f(q[0]), cy: f(q[1]), r: f(0.6 + rnd() * 1.6), opacity: f(0.25 + rnd() * 0.6) }, stars);
    }
  }

  // The band of locations.
  var R_OUT = 440, R_IN = 352, R_TEXT = 398;
  el('circle', { r: (R_OUT + R_IN) / 2, fill: 'none', stroke: palette.band, 'stroke-width': R_OUT - R_IN }, face);
  el('circle', { r: R_OUT, fill: 'none', stroke: palette.rule, 'stroke-width': 2.5 }, face);
  el('circle', { r: R_OUT - 7, fill: 'none', stroke: palette.rule, 'stroke-width': 1 }, face);
  el('circle', { r: R_IN, fill: 'none', stroke: palette.rule, 'stroke-width': 2.5 }, face);
  el('circle', { r: R_IN + 7, fill: 'none', stroke: palette.rule, 'stroke-width': 1 }, face);

  var perilGlow = null;
  if (perilSlot >= 0 && perilSlot < N) {
    var pc = perilSlot * SEG;
    perilGlow = el('path', {
      d: arc(R_OUT, pc - SEG / 2, pc + SEG / 2, true) + ' L' + pt(pc + SEG / 2, R_IN).map(f).join(' ') + ' ' +
         arc(R_IN, pc - SEG / 2, pc + SEG / 2, false).replace(/^M[^A]*/, '') + ' Z',
      fill: '#C8261C', opacity: peril ? 0.5 : 0.12, 'class': peril ? 'peril-glow' : ''
    }, face);
  }

  var labels = el('g', { 'class': 'label', fill: palette.ink, 'text-anchor': 'middle' }, face);
  slots.forEach(function (label, i) {
    var c = i * SEG, a0 = c - SEG / 2, a1 = c + SEG / 2;
    // Dividers with a little diamond in the band.
    var d0 = pt(a0, R_IN + 7), d1 = pt(a0, R_OUT - 7), dm = pt(a0, R_OUT + 8);
    el('line', { x1: f(d0[0]), y1: f(d0[1]), x2: f(d1[0]), y2: f(d1[1]), stroke: palette.rule, 'stroke-width': 2 }, face);
    el('path', { d: 'M0 -7 L5 0 L0 7 L-5 0 Z', fill: '#FFF0B8', stroke: '#5A3A10', 'stroke-width': 1,
      transform: 'translate(' + f(dm[0]) + ' ' + f(dm[1]) + ') rotate(' + f(a0) + ')' }, face);

    var bottom = c > 90.01 && c < 269.99;
    var id = 'slotpath' + i;
    el('path', { id: id, d: arc(R_TEXT, a0 + 1, a1 - 1, !bottom), fill: 'none' }, defs);
    var arcLength = 2 * Math.PI * R_TEXT * (SEG - 2) / 360;
    var size = Math.max(18, Math.min(46, arcLength * 0.86 / Math.max(1, label.length * 0.66)));
    var text = el('text', { 'font-size': f(size), 'letter-spacing': f(size * 0.08), 'dominant-baseline': 'central' }, labels);
    if (i === perilSlot) text.setAttribute('fill', peril ? '#FFE7C2' : theme === 'midnight' ? '#FF7A6B' : '#8E1B12');
    var tp = el('textPath', { href: '#' + id, startOffset: '50%' }, text);
    tp.setAttributeNS('http://www.w3.org/1999/xlink', 'xlink:href', '#' + id);
    tp.textContent = label;
    if (label.length * size * 0.66 > arcLength) { text.setAttribute('textLength', f(arcLength * 0.96)); text.setAttribute('lengthAdjust', 'spacingAndGlyphs'); }
  });

  // Inner ornament: a ring of small stars and a fine guilloche of circles.
  el('circle', { r: 320, fill: 'none', stroke: palette.inner, 'stroke-width': 1.2, 'stroke-dasharray': '2 6' }, face);
  var orn = el('g', { fill: 'none', stroke: palette.inner, 'stroke-width': 0.9 }, face);
  for (var g = 0; g < 24; g++) {
    var gc = pt(g * 15, 70);
    el('circle', { cx: f(gc[0]), cy: f(gc[1]), r: 70 }, orn);
  }
  for (var k2 = 0; k2 < N; k2++) {
    var st = pt(k2 * SEG, 336);
    el('path', { d: 'M0 -9 L2.4 -2.4 L9 0 L2.4 2.4 L0 9 L-2.4 2.4 L-9 0 L-2.4 -2.4 Z', fill: palette.ink, opacity: 0.75,
      transform: 'translate(' + f(st[0]) + ' ' + f(st[1]) + ')' }, face);
  }

  var title = str(o.title, '').trim();
  if (title) {
    var tsize = Math.max(20, Math.min(40, 360 / Math.max(1, title.length * 0.52)));
    var pl = el('text', { y: 230, 'text-anchor': 'middle', 'font-size': f(tsize), fill: palette.plaque, 'font-style': 'italic',
      'font-family': 'Crimson, "Noto Serif", Georgia, serif', 'letter-spacing': f(tsize * 0.04) }, face);
    pl.textContent = title;
    el('path', { d: 'M-90 262 Q0 250 90 262 M-30 268 Q0 262 30 268', fill: 'none', stroke: palette.plaque, 'stroke-width': 1.6, opacity: 0.7 }, face);
  }

  el('circle', { r: 452, fill: 'url(#vignette)' }, face);

  // ---- Hands: their own layer, redrawn while they move ---------------------------------------------------
  var layer = document.getElementById('hands');
  var hdefs = el('defs', {}, layer);
  hdefs.innerHTML =
    '<linearGradient id="gold" x1="0" y1="0" x2="1" y2="0">' +
      '<stop offset="0" stop-color="#7A5418"/><stop offset="0.35" stop-color="#FFE9A6"/><stop offset="0.6" stop-color="#D9A84A"/><stop offset="1" stop-color="#6E4A12"/></linearGradient>' +
    '<filter id="handshadow" x="-50%" y="-20%" width="200%" height="140%"><feDropShadow dx="6" dy="9" stdDeviation="5" flood-color="#000" flood-opacity="0.45"/></filter>';

  // A gear turning slowly behind the hands, through a window in the dial.
  var gearRing = el('g', {}, layer);
  el('circle', { r: 96, fill: theme === 'midnight' ? '#070A14' : '#2A1A0C', stroke: 'url(#brass)', 'stroke-width': 6 }, gearRing);
  var gear = el('g', {}, gearRing);
  (function () {
    var d = '', teeth = 18;
    for (var t = 0; t < teeth; t++) {
      var a = t * 360 / teeth;
      [[a - 5, 72], [a - 3, 84], [a + 3, 84], [a + 5, 72], [a + 15, 72]].forEach(function (p, j) {
        var q = pt(p[0], p[1]); d += (t === 0 && j === 0 ? 'M' : 'L') + f(q[0]) + ' ' + f(q[1]) + ' ';
      });
    }
    el('path', { d: d + 'Z', fill: '#B68A35', stroke: '#5A3A10', 'stroke-width': 2 }, gear);
    for (var s2 = 0; s2 < 5; s2++) {
      var e0 = pt(s2 * 72 + 20, 54), e1 = pt(s2 * 72 + 52, 54);
      el('path', { d: 'M0 0 L' + f(e0[0]) + ' ' + f(e0[1]) + ' A54 54 0 0 1 ' + f(e1[0]) + ' ' + f(e1[1]) + ' Z', fill: theme === 'midnight' ? '#070A14' : '#2A1A0C' }, gear);
    }
    el('circle', { r: 20, fill: '#8E6421', stroke: '#5A3A10', 'stroke-width': 2 }, gear);
  }());

  // Hands sharing a location fan out and nest, longest first.
  var groups = {};
  people.forEach(function (p, idx) { if (p.slot >= 0 && p.slot < N) (groups[p.slot] = groups[p.slot] || []).push(idx); });

  var hands = people.map(function (p, idx) {
    var group = p.slot >= 0 && p.slot < N ? groups[p.slot] : null;
    var rank = group ? group.indexOf(idx) : 0, count = group ? group.length : 1;
    var spread = Math.min(SEG * 0.86, 14 * (count - 1));
    var target = group ? p.slot * SEG + (count > 1 ? -spread / 2 + spread * rank / (count - 1) : 0) : 0;
    var length = Math.max(230, 342 - rank * 26);
    return build(p, idx, length, target, !!group);
  });

  function build(p, idx, L, target, visible) {
    var g = el('g', { 'class': 'hand', filter: 'url(#handshadow)', opacity: visible ? 1 : 0 }, layer);
    var body = el('g', {}, g);
    // Counterweight and tail.
    el('path', { d: 'M-4 0 L-3 52 L3 52 L4 0 Z', fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.2 }, body);
    el('circle', { cy: 60, r: 13, fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.5 }, body);
    el('circle', { cy: 60, r: 5, fill: p.color }, body);
    // Blade.
    el('path', { d: 'M-7 0 L-3.5 ' + (-L + 46) + ' L3.5 ' + (-L + 46) + ' L7 0 Z', fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.2 }, body);
    // Ornate finial: a spade with a pierced heart, then a bead that touches the location.
    el('path', {
      d: 'M0 ' + (-L) + ' C 9 ' + (-L + 14) + ', 22 ' + (-L + 26) + ', 12 ' + (-L + 44) + ' C 7 ' + (-L + 52) + ', 2 ' + (-L + 46) + ', 0 ' + (-L + 40) +
         ' C -2 ' + (-L + 46) + ', -7 ' + (-L + 52) + ', -12 ' + (-L + 44) + ' C -22 ' + (-L + 26) + ', -9 ' + (-L + 14) + ', 0 ' + (-L) + ' Z',
      fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.4 }, body);
    el('circle', { cy: -L + 28, r: 4, fill: p.color, stroke: '#4A300C', 'stroke-width': 1 }, body);
    el('circle', { cy: -L - 6, r: 5, fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.2 }, body);
    // Nameplate: enamel in the person's colour, with an engraved name.
    var p0 = -70, p1 = -L + 62, plateLen = p0 - p1, mid = (p0 + p1) / 2;
    el('rect', { x: -17, y: f(p1), width: 34, height: f(plateLen), rx: 17, fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.4 }, body);
    el('rect', { x: -12, y: f(p1 + 5), width: 24, height: f(plateLen - 10), rx: 12, fill: p.color }, body);
    var name = el('text', { 'class': 'label', fill: '#FFF1C9', 'font-size': 19, 'text-anchor': 'middle', 'dominant-baseline': 'central', 'letter-spacing': 1.5 }, body);
    name.textContent = p.name;
    var room = plateLen - 26;
    if (p.name.length * 19 * 0.66 > room) { name.setAttribute('textLength', f(room)); name.setAttribute('lengthAdjust', 'spacingAndGlyphs'); }
    // Brass pivot.
    el('circle', { r: 15 - idx * 0.6, fill: 'url(#gold)', stroke: '#4A300C', 'stroke-width': 1.5 }, body);
    return { g: g, name: name, mid: mid, target: target, angle: -24 + idx * 6, velocity: 0,
      phase: idx * 1.7, rate: 0.35 + (idx % 4) * 0.07, flipped: null };
  }

  // A brass cap over every pivot.
  el('circle', { r: 22, fill: 'url(#brass)', stroke: '#4A300C', 'stroke-width': 2 }, layer);
  el('circle', { r: 8, fill: '#FFF0B8', stroke: '#4A300C', 'stroke-width': 1.5 }, layer);

  // ---- Legend --------------------------------------------------------------------------------------------
  var legend = document.getElementById('legend');
  if (o.legend === true && people.length) {
    legend.hidden = false;
    people.forEach(function (p) {
      var li = document.createElement('li');
      if (p.slot < 0 || p.slot >= N) li.className = 'nowhere';
      else if (p.slot === perilSlot) li.className = 'peril';
      li.innerHTML = '<span class="dot"></span><span class="name"></span><span class="where"></span>';
      li.querySelector('.dot').style.background = p.color;
      li.querySelector('.name').textContent = p.name;
      li.querySelector('.where').textContent = p.slot >= 0 && p.slot < N ? slots[p.slot] : 'Unknown';
      legend.appendChild(li);
    });
  }

  // ---- Layout --------------------------------------------------------------------------------------------
  var stage = document.getElementById('stage'), box = document.getElementById('clockbox');
  function layout() {
    var W = innerWidth, H = innerHeight, size;
    var withLegend = !legend.hidden;
    var landscape = W >= H * 1.15;
    stage.className = landscape ? 'landscape' : 'portrait';
    if (!withLegend) size = Math.min(W, H) * 0.92;
    else if (landscape) size = Math.min(H * 0.92, W * 0.6);
    else size = Math.min(W * 0.92, H - legend.offsetHeight - H * 0.1);
    size = Math.max(120, Math.floor(size));
    box.style.width = box.style.height = size + 'px';
  }
  addEventListener('resize', layout);
  layout();

  // ---- Motion: an underdamped spring, so hands swing in and settle with a little wobble ------------------
  var reduced = matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
  var last = 0;
  function nearest(from, to) { return from + ((((to - from) % 360) + 540) % 360) - 180; }
  hands.forEach(function (hd) { hd.target = nearest(hd.angle, hd.target); if (reduced) hd.angle = hd.target; });
  var gearAngle = 0;
  function frame(now) {
    var dt = last ? Math.min((now - last) / 1000, 0.05) : 0;
    last = now;
    var tsec = now / 1000;
    gearAngle = (gearAngle + dt * (peril ? 40 : 6)) % 360;
    gear.setAttribute('transform', 'rotate(' + f(gearAngle) + ')');
    hands.forEach(function (hd) {
      var k = peril ? 22 : 9, c = peril ? 3.2 : 2.6;
      hd.velocity += (k * (hd.target - hd.angle) - c * hd.velocity) * dt;
      hd.angle += hd.velocity * dt;
      var wobble = reduced ? 0 : peril
        ? Math.sin(tsec * 9 + hd.phase) * 2.6 + Math.sin(tsec * 23 + hd.phase * 2) * 1.2
        : Math.sin(tsec * hd.rate + hd.phase) * 0.9 + Math.sin(tsec * hd.rate * 2.7 + hd.phase) * 0.35;
      var shown = hd.angle + wobble;
      hd.g.setAttribute('transform', 'rotate(' + f(shown) + ')');
      // Keep the engraved name upright: read outward on the right half, inward on the left.
      var a = ((shown % 360) + 360) % 360, flip = a > 180;
      if (flip !== hd.flipped) {
        hd.flipped = flip;
        hd.name.setAttribute('transform', 'translate(0 ' + f(hd.mid) + ') rotate(' + (flip ? 90 : -90) + ')');
      }
    });
    requestAnimationFrame(frame);
  }
  document.addEventListener('visibilitychange', function () { last = 0; });
  requestAnimationFrame(frame);
}());
