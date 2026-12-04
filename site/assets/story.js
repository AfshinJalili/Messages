// Scroll choreography for the landing page. One loop measures every [data-scrub] chapter and
// writes its progress (0 at the chapter's top, 1 when its pinned stage is about to leave) to
// the CSS variable --p; site.css turns that number into motion. Runs only when <html> carries
// .story, which the inline head script sets unless the visitor prefers reduced motion.
(() => {
  const root = document.documentElement;
  if (!root.classList.contains("story")) return;

  const persian = (n) => String(n).replace(/\d/g, (d) => "۰۱۲۳۴۵۶۷۸۹"[d]);
  const clamp = (v) => Math.min(1, Math.max(0, v));
  const chapters = [...document.querySelectorAll("[data-scrub]")];
  const handlers = new Map();

  // 1. Hero: each ad flies from where it floats into the Spam bin, which counts them.
  const hero = document.querySelector(".hero");
  if (hero) {
    const ads = [...hero.querySelectorAll(".ad")];
    const bin = hero.querySelector("[data-bin]");
    const count = hero.querySelector("[data-bin-count]");
    let caught = -1;
    const aim = () => {
      const bx = bin.offsetLeft + bin.offsetWidth / 2;
      const by = bin.offsetTop + bin.offsetHeight / 2;
      for (const ad of ads) {
        ad.style.setProperty("--dx", `${bx - (ad.offsetLeft + ad.offsetWidth / 2)}px`);
        ad.style.setProperty("--dy", `${by - (ad.offsetTop + ad.offsetHeight / 2)}px`);
      }
    };
    aim();
    addEventListener("resize", aim);
    handlers.set(hero, (p) => {
      // Matches the CSS: an ad lands once p passes its delay plus the 0.3 flight.
      const n = ads.filter((ad) => p >= parseFloat(ad.style.getPropertyValue("--d")) + 0.3).length;
      if (n === caught) return;
      if (n > caught && caught >= 0) {
        bin.classList.remove("bump");
        void bin.offsetWidth;
        bin.classList.add("bump");
      }
      caught = n;
      count.textContent = persian(n);
      bin.classList.toggle("full", n > 0);
    });
  }

  // 2. Phone chapter: discrete steps, each playing one moment on the demo inbox.
  const chapter = document.querySelector(".chapter");
  if (chapter) {
    const total = Number(chapter.dataset.steps);
    const copies = [...chapter.querySelectorAll(".step-copy")];
    const arts = [...chapter.querySelectorAll(".step-art picture")];
    const dots = [...chapter.querySelectorAll(".step-dots li")];
    let step = -1;
    let arrived = false;
    handlers.set(chapter, (p) => {
      const next = Math.min(total - 1, Math.floor(p * total));
      if (next === step) return;
      step = next;
      for (const group of [copies, arts, dots]) group.forEach((el, i) => el.classList.toggle("on", i === step));
      const demo = window.afshDemo;
      if (!demo) return;
      if (step >= 1 && !arrived) { arrived = true; demo.arrive(); }
      demo.show(step === 2 ? "personal" : "all");
    });
  }

  // 3. Statement: split into words so each lights up in reading order.
  const words = document.querySelector("[data-words]");
  if (words) {
    const parts = words.textContent.trim().split(/\s+/);
    words.setAttribute("aria-label", words.textContent.trim());
    words.innerHTML = parts
      .map((w, i) => `<span class="w" aria-hidden="true" style="--i:${i}">${w}</span>`)
      .join(" ");
    words.style.setProperty("--n", parts.length);
  }

  // 4. Cast: the chapter is as tall as the track is wide, so vertical scroll walks the track.
  const cast = document.querySelector("[data-track]");
  if (cast) {
    const track = cast.querySelector(".track");
    const size = () => {
      const travel = Math.max(0, track.scrollWidth - innerWidth);
      cast.style.setProperty("--travel", `${travel}px`);
      cast.style.height = `${travel + innerHeight * 1.2}px`;
    };
    size();
    addEventListener("resize", size);
    addEventListener("load", size);
  }

  // The phone is 740px tall at 1dp = 1px; shrink it to fit short viewports while pinned.
  const fitPhone = () => {
    const room = innerHeight - (innerWidth < 900 ? 260 : 120);
    root.style.setProperty("--phone-scale", Math.min(1, room / 740).toFixed(3));
  };
  fitPhone();
  addEventListener("resize", fitPhone);

  let queued = false;
  const tick = () => {
    queued = false;
    for (const el of chapters) {
      const r = el.getBoundingClientRect();
      const span = r.height - innerHeight;
      const p = span > 0 ? clamp(-r.top / span) : clamp((innerHeight - r.top) / (innerHeight + r.height));
      el.style.setProperty("--p", p.toFixed(4));
      handlers.get(el)?.(p);
    }
    root.classList.toggle("scrolled", scrollY > 8);
  };
  const queue = () => { if (!queued) { queued = true; requestAnimationFrame(tick); } };
  addEventListener("scroll", queue, { passive: true });
  addEventListener("resize", queue);
  tick();
})();
