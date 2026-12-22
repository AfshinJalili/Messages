// Scroll choreography and the small working demos. No library, no network.
(() => {
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), lerp = (a, b, t) => a + (b - a) * t;
  const span = (p, a, b) => clamp((p - a) / (b - a)), smooth = (t) => t * t * (3 - 2 * t);
  const fa = (v) => String(v).replace(/\d/g, (d) => "۰۱۲۳۴۵۶۷۸۹"[d]);
  const root = document.documentElement, live = root.classList.contains("live");
  const FOC = 2.25; // the shader's focal length

  /* ---------- World and hero ---------- */
  const world = new World($(".world canvas"));
  root.classList.toggle("gl", !!world.gl);
  const hero = $(".hero"), far = $(".far"), close = $(".close"), copy = $(".hero-copy"), h1 = $(".hero h1"), foot = $(".hero-foot");
  const hush = $(".hush"), kash = $(".hush .k"), bar = $(".hush b"), dot = $(".hush i"), after = $(".after"), poke = $(".poke"), cut = $(".perms .none");
  const ADS = [
    ["حراج بزرگ! ۷۰٪ تخفیف", -.42, -.31], ["وام فوری بدون ضامن", .44, -.29], ["شما برنده شدید!!!", -.47, -.07],
    ["فقط تا امشب", .47, -.05], ["یکی بخر، دو تا ببر", -.41, .20], ["شارژ هدیه", .43, .18], ["لغو ۱۱", .27, .40],
    ["قرعه‌کشی خودرو", -.27, .42], ["همین حالا ثبت‌نام کنید", .82, .36], ["بلیت نیم‌بها", -.86, -.38], ["کد تخفیف ویژه", -.84, .34],
  ];
  const ads = ADS.map(([text, x, y], i) => {
    const el = document.createElement("span"); el.className = `ad c${i % 4}`; el.textContent = text; $(".ads").append(el);
    const ad = { el, x, y, i, start: .07 + ((i * 5) % 11) * .034, tap: 0, wet: false };
    el.addEventListener("click", () => { ad.tapTo = 1; ad.back = performance.now() + 6000; sound.pop(); });
    return ad;
  });
  let short = 0, vw = innerWidth, vh = innerHeight, svh = vh, wide = false, base = 0, hold = 0, holdTo = 0, gx = 0, gy = 0, tgx = 0, tgy = 0, lastY = -1, shushed = false;

  function measure() {
    vw = root.clientWidth; vh = innerHeight; svh = $(".stage").clientHeight; wide = vw >= 860; short = wide ? 0 : clamp(2.02 - svh / vw, 0, .6); world.resize();
    hush.style.bottom = "0px"; hush.style.transform = "none"; hush.style.width = "auto";
    base = hush.getBoundingClientRect().bottom - dot.getBoundingClientRect().bottom;
    lastY = -1;
  }
  // World units to pixels on the stage.
  const S = () => Math.min(vw, world.canvas.clientHeight * .5);
  const screenX = (x) => vw / 2 + (x / world.s.D) * FOC * S();
  const horizon = () => world.canvas.clientHeight * (1 - world.s.H);

  function heroFrame(p, now) {
    const s = world.s, big = wide ? 4.3 : 5.8 + short * 4.6, calm = smooth(span(p, .08, .60));
    s.N = (1 - calm) * (1 - hold * .85); s.F = Math.max(smooth(span(p, .16, .50)), hold); s.W = 0;
    s.D = lerp(big, wide ? 6.4 : 8.8, smooth(span(p, .42, .75))); s.H = wide ? .30 : .335; s.X = lerp(wide ? -1.3 : 0, 0, smooth(span(p, .2, .55))); s.Y = lerp(0, .46, smooth(span(p, .34, .58))); s.Z = .42;
    const out = smooth(span(p, .02, .17));
    copy.style.opacity = 1 - out; copy.style.visibility = out > .99 ? "hidden" : "";
    h1.style.fontWeight = Math.round(lerp(900, 100, out)); foot.style.transform = `translateY(${out * 40}px)`;

    const k = S(), cx = screenX(s.X), hy = horizon(), cy = hy - ((1.34 - s.Z) / s.D) * FOC * k, sc = 5.8 / s.D * (wide ? 1.05 : 1);
    for (const a of ads) {
      const ax = wide ? (a.x > .6 ? -.98 : a.x > .3 ? a.x * .86 : a.x) : a.x, ay = wide && a.x > .6 ? .06 : a.y;
      if (a.back && now > a.back) { a.tapTo = 0; a.back = 0; }
      a.tap += ((a.tapTo || 0) - a.tap) * .06;
      const q = Math.max(smooth(span(p, a.start, a.start + .17)), a.tap), n = 1 - q;
      const t = now / 1000, jit = n * (1 - hold * .8);
      const ox = cx + ax * k * sc + Math.sin(t * 1.1 + a.i * 2) * 13 * jit + Math.sin(t * 31 + a.i) * 1.6 * jit;
      const oy = cy + ay * k * sc + Math.cos(t * 1.4 + a.i * 1.7) * 15 * jit + Math.cos(t * 27 + a.i * 3) * 1.6 * jit;
      const fx = lerp(ox, cx + ax * k * 1.15, q), fy = lerp(oy, hy + 46 + (a.i % 4) * 26, q * q);
      const rot = Math.sin(t * 1.7 + a.i * 1.3) * 5 * jit + (a.i % 2 ? 5 : -6) * n, size = lerp(1, .55, q);
      a.el.style.transform = `translate(${fx.toFixed(1)}px,${fy.toFixed(1)}px) translate(-50%,-50%) rotate(${rot.toFixed(2)}deg) scale(${size.toFixed(3)})`;
      a.el.style.opacity = clamp((1 - q) * 5); a.el.style.visibility = q > .995 ? "hidden" : "";
      a.el.classList.toggle("shh", q > .22);
      if (q > .8 && !a.wet) { a.wet = true; world.ripple(((fx - vw / 2) / (FOC * k)) * s.D, -1.2 - (a.i % 3) * .4, 1); } else if (q < .5) a.wet = false;
    }
    const w = (1.98 / s.D) * FOC * k;
    Object.assign(poke.style, { width: w + "px", height: w * .86 + "px", left: cx - w / 2 + "px", top: cy - w * .43 + "px" });

    // «هیـــس»: the stretch becomes the horizon while the letters go from black to hairline.
    const show = span(p, .46, .54), st = smooth(span(p, .52, .82)), wt = Math.round(lerp(900, 100, smooth(span(p, .55, .88))));
    hush.style.opacity = show;
    if (show > 0) {
      hush.style.fontWeight = wt; bar.style.transform = "none"; hush.style.width = "auto";
      const bw = bar.offsetWidth, natural = hush.offsetWidth, full = vw - Math.max(20, vw * .05) * 2, width = lerp(Math.min(natural, full), full, st);
      hush.style.width = width + "px";
      bar.style.transform = `scaleX(${((kash.clientWidth + 3) / bw).toFixed(4)})`;
      hush.style.bottom = svh - hy - base + "px"; hush.style.transform = "translateX(-50%)";
    }
    after.style.opacity = span(p, .84, .93);
    if (p > .5 && !shushed) { shushed = true; sound.shh(); } else if (p < .4) shushed = false;
  }
  function farFrame(p) {
    Object.assign(world.s, { N: 0, F: 1, W: 0, E: 1, D: lerp(12, wide ? 12 : 18, smooth(p)), H: wide ? .24 : .10, X: wide ? -3.2 : 0, Y: 0, Z: .42 });
    cut.style.setProperty("--cut", smooth(span(p, .28, .62)).toFixed(3));
  }
  function closeFrame(p) { Object.assign(world.s, { N: 0, F: 1, W: 1, D: lerp(9.4, wide ? 7.8 : 7.4 + short * 9, smooth(p)), H: wide ? .22 : .27, X: 0, Y: 0, Z: .42 }); }

  /* ---------- Frame ---------- */
  const edges = $$(".edge").map((el) => ({ el, path: $("path", el), top: el.classList.contains("top"), host: el.parentElement }));
  const navs = $$("[data-nav]"), nav = $(".nav"), phone = $(".phone"), glyphs = $(".glyphs");
  const wave = (amp, shift) => {
    const f = clamp(vw / 1200, .42, 1.3) * 1.25; let d = "M0 121"; for (let x = 0; x <= 1200; x += 15) d += `L${x} ${(119 - amp * (54 + 42 * Math.sin(x * f / 88 + shift) + 13 * Math.sin(x * f / 37 - shift * 1.6))).toFixed(1)}`; return d + "L1200 121Z";
  };
  const progress = (el) => { const r = el.getBoundingClientRect(); return clamp(-r.top / Math.max(1, r.height - svh)); };
  let prev = performance.now(), sy0 = scrollY, blink = 2500;

  function frame(now) {
    const dt = Math.min(.1, (now - prev) / 1000); prev = now;
    const y = scrollY, moved = y !== lastY, hr = hero.getBoundingClientRect(), fr = far.getBoundingClientRect(), cr = close.getBoundingClientRect(), pad = vw * .11 + 10;
    const inHero = hr.bottom > 0, inFar = fr.top < vh + pad && fr.bottom > -pad, inClose = cr.top < vh + pad;
    hold += (holdTo - hold) * .09; if (hold < .002) hold = 0;
    if (inHero) live ? heroFrame(progress(hero), now) : heroStill(); else if (inClose) closeFrame(live ? progress(close) : 1); else if (inFar) farFrame(live ? progress(far) : 1);
    if (inHero || inFar || inClose) {
      // Look toward the pointer, or drift; blink now and then; sleep at the end.
      const calm = 1 - world.s.N; if (!wide) { tgx = Math.sin(now / 1900) * .22 * (1 - calm * .5); tgy = Math.sin(now / 2700) * .08; }
      gx += (tgx - gx) * .06; gy += (tgy - gy) * .06; world.s.G = [gx, gy + (inFar && !inHero ? -.16 : 0)];
      if (now > blink + 170) blink = now + 2200 + Math.random() * 3200;
      const shut = inHero && live ? smooth(span(world.s.F, .55, .95)) : 0;
      world.s.E = !inHero || !live ? 0 : shut > 0 ? 1 - shut : now > blink ? Math.abs(1 - (now - blink) / 85) : 1;
      if (live || moved) world.draw(live ? dt : 0);
    }
    if (moved) {
      for (const e of edges) {
        const r = e.host.getBoundingClientRect(), at = e.top ? r.top : vh - r.bottom; if (at < -200 || at > vh + 200) continue;
        e.path.setAttribute("d", wave(live ? smooth(clamp(at / (vh * .85))) : 0, y / 210 + (e.top ? 0 : 2)));
      }
      if (phone) { const r = phone.parentElement.getBoundingClientRect(), t = smooth(clamp((vh - r.top) / (vh * .8))); phone.style.transform = live ? `rotateX(${(1 - t) * 34}deg) translateY(${(1 - t) * 60}px) scale(${lerp(.9, 1, t)})` : ""; }
      const g = glyphs.getBoundingClientRect(), t = smooth(clamp((vh * .92 - g.top) / (vh * .55)));
      glyphs.children[0].style.setProperty("--gx", (live ? (1 - t) * 28 : 0) + "vw"); glyphs.children[1].style.setProperty("--gx", (live ? -(1 - t) * 28 : 0) + "vw");
      // Navigation takes the colour of the section under it and steps aside on the way down.
      let cur = navs[0]; for (const n of navs) if (n.getBoundingClientRect().top <= 40) cur = n;
      nav.style.backgroundColor = cur.dataset.nav === "none" ? "transparent" : cur.dataset.nav; nav.classList.toggle("dark", cur.dataset.ink === "dark");
      if (Math.abs(y - sy0) > 6) { nav.classList.toggle("away", y > sy0 && y > vh * .6 && !nav.matches(":focus-within")); sy0 = y; }
    }
    sound.level(inHero ? world.s.N : 0); wobble(dt); lastY = y; requestAnimationFrame(frame);
  }
  function heroStill() { Object.assign(world.s, { N: 0, F: 1, E: 1, W: 0, D: wide ? 4.4 : 5.8 + short * 4.6, H: wide ? .3 : .335, X: wide ? -1.3 : 0 }); for (const a of ads) a.el.style.display = "none"; }

  poke.addEventListener("pointerdown", () => { holdTo = 1; sound.shh(); world.ripple(world.s.X, -.6, 1.2); });
  for (const e of ["pointerup", "pointercancel"]) addEventListener(e, () => (holdTo = 0));
  poke.addEventListener("click", (e) => { if (!e.detail) { holdTo = 1; setTimeout(() => (holdTo = 0), 1600); } });
  poke.addEventListener("contextmenu", (e) => e.preventDefault());
  addEventListener("pointermove", (e) => { if (e.pointerType === "mouse") { tgx = clamp((e.clientX - screenX(world.s.X)) / vw, -.5, .5) * .9; tgy = clamp(e.clientY / vh - .5, -.5, .5) * .35; } }, { passive: true });

  /* ---------- Sound: off until asked for ---------- */
  const sound = (() => {
    let ctx, out, noise, on = false, next = 0, vol = 1; const btn = $(".sound");
    function start() {
      ctx = new (window.AudioContext || window.webkitAudioContext)(); out = ctx.createGain(); out.gain.value = 0; out.connect(ctx.destination);
      const b = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate), d = b.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1; noise = b;
    }
    const ding = (f, g = .1) => { const o = ctx.createOscillator(), a = ctx.createGain(), t = ctx.currentTime; o.type = "triangle"; o.frequency.setValueAtTime(f, t); o.frequency.setValueAtTime(f * 1.335, t + .09); a.gain.setValueAtTime(0, t); a.gain.linearRampToValueAtTime(g, t + .008); a.gain.exponentialRampToValueAtTime(.0001, t + .42); o.connect(a).connect(out); o.start(t); o.stop(t + .45); };
    btn.addEventListener("click", () => { try { if (!ctx) start(); ctx.resume(); on = !on; btn.setAttribute("aria-pressed", on); btn.setAttribute("aria-label", on ? "قطع صدا" : "پخش صدای شلوغی"); out.gain.setTargetAtTime(on ? .8 : 0, ctx.currentTime, .05); } catch { btn.hidden = true; } });
    return {
      level(n) { vol = n; if (!on || n < .06) return; const t = ctx.currentTime; if (t > next) { ding(520 + Math.random() * 1100, .05 + .08 * n * Math.random()); next = t + (.05 + Math.random() * .3) / n; } },
      shh() { if (!on) return; const s = ctx.createBufferSource(), f = ctx.createBiquadFilter(), a = ctx.createGain(), t = ctx.currentTime; s.buffer = noise; f.type = "bandpass"; f.frequency.value = 5200; f.Q.value = .8; a.gain.setValueAtTime(0, t); a.gain.linearRampToValueAtTime(.32, t + .12); a.gain.setValueAtTime(.32, t + .7); a.gain.exponentialRampToValueAtTime(.0001, t + 1.5); s.connect(f).connect(a).connect(out); s.start(t); s.stop(t + 1.55); },
      pop() { if (on) ding(240, .12); },
      note(f) { if (on) ding(f, .12); },
    };
  })();

  /* ---------- The line: the app's own rules, running here ---------- */
  const above = $(".above ul"), below = $(".below ul"), count = $(".count"), verdict = $(".verdict"), string = $(".string"), path = $(".string path"), input = $("#sms");
  let pluck = 0, phase = 0, spam = 0;
  function wobble(dt) {
    if (pluck < .004 && path.hasAttribute("d")) { if (pluck) { pluck = 0; draw(); } return; }
    phase += dt * 34; pluck *= Math.exp(-dt * 3.1); draw();
    function draw() { const w = vw, a = pluck * 20 * Math.sin(phase); path.setAttribute("d", `M0 22Q${w * .25} ${22 + a * 2} ${w / 2} 22T${w} 22`); }
  }
  const add = (list, tag, text, cls, max) => { const li = document.createElement("li"), el = tag === "li" ? li : li.appendChild(document.createElement(tag)); el.textContent = text; el.className = cls; list.append(li); while (list.children.length > max) list.firstElementChild.remove(); return el; };
  function keep(text, cls = "drop") { add(above, "li", text, cls, innerWidth < 860 ? 3 : 4); }
  function drown(text, cls = "sink") {
    const b = add(below, "button", text, cls, 5); b.type = "button"; b.style.setProperty("--r", ((spam * 37) % 7 - 3) + "deg"); b.setAttribute("aria-label", `برگردوندن به صندوق: ${text}`); count.textContent = fa(++spam);
    b.addEventListener("click", () => { b.parentElement.remove(); count.textContent = fa(--spam); keep(text); setTimeout(() => (pluck = 1), 300); verdict.textContent = "برگشت به صندوق. چیزی گم نمی‌شه."; });
  }
  function send(text) {
    text = text.trim(); if (!text) { verdict.textContent = "اول یه متن بنویسید."; input.focus(); return; }
    const r = Hiss.classify(text);
    if (r.spam) { drown(text); setTimeout(() => (pluck = 1), live ? 640 : 0); setTimeout(() => sound.shh(), 500); verdict.textContent = `هیس. بدون اعلان رفت توی هرزنامه، به‌خاطر ${r.words.slice(0, 2).map((w) => `«${fa(w)}»`).join(" و ")}. برای برگردوندن، بزنید روش.`; }
    else { keep(text); setTimeout(() => { pluck = .55; sound.note(880); }, live ? 700 : 0); verdict.textContent = r.rule === "code" ? "توی صندوق موند، چون کد یک‌بارمصرفه." : r.rule === "service" ? "توی صندوق موند، چون پیام خدماتیه." : "توی صندوق موند. نشونه‌ای از تبلیغ نداشت."; }
  }
  for (const t of ["حراج یلدا! ۷۰٪ تخفیف فقط تا امشب", "رمز پویا: ۴۸۲۱۹۰", "وام فوری بدون ضامن، همین حالا", "تولدت مبارک رفیق", "شما برندهٔ شارژ هدیه شدید!", "مرسولهٔ شما تحویل مأمور توزیع شد."]) { const b = document.createElement("button"); b.type = "button"; b.textContent = t; b.addEventListener("click", () => send(t)); $(".samples").append(b); }
  keep("عکس‌های تولد رو دیدی؟", ""); keep("شام ساعت هشت آماده‌ست، دیر نکنی", ""); drown("جشنوارهٔ تخفیف پاییزه", ""); drown("یکی بخر، دو تا ببر", "");
  $(".composer").addEventListener("submit", (e) => { e.preventDefault(); send(input.value); input.value = ""; });

  /* ---------- Inbox filters ---------- */
  $$(".chips button").forEach((b) => b.addEventListener("click", () => { $$(".chips button").forEach((o) => o.setAttribute("aria-pressed", o === b)); $$(".row").forEach((r) => (r.hidden = b.dataset.f !== "all" && !r.dataset.cat.split(" ").includes(b.dataset.f))); }));

  /* ---------- Calendar ---------- */
  const big = $(".date b"), rest = $(".date span");
  function calendar(cal) { const f = (o) => new Intl.DateTimeFormat(`fa-IR-u-ca-${cal}`, o).formatToParts(new Date()), get = (o, k) => f(o).find((x) => x.type === k)?.value ?? ""; big.textContent = get({ day: "numeric" }, "day"); rest.textContent = `${get({ month: "long", day: "numeric" }, "month")}\n${get({ year: "numeric" }, "year").replace(/[^\d۰-۹]/g, "")}`; }
  $$(".seg button").forEach((b) => b.addEventListener("click", () => { $$(".seg button").forEach((o) => o.setAttribute("aria-pressed", o === b)); big.style.setProperty("--dw", 100); setTimeout(() => { calendar(b.dataset.cal); big.style.setProperty("--dw", b.dataset.cal === "persian" ? 900 : 500); }, live ? 260 : 0); }));
  calendar("persian");

  /* ---------- Search ---------- */
  const TEXTS = ["کیک تولد رو سفارش دادم", "یکی از کتاب‌هات پیش منه", "علی گفت فردا میاد", "کلید رو گذاشتم زیر گلدون", "بلیت قطار رو گرفتم", "شام با من"], q = $("#q"), hits = $(".finder ul");
  function search() {
    const key = Hiss.fold(q.value.trim()), found = key ? TEXTS.filter((t) => Hiss.fold(t).includes(key)).slice(0, 2) : TEXTS.slice(0, 2);
    hits.replaceChildren(...found.map((t) => { const li = document.createElement("li"), at = key ? Hiss.fold(t).indexOf(key) : -1; if (at < 0) li.textContent = t; else { const m = document.createElement("mark"); m.textContent = t.slice(at, at + key.length); li.append(t.slice(0, at), m, t.slice(at + key.length)); } return li; }));
    if (!found.length) { const li = document.createElement("li"); li.textContent = "پیامی پیدا نشد. «کتاب» یا «علي» رو امتحان کنید."; hits.append(li); }
  }
  q.addEventListener("input", search); search();

  /* ---------- Thirty days ---------- */
  const days = $(".days"), grid = $(".grid"), undo = $(".undo .btn"), note = $(".undo .note");
  for (let i = 0; i < 30; i++) { const d = document.createElement("i"); d.style.cssText = `--n:${i % 9};--dx:${((i * 53) % 60) - 30}%;--dy:${((i * 31) % 70) - 35}%`; grid.append(d); }
  undo.addEventListener("click", () => { const gone = days.dataset.gone !== "true"; days.dataset.gone = gone; undo.textContent = gone ? "برش گردون" : "پاکش کن"; note.textContent = gone ? "توی سطل بازیافته. هر نقطه یه روزه." : "برگشت سر جاش."; });

  /* ---------- Lock ---------- */
  const lock = $(".lock"), finger = $(".finger"), label = $(".finger span"); let timer;
  const setOpen = (o) => { lock.classList.toggle("open", o); finger.setAttribute("aria-pressed", o); label.textContent = o ? "باز شد. بزنید تا قفل بشه" : "انگشتتون رو نگه دارید"; if (o) sound.note(660); };
  finger.addEventListener("pointerdown", () => { if (lock.classList.contains("open")) { finger.dataset.close = 1; return; } finger.classList.add("holding"); timer = setTimeout(() => { finger.classList.remove("holding"); setOpen(true); }, 800); });
  for (const e of ["pointerup", "pointerleave", "pointercancel"]) finger.addEventListener(e, () => { clearTimeout(timer); finger.classList.remove("holding"); if (e === "pointerup" && finger.dataset.close) { delete finger.dataset.close; setOpen(false); } });
  finger.addEventListener("click", (e) => { if (!e.detail) setOpen(!lock.classList.contains("open")); });
  finger.addEventListener("contextmenu", (e) => e.preventDefault());

  addEventListener("resize", measure); document.fonts?.ready.then(measure); measure();
  requestAnimationFrame(frame);
})();
