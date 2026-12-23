// One phone per group. Picking a feature (tap, swipe, link or keyboard) plays its video there; when one ends the
// next starts, until the group is over. Without this script every feature is a plain link to its video.
(() => {
  const $$ = (s, r = document) => [...r.querySelectorAll(s)], root = document.documentElement;
  const calm = matchMedia("(prefers-reduced-motion: reduce)").matches || navigator.connection?.saveData;
  const narrow = matchMedia("(max-width: 859px)");
  let auto = !calm, all = [];

  const groups = $$(".band").map((band) => {
    const phone = band.querySelector(".phone"), video = phone.querySelector("video"), toggle = phone.querySelector(".toggle"), list = band.querySelector(".feats"), items = $$("li", list);
    let at = 0, seen = false, sliding = 0;
    const group = { band, items, pick, stop: () => video.pause() };

    function pick(i, { play = true, slide = true } = {}) {
      if (i !== at || !video.src) {
        items[at].classList.remove("on"); items[at].querySelector("a").removeAttribute("aria-current"); items[at].style.removeProperty("--t");
        at = i; const link = items[i].querySelector("a");
        items[i].classList.add("on"); link.setAttribute("aria-current", "true");
        video.poster = link.href.replace(".mp4", ".webp"); video.setAttribute("aria-label", link.textContent.trim());
        if (play) video.src = link.href; else { video.removeAttribute("src"); video.load(); }
      }
      if (slide && narrow.matches) { sliding = performance.now(); list.scrollTo({ left: list.scrollLeft + centre(items[i]) - centre(list), behavior: calm ? "auto" : "smooth" }); }
      if (play) start();
    }
    function start() { for (const g of all) if (g !== group) g.stop(); if (!video.src) video.src = items[at].querySelector("a").href; video.play().catch(() => {}); }
    const centre = (el) => { const r = el.getBoundingClientRect(); return r.left + r.width / 2; };

    items.forEach((li, i) => li.querySelector("a").addEventListener("click", (e) => {
      if (e.metaKey || e.ctrlKey || e.shiftKey) return;
      e.preventDefault(); history.replaceState(null, "", `#${li.id}`); pick(i);
    }));
    toggle.addEventListener("click", () => { if (video.paused) { auto = !calm; start(); } else { auto = false; video.pause(); } });
    video.addEventListener("play", () => { phone.classList.add("playing"); toggle.setAttribute("aria-label", "توقف ویدیو"); });
    video.addEventListener("pause", () => { phone.classList.remove("playing"); toggle.setAttribute("aria-label", "پخش ویدیو"); });
    video.addEventListener("timeupdate", () => items[at].style.setProperty("--t", (video.currentTime / (video.duration || 1)).toFixed(3)));
    video.addEventListener("ended", () => { const last = at === items.length - 1; pick(last ? 0 : at + 1, { play: !last && auto && seen }); });

    // Swiping the cards on a phone picks the one that comes to rest in the middle.
    let rest; list.addEventListener("scroll", () => {
      clearTimeout(rest); rest = setTimeout(() => {
        if (!narrow.matches || performance.now() - sliding < 700) return;
        const mid = centre(list), i = items.map((li, n) => [Math.abs(centre(li) - mid), n]).sort((a, b) => a[0] - b[0])[0][1];
        if (i !== at) pick(i, { play: auto && seen, slide: false });
      }, 140);
    }, { passive: true });

    new IntersectionObserver(([e]) => {
      seen = e.isIntersecting;
      if (!seen) video.pause(); else if (auto && video.paused) start();
    }, { threshold: .6 }).observe(phone);
    return group;
  });
  all = groups;

  // A link to one feature, such as features.html#c2, opens its group on it.
  function open() {
    const id = decodeURIComponent(location.hash.slice(1)); if (!id) return;
    for (const g of groups) { const i = g.items.findIndex((li) => li.id === id); if (i >= 0) { g.band.scrollIntoView(); g.pick(i, { play: !calm }); } }
  }
  addEventListener("hashchange", open); open();

  /* ---------- Tabs, and the wave edges that settle as a band arrives ---------- */
  const bar = document.querySelector(".groups"), tabs = $$("a", bar), edges = $$(".edge").map((el) => ({ path: el.firstElementChild, host: el.parentElement }));
  const live = root.classList.contains("live"); let current = -1, queued = false;
  function frame() {
    queued = false; const vh = innerHeight, vw = root.clientWidth;
    for (const { path, host } of edges) {
      const top = host.getBoundingClientRect().top; if (top < -200 || top > vh + 200) continue;
      const x = Math.min(1, Math.max(0, top / (vh * .85))), amp = live ? x * x * (3 - 2 * x) : 0, f = Math.min(1.3, Math.max(.42, vw / 1200)) * 1.25, shift = scrollY / 210;
      let d = "M0 121"; for (let p = 0; p <= 1200; p += 15) d += `L${p} ${(119 - amp * (54 + 42 * Math.sin(p * f / 88 + shift) + 13 * Math.sin(p * f / 37 - shift * 1.6))).toFixed(1)}`;
      path.setAttribute("d", d + "L1200 121Z");
    }
    let now = -1; groups.forEach((g, i) => { if (g.band.getBoundingClientRect().top <= 60) now = i; });
    if (document.querySelector(".f-more").getBoundingClientRect().top <= 60) now = groups.length;
    if (now === current) return;
    current = now; const band = groups[now]?.band, colour = band ? getComputedStyle(band).getPropertyValue("--bg") : now < 0 ? "" : "var(--pearl)";
    bar.style.backgroundColor = colour; bar.style.setProperty("--on", colour || "var(--wine)"); bar.classList.toggle("dark", now === groups.length || !!band && !band.classList.contains("light"));
    tabs.forEach((a, i) => (i === now ? a.setAttribute("aria-current", "true") : a.removeAttribute("aria-current")));
    const tab = tabs[now]; if (tab) { const t = tab.getBoundingClientRect(), b = tab.parentElement; b.scrollTo({ left: b.scrollLeft + t.left + t.width / 2 - vw / 2, behavior: "smooth" }); }
  }
  const ask = () => { if (!queued) { queued = true; requestAnimationFrame(frame); } };
  addEventListener("scroll", ask, { passive: true }); addEventListener("resize", ask); frame();
})();
