/* ══════════════════════════════════════════════════════════════════════
   FraudFlux landing page
   Zero dependencies. Three independent modules:
     1. scroll reveal
     2. the pipeline instrument (packet + decision log)
     3. the risk scorer — a faithful port of RiskScoringEngine
   ══════════════════════════════════════════════════════════════════════ */
(function () {
  'use strict';

  var REDUCED = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  var $  = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };

  /* ═══ Domain constants — mirrored exactly from the Java source ═══════
     RiskScoringEngine.java · AmountThresholds.java · DecisionConsumer.java
     VelocityDetector.java                                                */
  var VELOCITY_WEIGHT      = 0.4;
  var AMOUNT_WEIGHT        = 0.35;
  var LOCATION_WEIGHT      = 0.35;
  var AMOUNT_RAMP_FLOOR    = 50.0;
  var AMOUNT_RAMP_CEILING  = 100.0;
  var HIGH_AMOUNT_THRESHOLD = 10000;
  var HIGH_AMOUNT_CEILING   = 100000;
  var VELOCITY_THRESHOLD    = 5;
  var REJECTION_THRESHOLD   = 70.0;

  /** RiskScoringEngine#scoreAmount — the ramp, not a cliff. */
  function scoreAmount(amount) {
    if (amount <= HIGH_AMOUNT_THRESHOLD) return 0;
    if (amount >= HIGH_AMOUNT_CEILING)   return AMOUNT_RAMP_CEILING;
    var progress = (amount - HIGH_AMOUNT_THRESHOLD) /
                   (HIGH_AMOUNT_CEILING - HIGH_AMOUNT_THRESHOLD);
    return AMOUNT_RAMP_FLOOR + (AMOUNT_RAMP_CEILING - AMOUNT_RAMP_FLOOR) * progress;
  }

  /** VELOCITY_BREACH only fires at or above the threshold; then min(100, n*20). */
  function scoreVelocity(count) {
    return count >= VELOCITY_THRESHOLD ? Math.min(100, count * 20.0) : 0;
  }

  /** RiskScoringEngine#computeRiskScore */
  function computeRisk(velCount, amount, locationAnomaly) {
    var v = scoreVelocity(velCount);
    var a = scoreAmount(amount);
    var l = locationAnomaly ? 100 : 0;

    var raw = (v * VELOCITY_WEIGHT) + (a * AMOUNT_WEIGHT) + (l * LOCATION_WEIGHT);
    var composite = Math.min(100, Math.max(0, raw));

    var flags = [];
    if (velCount >= VELOCITY_THRESHOLD)      flags.push('VELOCITY_BREACH');
    if (amount > HIGH_AMOUNT_THRESHOLD)      flags.push('HIGH_AMOUNT');
    if (locationAnomaly)                     flags.push('LOCATION_ANOMALY');

    return {
      velocity: v, amount: a, location: l,
      cv: v * VELOCITY_WEIGHT, ca: a * AMOUNT_WEIGHT, cl: l * LOCATION_WEIGHT,
      raw: raw,
      score: Math.round(composite * 100) / 100,
      clamped: raw > 100,
      rejected: composite >= REJECTION_THRESHOLD,
      flags: flags
    };
  }

  var inr = function (n) { return '₹' + n.toLocaleString('en-IN'); };
  var f1  = function (n) { return n.toFixed(1); };
  var f2  = function (n) { return n.toFixed(2); };

  /* ═══ 1 · Scroll reveal ═══════════════════════════════════════════ */
  (function reveal() {
    var items = $$('.rv:not(.in)');
    if (REDUCED || !('IntersectionObserver' in window)) {
      items.forEach(function (el) { el.classList.add('in'); });
      return;
    }
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); }
      });
    }, { rootMargin: '0px 0px -8% 0px', threshold: 0.08 });
    items.forEach(function (el) { io.observe(el); });
  }());

  /* ═══ 1b · Nav surface ══════════════════════════════════
     The bar floats bare over the hero scene and only builds a backdrop
     once the page has moved off it.                                     */
  (function navSurface() {
    var nav = $('.nav');
    if (!nav) return;
    var solid = null;
    function sync() {
      var next = window.pageYOffset > 40;
      if (next !== solid) { solid = next; nav.classList.toggle('is-solid', next); }
    }
    var ticking = false;
    window.addEventListener('scroll', function () {
      if (ticking) return;
      ticking = true;
      window.requestAnimationFrame(function () { ticking = false; sync(); });
    }, { passive: true });
    sync();
  }());

  /* ═══ 2 · Card pointer glow ═══════════════════════════════════════ */
  if (!REDUCED && window.matchMedia('(hover: hover)').matches) {
    $$('.card').forEach(function (card) {
      card.addEventListener('pointermove', function (e) {
        var r = card.getBoundingClientRect();
        card.style.setProperty('--mx', (e.clientX - r.left) + 'px');
        card.style.setProperty('--my', (e.clientY - r.top) + 'px');
      });
    });
  }

  /* ═══ 3 · The pipeline instrument ═════════════════════════════════ */
  (function pipeline() {
    var svg   = $('#pipe');
    var track = $('#track');
    var pkt   = $('#pkt');
    var logEl = $('#log');
    var verdictEl = $('#verdict');
    var scoreEl   = $('#live-score');
    var nameEl    = $('#scenario-name');
    if (!svg || !track || !pkt || !logEl) return;

    var nodes = ['#n0', '#n1', '#n2', '#n3', '#n4'].map(function (s) {
      var g = $(s);
      return g ? { g: g, x0: +g.dataset.x0, x1: +g.dataset.x1 } : null;
    }).filter(Boolean);
    var auditNode = $('#n-audit');
    var len = track.getTotalLength();

    /* Each scenario derives its numbers from the same scorer the page ships,
       so the console can never drift from the interactive engine below. */
    var SCENARIOS = [
      { label: 'ordinary purchase', user: 'user-4471', amount: 4200,   loc: 'India', prev: 'India', vel: 1 },
      { label: 'card-testing burst', user: 'user-0092', amount: 1900,  loc: 'India', prev: 'India', vel: 6 },
      { label: 'transfer, unseen country', user: 'user-1180', amount: 150000, loc: 'US', prev: 'India', vel: 1 }
    ];
    var si = -1;

    function pad(n, w) { var s = String(n); while (s.length < w) s = '0' + s; return s; }
    function clockFrom(base, ms) {
      var d = new Date(base + ms);
      return pad(d.getHours(), 2) + ':' + pad(d.getMinutes(), 2) + ':' +
             pad(d.getSeconds(), 2) + '.' + pad(d.getMilliseconds(), 3);
    }

    /** Builds the log timeline for a scenario, positions expressed as track progress. */
    function buildTimeline(sc) {
      var r = computeRisk(sc.vel, sc.amount, sc.loc !== sc.prev);
      var t0 = Date.now();
      var txn = 'txn-' + Math.random().toString(16).slice(2, 8);
      var L = [];
      var push = function (at, ms, svc, html) {
        L.push({ at: at, html: '<span class="t">' + clockFrom(t0, ms) + '</span>  ' +
                               '<span class="s">' + svc + '</span>  ' + html });
      };

      push(0.00,   0, 'gateway    ', 'POST /api/v1/transactions <span class="b">202 PENDING</span>');
      push(0.06,   7, 'transaction', 'validated · key=<span class="k">' + txn + '</span>');
      push(0.12,  11, 'kafka      ', '→ <span class="k">transaction-events</span> p' + (Math.random() * 3 | 0) + ' acks=all');
      push(0.20,  18, 'fraud      ', 'idempotency claim <span class="g">won</span> (SETNX)');
      push(0.27,  24, 'fraud      ', 'velocity ' + sc.vel + '/10s window · threshold ' + VELOCITY_THRESHOLD +
                                     (r.flags.indexOf('VELOCITY_BREACH') > -1
                                       ? ' <span class="r">VELOCITY_BREACH</span>' : ' <span class="g">ok</span>'));
      push(0.33,  29, 'fraud      ', 'location ' + sc.prev + ' → ' + sc.loc +
                                     (r.location ? ' <span class="r">LOCATION_ANOMALY</span>' : ' <span class="g">ok</span>'));
      push(0.39,  33, 'fraud      ', 'amount ' + inr(sc.amount) +
                                     (sc.amount > HIGH_AMOUNT_THRESHOLD
                                       ? ' <span class="r">HIGH_AMOUNT</span>' : ' <span class="g">ok</span>'));
      push(0.46,  38, 'kafka      ', '→ <span class="k">fraud-results</span>');
      push(0.56,  44, 'risk       ', 'v ' + f1(r.velocity) + '×0.40  a ' + f1(r.amount) +
                                     '×0.35  l ' + f1(r.location) + '×0.35');
      push(0.63,  47, 'risk       ', 'composite = <span class="k">' + f2(r.score) + '</span>' +
                                     (r.clamped ? ' <span class="t">(clamped from ' + f2(r.raw) + ')</span>' : ''));
      push(0.70,  51, 'kafka      ', '→ <span class="k">risk-results</span>');
      push(0.79,  56, 'decision   ', f2(r.score) + (r.rejected ? ' ≥ ' : ' < ') + '70.0 → ' +
                                     (r.rejected ? '<span class="r">REJECTED</span>'
                                                 : '<span class="g">APPROVED</span>') +
                                     (!r.rejected && r.flags.length
                                        ? ' <span class="t">(flagged, not enough)</span>' : ''));
      push(0.88,  61, 'audit      ', 'projection updated · event appended');
      push(0.95,  64, 'ws         ', 'push → dashboard  <span class="b">PENDING</span> → ' +
                                     (r.rejected ? '<span class="r">REJECTED</span>'
                                                 : '<span class="g">APPROVED</span>'));
      return { lines: L, result: r };
    }

    var current = null, printed = 0, raf = null, hold = null, t0 = 0;
    var DURATION = 7200, HOLD = 2600;

    function setVerdict(state) {
      verdictEl.dataset.state = state;
      verdictEl.textContent = state;
    }

    function startScenario() {
      si = (si + 1) % SCENARIOS.length;
      var sc = SCENARIOS[si];
      current = buildTimeline(sc);
      printed = 0;
      logEl.innerHTML = '';
      nameEl.textContent = sc.label;
      setVerdict('PENDING');
      scoreEl.innerHTML = 'score <b>—</b>';
      nodes.forEach(function (n) { n.g.classList.remove('is-hot', 'verdict-ok', 'verdict-bad'); });
      if (auditNode) auditNode.classList.remove('is-hot');
      t0 = performance.now();
      raf = requestAnimationFrame(frame);
    }

    function frame(now) {
      var p = Math.min(1, (now - t0) / DURATION);

      // Advance the packet along the invisible track
      var pt = track.getPointAtLength(p * len);
      pkt.setAttribute('transform', 'translate(' + pt.x + ',' + pt.y + ')');

      // The packet is consumed by a service and re-emitted on the far side:
      // hide it inside a node box and light that node instead.
      var inside = null;
      if (pt.y >= 110) {
        for (var i = 0; i < nodes.length; i++) {
          if (pt.x >= nodes[i].x0 - 1 && pt.x <= nodes[i].x1 + 1) { inside = nodes[i]; break; }
        }
      }
      pkt.setAttribute('opacity', inside || p >= 1 ? '0' : '1');
      nodes.forEach(function (n) { n.g.classList.toggle('is-hot', n === inside); });
      if (auditNode) auditNode.classList.toggle('is-hot', p > 0.85 && p < 1);

      // Print any log lines this frame has passed
      while (printed < current.lines.length && p >= current.lines[printed].at) {
        var li = document.createElement('li');
        li.innerHTML = current.lines[printed].html;
        logEl.appendChild(li);
        printed++;
      }

      // Score appears as the risk service resolves it
      if (p >= 0.63) {
        scoreEl.innerHTML = 'score <b>' + f2(current.result.score) + '</b>';
      }
      // Verdict flips as the decision service settles it
      if (p >= 0.79) {
        var st = current.result.rejected ? 'REJECTED' : 'APPROVED';
        if (verdictEl.dataset.state !== st) setVerdict(st);
        var dn = nodes[3];
        if (dn) dn.g.classList.add(current.result.rejected ? 'verdict-bad' : 'verdict-ok');
      }

      if (p < 1) {
        raf = requestAnimationFrame(frame);
      } else {
        nodes.forEach(function (n) { n.g.classList.remove('is-hot'); });
        raf = null;
        hold = setTimeout(startScenario, HOLD);
      }
    }

    function stop() {
      if (raf)  { cancelAnimationFrame(raf); raf = null; }
      if (hold) { clearTimeout(hold); hold = null; }
    }

    /* Reduced motion: render one completed scenario statically, no loop. */
    if (REDUCED) {
      var sc = SCENARIOS[2];
      var tl = buildTimeline(sc);
      nameEl.textContent = sc.label;
      tl.lines.forEach(function (l) {
        var li = document.createElement('li');
        li.innerHTML = l.html;
        logEl.appendChild(li);
      });
      scoreEl.innerHTML = 'score <b>' + f2(tl.result.score) + '</b>';
      setVerdict(tl.result.rejected ? 'REJECTED' : 'APPROVED');
      if (nodes[3]) nodes[3].g.classList.add('is-hot', tl.result.rejected ? 'verdict-bad' : 'verdict-ok');
      return;
    }

    /* Only animate while the panel is on screen, and pause on a hidden tab. */
    var running = false, visible = false;
    function sync() {
      var should = visible && !document.hidden;
      if (should && !running) { running = true; startScenario(); }
      else if (!should && running) { running = false; stop(); }
      var chip = $('#chip-run');
      if (chip) chip.textContent = should ? '▶ running' : '‖ paused';
    }
    if ('IntersectionObserver' in window) {
      new IntersectionObserver(function (es) {
        visible = es[0].isIntersecting; sync();
      }, { threshold: 0.15 }).observe(svg.closest('.panel'));
    } else {
      visible = true; sync();
    }
    document.addEventListener('visibilitychange', sync);
  }());

  /* ═══ 4 · The interactive risk scorer ═════════════════════════════ */
  (function scorer() {
    var sVel = $('#s-vel'), sAmt = $('#s-amt'), tLoc = $('#t-loc');
    if (!sVel || !sAmt || !tLoc) return;

    var arc     = $('#arc');
    var CIRC    = 2 * Math.PI * 50;
    var locOn   = false;

    function fillTrack(el) {
      var pct = ((el.value - el.min) / (el.max - el.min)) * 100;
      el.style.setProperty('--fill', pct + '%');
    }

    function render() {
      var vel = +sVel.value;
      var amt = +sAmt.value;
      var r   = computeRisk(vel, amt, locOn);

      $('#r-vel').textContent = vel + (vel >= VELOCITY_THRESHOLD ? '  — breach' : '');
      $('#r-amt').textContent = inr(amt);

      // Gauge
      arc.style.strokeDashoffset = CIRC * (1 - r.score / 100);
      arc.style.stroke = r.rejected ? 'var(--bad)'
                       : r.score >= 50 ? 'var(--signal)' : 'var(--ok)';
      $('#score-v').textContent = r.score % 1 === 0 ? r.score : f1(r.score);

      // Verdict
      var vb = $('#verdict-big'), vw = $('#verdict-why');
      vb.textContent = r.rejected ? 'REJECTED' : 'APPROVED';
      vb.style.color = r.rejected ? 'var(--bad)' : 'var(--ok)';

      if (r.rejected) {
        vw.innerHTML = f2(r.score) + ' ≥ 70.0 — decision-service rejects' +
          (r.clamped ? ', clamped down from ' + f2(r.raw) + '.' : '.');
      } else if (r.flags.length) {
        vw.innerHTML = 'Flags were raised, but ' + f2(r.score) + ' is below the 70.0 bar. ' +
          'Corroboration, not any single rule, is what rejects.';
      } else {
        vw.innerHTML = 'No signal raised. The transaction passes straight through.';
      }

      // Flags
      var fl = $('#flags');
      fl.innerHTML = r.flags.length
        ? r.flags.map(function (f) { return '<span class="flag">' + f + '</span>'; }).join('')
        : '<span class="flag none">no flags raised</span>';

      // Breakdown — bar width is the contribution as a share of the 100 ceiling
      $('#c-vel').textContent = f1(r.cv);
      $('#c-amt').textContent = f1(r.ca);
      $('#c-loc').textContent = f1(r.cl);
      $('#f-vel').style.width = r.cv + '%';
      $('#f-amt').style.width = r.ca + '%';
      $('#f-loc').style.width = r.cl + '%';

      // Formula
      $('#formula').innerHTML =
        '<span class="op">min(</span>100<span class="op">,</span> ' +
        f1(r.velocity) + '<span class="op">×</span>0.40 <span class="op">+</span> ' +
        f1(r.amount)   + '<span class="op">×</span>0.35 <span class="op">+</span> ' +
        f1(r.location) + '<span class="op">×</span>0.35<span class="op">)</span> ' +
        '<span class="op">=</span> <b>' + f2(r.score) + '</b>' +
        (r.clamped ? ' <span class="op">← clamped from ' + f2(r.raw) + '</span>' : '');

      fillTrack(sVel); fillTrack(sAmt);
    }

    function setLoc(on) {
      locOn = on;
      tLoc.classList.toggle('on', on);
      tLoc.setAttribute('aria-checked', String(on));
      render();
    }

    sVel.addEventListener('input', render);
    sAmt.addEventListener('input', render);
    tLoc.addEventListener('click', function () { setLoc(!locOn); });
    tLoc.addEventListener('keydown', function (e) {
      if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); setLoc(!locOn); }
    });

    $$('.preset').forEach(function (b) {
      b.addEventListener('click', function () {
        sVel.value = b.dataset.v;
        sAmt.value = b.dataset.a;
        setLoc(b.dataset.l === '1');
      });
    });

    render();
  }());

}());
