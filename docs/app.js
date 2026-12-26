(() => {
  const THEME_KEY = "et_theme_mode";
  const RELEASES_PAGE = "https://github.com/jenilvala-app/personal-expense-tracker/releases";
  const LATEST_API = "https://api.github.com/repos/jenilvala-app/personal-expense-tracker/releases/latest";

  const SHOTS = [
    { key: "home", title: "Home", desc: "UPI, Cash, monthly budget, pending splits & privacy eye" },
    { key: "history", title: "History", desc: "Search notes/locations plus Has bill & Owed to me filters" },
    { key: "reports", title: "Reports", desc: "Day, Week, Month & Year trends with net personal share" },
    { key: "entry", title: "Quick Entry", desc: "1-tap quick repeat chips & category pills" },
    { key: "bill", title: "Bill Photo & GPS", desc: "Combined receipt image, tap to zoom & Open in Maps" },
    { key: "split", title: "Group Split", desc: "Split /2 /3 /4, track owed share & Mark settled" },
    { key: "transfer", title: "ATM & Cash Match", desc: "ATM withdrawal, deposit, cash reconciliation & note chips" },
    { key: "settings", title: "Settings", desc: "Monthly budget, Drive backup, CSV, PDF statement & updates" },
  ];

  const mql = window.matchMedia("(prefers-color-scheme: dark)");

  function getSavedMode() {
    const saved = localStorage.getItem(THEME_KEY);
    return saved === "light" || saved === "dark" || saved === "auto" ? saved : "auto";
  }

  function resolveTheme(mode) {
    if (mode === "auto") return mql.matches ? "dark" : "light";
    return mode;
  }

  function applyScreenshots(resolvedTheme) {
    document.querySelectorAll("img[data-shot]").forEach((img) => {
      const key = img.getAttribute("data-shot");
      const nextSrc = `./screenshots/${key}-${resolvedTheme}.webp`;
      if (img.getAttribute("src") !== nextSrc) {
        img.setAttribute("src", nextSrc);
      }
    });
    const modeLabel = document.getElementById("shots-theme-label");
    if (modeLabel) {
      modeLabel.textContent = resolvedTheme === "dark" ? "Dark mode" : "Light mode";
    }
    const lbImg = document.getElementById("lightbox-img");
    if (lbImg && currentShotIdx >= 0) {
      lbImg.src = `./screenshots/${SHOTS[currentShotIdx].key}-${resolvedTheme}.webp`;
    }
  }

  function applyTheme(mode, persist = true) {
    const resolved = resolveTheme(mode);
    document.documentElement.setAttribute("data-theme", resolved);
    document.documentElement.setAttribute("data-theme-mode", mode);
    if (persist) {
      try { localStorage.setItem(THEME_KEY, mode); } catch (_) {}
    }
    document.querySelectorAll("[data-theme-set]").forEach((btn) => {
      btn.setAttribute("aria-pressed", String(btn.getAttribute("data-theme-set") === mode));
    });
    applyScreenshots(resolved);
  }

  let currentShotIdx = -1;

  function openLightbox(idx) {
    const box = document.getElementById("lightbox");
    const img = document.getElementById("lightbox-img");
    const cap = document.getElementById("lightbox-caption");
    if (!box || !img || !cap) return;
    currentShotIdx = ((idx % SHOTS.length) + SHOTS.length) % SHOTS.length;
    const shot = SHOTS[currentShotIdx];
    const resolved = document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light";
    img.src = `./screenshots/${shot.key}-${resolved}.webp`;
    img.alt = `${shot.title} screen (${resolved} mode)`;
    cap.textContent = `${shot.title} — ${shot.desc}`;
    box.classList.add("open");
    box.setAttribute("aria-hidden", "false");
  }

  function closeLightbox() {
    const box = document.getElementById("lightbox");
    if (!box) return;
    box.classList.remove("open");
    box.setAttribute("aria-hidden", "true");
    currentShotIdx = -1;
  }

  async function hydrateLatestRelease() {
    const buttons = document.querySelectorAll("[data-download-btn]");
    const meta = document.getElementById("release-version");
    const specVersion = document.getElementById("spec-version");
    if (buttons.length === 0) return;

    try {
      const res = await fetch(LATEST_API, { headers: { Accept: "application/vnd.github+json" } });
      if (!res.ok) return;
      const data = await res.json();
      const apkAssets = Array.isArray(data.assets)
        ? data.assets.filter((a) => typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk"))
        : [];
      const apkAsset = apkAssets.find((a) => !a.name.toLowerCase().includes("-debug")) || apkAssets[0] || null;
      const tag = typeof data.tag_name === "string" ? data.tag_name : "";
      const downloadUrl = apkAsset?.browser_download_url || data.html_url || RELEASES_PAGE;
      const friendlyName = tag ? `Expense_Tracker_${tag}.apk` : (apkAsset?.name || "Expense_Tracker.apk");
      const sizeMb = apkAsset?.size ? `${(apkAsset.size / (1024 * 1024)).toFixed(1)} MB` : null;

      buttons.forEach((btn) => {
        btn.setAttribute("href", downloadUrl);
        btn.setAttribute("download", friendlyName);
        const label = btn.getAttribute("data-label");
        if (label && tag) {
          btn.querySelector(".btn-text").textContent = `${label} (${tag})`;
        } else if (tag) {
          btn.querySelector(".btn-text").textContent = `Download ${friendlyName}`;
        }
      });
      if (meta && tag) {
        meta.textContent = sizeMb ? `${friendlyName} · ${sizeMb}` : friendlyName;
      }
      if (specVersion && tag) {
        specVersion.textContent = tag;
      }
    } catch (_) {
      // Fallback href stays pointed at GitHub Releases.
    }
  }

  function initEntranceEffects() {
    const splash = document.getElementById("intro-splash");
    const skipIntro = document.documentElement.getAttribute("data-skip-intro") === "1";

    if (splash && !skipIntro) {
      try { sessionStorage.setItem("et_intro_seen", "1"); } catch (_) {}
      setTimeout(() => {
        splash.classList.add("intro-done");
        document.body.classList.remove("intro-playing");
        document.body.classList.add("page-ready");
        setTimeout(() => splash.remove(), 520);
      }, 950);
    } else {
      document.body.classList.remove("intro-playing");
      document.body.classList.add("page-ready");
    }

    // Smooth scroll-reveal for cards and phone previews.
    const revealTargets = document.querySelectorAll(".feature-grid .card, .shots-grid .shot-item, .split-grid .card");
    revealTargets.forEach((el, idx) => {
      el.classList.add("reveal");
      el.style.setProperty("--rd", `${(idx % 5) * 55}ms`);
    });

    if ("IntersectionObserver" in window && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      const io = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (entry.isIntersecting) {
              entry.target.classList.add("is-visible");
              io.unobserve(entry.target);
            }
          });
        },
        { threshold: 0.12, rootMargin: "0px 0px -24px 0px" },
      );
      revealTargets.forEach((el) => io.observe(el));
    } else {
      revealTargets.forEach((el) => el.classList.add("is-visible"));
    }

    // Iris-style specular pointer glow on floating top bar and primary buttons.
    document.querySelectorAll(".topbar, .btn-primary").forEach((el) => {
      el.addEventListener("pointermove", (e) => {
        const rect = el.getBoundingClientRect();
        el.style.setProperty("--gx", `${e.clientX - rect.left}px`);
        el.style.setProperty("--gy", `${e.clientY - rect.top}px`);
        el.style.setProperty("--glow-opacity", "1");
      });
      el.addEventListener("pointerleave", () => {
        el.style.setProperty("--glow-opacity", "0");
      });
    });
  }

  document.addEventListener("DOMContentLoaded", () => {
    applyTheme(getSavedMode(), false);
    initEntranceEffects();

    mql.addEventListener("change", () => {
      if (getSavedMode() === "auto") {
        applyTheme("auto", false);
      }
    });

    document.querySelectorAll("[data-theme-set]").forEach((btn) => {
      btn.addEventListener("click", () => {
        applyTheme(btn.getAttribute("data-theme-set") || "auto", true);
      });
    });

    document.querySelectorAll("[data-open-shot]").forEach((el) => {
      el.addEventListener("click", () => {
        const key = el.getAttribute("data-open-shot");
        const idx = SHOTS.findIndex((s) => s.key === key);
        if (idx >= 0) openLightbox(idx);
      });
      el.addEventListener("keydown", (e) => {
        if (e.key === "Enter" || e.key === " ") {
          e.preventDefault();
          el.click();
        }
      });
    });

    const box = document.getElementById("lightbox");
    if (box) {
      box.addEventListener("click", (e) => {
        if (e.target === box) closeLightbox();
      });
      document.getElementById("lb-close")?.addEventListener("click", closeLightbox);
      document.getElementById("lb-prev")?.addEventListener("click", () => openLightbox(currentShotIdx - 1));
      document.getElementById("lb-next")?.addEventListener("click", () => openLightbox(currentShotIdx + 1));
      document.addEventListener("keydown", (e) => {
        if (!box.classList.contains("open")) return;
        if (e.key === "Escape") closeLightbox();
        if (e.key === "ArrowLeft") openLightbox(currentShotIdx - 1);
        if (e.key === "ArrowRight") openLightbox(currentShotIdx + 1);
      });
    }

    hydrateLatestRelease();
  });
})();
