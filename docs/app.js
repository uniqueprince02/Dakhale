(function () {
  "use strict";

  var SITE_URL = "https://uniqueprince02.github.io/Dakhale/";
  var PRIMARY_REPO = "uniqueprince02/Dakhale";
  var FALLBACK_REPO = "uniqueprince02/Paperly";
  var RELEASES_PAGE = "https://github.com/" + PRIMARY_REPO + "/releases/latest";
  var UPI_ID = "prathap.r24@ptyes";
  var UPI_NAME = "Prathap R";

  // ── Theme toggle (persisted, respects system preference by default) ──
  var root = document.documentElement;
  var themeToggleBtn = document.getElementById("themeToggle");
  var sunIcon = document.getElementById("iconSun");
  var moonIcon = document.getElementById("iconMoon");

  function getPreferredTheme() {
    try {
      var saved = localStorage.getItem("dakhale_theme");
      if (saved === "light" || saved === "dark") return saved;
    } catch (e) {}
    return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
  }

  function applyTheme(theme) {
    root.setAttribute("data-theme", theme);
    var isDark = theme === "dark";
    if (themeToggleBtn) {
      themeToggleBtn.setAttribute("aria-label", isDark ? "Switch to light theme" : "Switch to dark theme");
      themeToggleBtn.setAttribute("aria-pressed", String(isDark));
    }
    if (sunIcon) sunIcon.style.display = isDark ? "block" : "none";
    if (moonIcon) moonIcon.style.display = isDark ? "none" : "block";
    var metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) metaTheme.setAttribute("content", isDark ? "#100E0D" : "#C4501B");
  }

  applyTheme(getPreferredTheme());
  if (themeToggleBtn) {
    themeToggleBtn.addEventListener("click", function () {
      var next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
      applyTheme(next);
      try { localStorage.setItem("dakhale_theme", next); } catch (e) {}
    });
  }

  // ── Mobile navigation drawer ──
  var menuToggle = document.getElementById("menuToggle");
  var mobileMenu = document.getElementById("mobileMenu");
  if (menuToggle && mobileMenu) {
    function closeMenu() {
      mobileMenu.classList.remove("open");
      menuToggle.setAttribute("aria-expanded", "false");
    }
    menuToggle.addEventListener("click", function () {
      var open = mobileMenu.classList.toggle("open");
      menuToggle.setAttribute("aria-expanded", String(open));
    });
    mobileMenu.querySelectorAll("a").forEach(function (link) {
      link.addEventListener("click", closeMenu);
    });
    document.addEventListener("keydown", function (e) {
      if (e.key === "Escape" && mobileMenu.classList.contains("open")) closeMenu();
    });
  }

  // ── Live GitHub Releases API (with safe DOM rendering, zero innerHTML) ──
  var downloadBtn = document.getElementById("downloadBtn");
  var downloadBtnBottom = document.getElementById("downloadBtnBottom");
  var navDownloadBtn = document.getElementById("navDownloadBtn");
  var downloadBtnText = document.getElementById("downloadBtnText");
  var releaseMeta = document.getElementById("releaseMeta");
  var infoVersion = document.getElementById("infoVersion");
  var infoDate = document.getElementById("infoDate");
  var infoSize = document.getElementById("infoSize");
  var infoShaLink = document.getElementById("infoShaLink");
  var infoReleaseLink = document.getElementById("infoReleaseLink");
  var releaseStatusPill = document.getElementById("releaseStatusPill");
  var whatsNewList = document.getElementById("whatsNewList");

  var latestApkUrl = null;
  var latestApkName = "";
  var latestVersion = "";
  var releasePromise = null;

  function formatBytes(bytes) {
    if (!bytes || isNaN(bytes)) return "Unknown";
    return (bytes / (1024 * 1024)).toFixed(1) + " MB";
  }

  function formatDate(iso) {
    if (!iso) return "—";
    try {
      var d = new Date(iso);
      if (isNaN(d.getTime())) return "—";
      return d.toLocaleDateString("en-IN", { year: "numeric", month: "short", day: "numeric" });
    } catch (e) {
      return "—";
    }
  }

  function isSafeGitHubUrl(url) {
    try {
      var parsed = new URL(url);
      return parsed.protocol === "https:" && (
        parsed.hostname === "github.com" ||
        parsed.hostname.endsWith(".githubusercontent.com")
      );
    } catch (e) {
      return false;
    }
  }

  function parseNotesLines(body) {
    if (!body || typeof body !== "string") return [];
    var lines = body.split(/\r?\n/);
    var items = [];
    for (var i = 0; i < lines.length; i++) {
      var trimmed = lines[i].trim();
      if (!trimmed) continue;
      if (trimmed.indexOf("![") === 0 || trimmed.indexOf("<") === 0 || trimmed.indexOf("---") === 0) continue;
      if (/^#{1,4}\s/.test(trimmed)) continue;
      if (/^[-*•]\s+/.test(trimmed)) {
        var clean = trimmed.replace(/^[-*•]\s+/, "").replace(/\*\*/g, "").replace(/`/g, "").trim();
        if (clean.length > 0 && clean.length < 220) items.push(clean);
      }
      if (items.length >= 6) break;
    }
    return items;
  }

  function applyRelease(data, repoUsed) {
    var assets = Array.isArray(data && data.assets) ? data.assets : [];
    var apk = assets.find(function (a) {
      return a && typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk") && isSafeGitHubUrl(a.browser_download_url);
    });
    var sha = assets.find(function (a) {
      return a && typeof a.name === "string" && a.name.toLowerCase().endsWith(".sha256") && isSafeGitHubUrl(a.browser_download_url);
    });
    var htmlUrl = isSafeGitHubUrl(data && data.html_url) ? data.html_url : ("https://github.com/" + repoUsed + "/releases/latest");
    var tag = (data && data.tag_name) ? String(data.tag_name) : "";
    var published = formatDate(data && data.published_at);

    if (apk) {
      latestApkUrl = apk.browser_download_url;
      latestApkName = apk.name;
      latestVersion = tag;
      [downloadBtn, downloadBtnBottom, navDownloadBtn].forEach(function (el) {
        if (!el) return;
        el.href = apk.browser_download_url;
        el.setAttribute("download", apk.name);
      });
    }

    if (infoVersion && tag) infoVersion.textContent = tag;
    if (infoDate && published !== "—") infoDate.textContent = published;
    if (infoSize && apk && apk.size) infoSize.textContent = formatBytes(apk.size);
    if (infoReleaseLink) infoReleaseLink.href = htmlUrl;
    if (infoShaLink) {
      if (sha) {
        infoShaLink.href = sha.browser_download_url;
        infoShaLink.hidden = false;
      } else {
        infoShaLink.hidden = true;
      }
    }
    if (releaseStatusPill) releaseStatusPill.textContent = "Live from GitHub";

    if (releaseMeta) {
      releaseMeta.textContent = "";
      var parts = [];
      if (tag) parts.push("Latest: " + tag);
      if (published !== "—") parts.push(published);
      if (apk && apk.size) parts.push(formatBytes(apk.size));
      parts.push(apk ? "Direct Signed APK" : "View Release Page");
      var strong = document.createElement("strong");
      strong.textContent = parts.join(" • ");
      releaseMeta.appendChild(strong);
      var relLink = document.createElement("a");
      relLink.href = htmlUrl;
      relLink.rel = "noopener noreferrer";
      relLink.textContent = "Release notes";
      releaseMeta.appendChild(relLink);
    }

    var notes = parseNotesLines(data && data.body);
    if (whatsNewList && notes.length > 0) {
      whatsNewList.textContent = "";
      notes.forEach(function (line) {
        var li = document.createElement("li");
        var colon = line.indexOf(":");
        if (colon > 0 && colon < 44) {
          var b = document.createElement("strong");
          b.textContent = line.slice(0, colon + 1) + " ";
          li.appendChild(b);
          li.appendChild(document.createTextNode(line.slice(colon + 1).trim()));
        } else {
          li.textContent = line;
        }
        whatsNewList.appendChild(li);
      });
    }
    return apk ? { url: apk.browser_download_url, name: apk.name, tag: tag } : null;
  }

  function fetchFromRepo(repo) {
    return fetch("https://api.github.com/repos/" + repo + "/releases/latest", {
      headers: { "Accept": "application/vnd.github+json" }
    }).then(function (res) {
      if (!res.ok) throw new Error("HTTP " + res.status);
      return res.json().then(function (json) { return { data: json, repo: repo }; });
    });
  }

  function fetchLatestRelease() {
    if (releasePromise) return releasePromise;
    releasePromise = fetchFromRepo(PRIMARY_REPO)
      .catch(function () { return fetchFromRepo(FALLBACK_REPO); })
      .then(function (result) {
        return applyRelease(result.data, result.repo);
      })
      .catch(function () {
        releasePromise = null;
        if (releaseStatusPill) releaseStatusPill.textContent = "Offline fallback";
        if (infoDate && infoDate.textContent === "Loading…") infoDate.textContent = "See GitHub Releases";
        if (infoSize && infoSize.textContent === "Loading…") infoSize.textContent = "Shown on GitHub";
        return null;
      });
    return releasePromise;
  }

  function handleDownloadClick(e) {
    if (latestApkUrl) {
      if (releaseMeta) {
        releaseMeta.textContent = "Starting download" + (latestVersion ? " of " + latestVersion : "") + "…";
      }
      return;
    }
    e.preventDefault();
    if (downloadBtn) downloadBtn.setAttribute("aria-busy", "true");
    if (downloadBtnText) downloadBtnText.textContent = "Finding latest APK…";
    fetchLatestRelease().then(function (apk) {
      if (downloadBtn) downloadBtn.removeAttribute("aria-busy");
      if (downloadBtnText) downloadBtnText.textContent = "Download Latest APK";
      if (apk && apk.url) {
        var a = document.createElement("a");
        a.href = apk.url;
        a.setAttribute("download", apk.name || "Dakhale.apk");
        a.style.display = "none";
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
      } else {
        window.location.href = RELEASES_PAGE;
      }
    });
  }

  [downloadBtn, downloadBtnBottom, navDownloadBtn].forEach(function (el) {
    if (el) el.addEventListener("click", handleDownloadClick);
  });
  fetchLatestRelease();

  // ── Share & Copy Link ──
  var shareStatus = document.getElementById("shareStatus");
  var shareData = {
    title: "Dakhale (ದಾಖಲೆ)",
    text: "Try Dakhale (ದಾಖಲೆ) — a free, ad-free, 100% on-device Android PDF, Word, Excel, PPTX, Scanner, Resume Builder & OCR studio.",
    url: SITE_URL
  };

  function showToast(el, msg) {
    if (!el) return;
    el.textContent = msg;
    clearTimeout(el._timer);
    el._timer = setTimeout(function () { el.textContent = ""; }, 3400);
  }

  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) {
      return navigator.clipboard.writeText(text);
    }
    return new Promise(function (resolve, reject) {
      try {
        var ta = document.createElement("textarea");
        ta.value = text;
        ta.setAttribute("readonly", "");
        ta.style.position = "fixed";
        ta.style.left = "-9999px";
        document.body.appendChild(ta);
        ta.select();
        var ok = document.execCommand("copy");
        document.body.removeChild(ta);
        if (ok) resolve(); else reject(new Error("Copy failed"));
      } catch (err) {
        reject(err);
      }
    });
  }

  function onCopyLink() {
    copyText(SITE_URL).then(function () {
      showToast(shareStatus, "Website link copied to clipboard!");
    }).catch(function () {
      showToast(shareStatus, "Please copy the URL from your browser address bar.");
    });
  }

  function onShareApp(e) {
    if (e) e.preventDefault();
    if (navigator.share) {
      navigator.share(shareData).then(function () {
        showToast(shareStatus, "Thanks for sharing Dakhale!");
      }).catch(function (err) {
        if (!err || err.name !== "AbortError") onCopyLink();
      });
    } else {
      onCopyLink();
    }
  }

  var shareBtn = document.getElementById("shareBtn");
  var copyLinkBtn = document.getElementById("copyLinkBtn");
  var footerShareLink = document.getElementById("footerShareLink");
  if (shareBtn) shareBtn.addEventListener("click", onShareApp);
  if (copyLinkBtn) copyLinkBtn.addEventListener("click", onCopyLink);
  if (footerShareLink) footerShareLink.addEventListener("click", onShareApp);

  // ── Screenshot Gallery Filter & Lightbox with Prev/Next ──
  var filterChips = Array.from(document.querySelectorAll(".filter-chip"));
  var shotCards = Array.from(document.querySelectorAll(".shot-card"));
  var showcaseCards = Array.from(document.querySelectorAll(".showcase-card"));

  filterChips.forEach(function (chip) {
    chip.addEventListener("click", function () {
      var cat = chip.getAttribute("data-filter");
      filterChips.forEach(function (c) {
        c.classList.toggle("active", c === chip);
        c.setAttribute("aria-pressed", String(c === chip));
      });
      shotCards.forEach(function (card) {
        var tags = (card.getAttribute("data-category") || "").split(" ");
        card.classList.toggle("hidden", cat !== "all" && tags.indexOf(cat) === -1);
      });
      showcaseCards.forEach(function (card) {
        var tags = (card.getAttribute("data-category") || "").split(" ");
        card.classList.toggle("hidden", cat !== "all" && tags.indexOf(cat) === -1);
      });
    });
  });

  var lightbox = document.getElementById("lightbox");
  var lightboxImg = document.getElementById("lightboxImg");
  var lightboxCaption = document.getElementById("lightboxCaption");
  var lightboxClose = document.getElementById("lightboxClose");
  var lightboxPrev = document.getElementById("lightboxPrev");
  var lightboxNext = document.getElementById("lightboxNext");
  var shotButtons = Array.from(document.querySelectorAll(".shot-btn"));
  var currentShotIndex = -1;

  function openLightboxAt(idx) {
    if (!shotButtons.length || !lightbox) return;
    currentShotIndex = (idx + shotButtons.length) % shotButtons.length;
    var btn = shotButtons[currentShotIndex];
    lightboxImg.src = btn.getAttribute("data-full");
    lightboxImg.alt = btn.getAttribute("data-alt") || "Dakhale screenshot";
    if (lightboxCaption) lightboxCaption.textContent = btn.getAttribute("data-alt") || "";
    lightbox.classList.add("open");
    if (lightboxClose) lightboxClose.focus();
  }

  function closeLightbox() {
    if (!lightbox) return;
    lightbox.classList.remove("open");
    lightboxImg.src = "";
    lightboxImg.alt = "";
    if (currentShotIndex >= 0 && shotButtons[currentShotIndex]) {
      shotButtons[currentShotIndex].focus();
    }
  }

  shotButtons.forEach(function (btn, idx) {
    btn.addEventListener("click", function () { openLightboxAt(idx); });
  });
  if (lightboxClose) lightboxClose.addEventListener("click", closeLightbox);
  if (lightboxPrev) lightboxPrev.addEventListener("click", function () { openLightboxAt(currentShotIndex - 1); });
  if (lightboxNext) lightboxNext.addEventListener("click", function () { openLightboxAt(currentShotIndex + 1); });
  if (lightbox) {
    lightbox.addEventListener("click", function (e) {
      if (e.target === lightbox) closeLightbox();
    });
  }
  document.addEventListener("keydown", function (e) {
    if (!lightbox || !lightbox.classList.contains("open")) return;
    if (e.key === "Escape") closeLightbox();
    else if (e.key === "ArrowLeft") openLightboxAt(currentShotIndex - 1);
    else if (e.key === "ArrowRight") openLightboxAt(currentShotIndex + 1);
  });

  // ── Support Developer (Voluntary UPI + Local QR Code) ──
  var amtChips = Array.from(document.querySelectorAll(".amt-chip"));
  var customAmtInput = document.getElementById("customAmount");
  var prefillToggle = document.getElementById("prefillAmountToggle");
  var amtError = document.getElementById("amtError");
  var qrCanvas = document.getElementById("upiQrCanvas");
  var qrAmountBadge = document.getElementById("qrAmountBadge");
  var qrModeHint = document.getElementById("qrModeHint");
  var upiGenericBtn = document.getElementById("upiGenericBtn");
  var upiGpayBtn = document.getElementById("upiGpayBtn");
  var upiPhonePeBtn = document.getElementById("upiPhonePeBtn");
  var upiPaytmBtn = document.getElementById("upiPaytmBtn");
  var upiBhimBtn = document.getElementById("upiBhimBtn");
  var copyUpiBtn = document.getElementById("copyUpiBtn");
  var upiStatus = document.getElementById("upiStatus");
  var confirmDoneBtn = document.getElementById("confirmDoneBtn");
  var confirmThanks = document.getElementById("confirmThanks");

  var selectedAmount = 50;

  function buildUpiUri(amount, includeAmount) {
    // Use unencoded '@' in pa= and omit tn= for maximum compatibility with personal (non-merchant) VPAs
    var params = [
      "pa=" + UPI_ID,
      "pn=" + encodeURIComponent(UPI_NAME),
      "cu=INR"
    ];
    if (includeAmount && amount && amount > 0) {
      params.push("am=" + Number(amount).toFixed(2));
    }
    return "upi://pay?" + params.join("&");
  }

  function buildAppIntent(baseQuery, pkg) {
    var fallback = encodeURIComponent(SITE_URL + "#support");
    return "intent://pay?" + baseQuery + "#Intent;scheme=upi;package=" + pkg + ";S.browser_fallback_url=" + fallback + ";end";
  }

  function updateUpiUi(amount) {
    var includeAmount = Boolean(prefillToggle && prefillToggle.checked);
    var uri = buildUpiUri(amount, includeAmount);
    var query = uri.slice("upi://pay?".length);

    if (upiGenericBtn) upiGenericBtn.href = uri;
    if (upiGpayBtn) upiGpayBtn.href = buildAppIntent(query, "com.google.android.apps.nbu.paisa.user");
    if (upiPhonePeBtn) upiPhonePeBtn.href = buildAppIntent(query, "com.phonepe.app");
    if (upiPaytmBtn) upiPaytmBtn.href = buildAppIntent(query, "net.one97.paytm");
    if (upiBhimBtn) upiBhimBtn.href = buildAppIntent(query, "in.org.npci.upiapp");

    if (qrAmountBadge) {
      if (includeAmount && amount && amount > 0) {
        qrAmountBadge.textContent = "₹" + amount + " • Pre-filled in QR & link";
      } else if (amount && amount > 0) {
        qrAmountBadge.textContent = "Suggested: ₹" + amount + " • Enter in UPI app";
      } else {
        qrAmountBadge.textContent = "Any Amount • Voluntary Support";
      }
    }
    if (qrModeHint) {
      qrModeHint.textContent = includeAmount
        ? "Pre-filled mode is on. If your UPI app declines the payment, turn off pre-fill or copy the UPI ID and pay directly."
        : "Using static P2P QR mode (no pre-filled amount) for highest bank & UPI app success rate. Enter your chosen amount inside the app.";
    }
    if (qrCanvas && window.DakhaleQR) {
      try {
        window.DakhaleQR.renderToCanvas(qrCanvas, uri, {
          size: 210,
          quietZone: 4,
          foreground: "#1E1815",
          background: "#FFFFFF"
        });
      } catch (err) {
        if (amtError) amtError.textContent = "Could not render QR code for this amount.";
      }
    }
  }

  amtChips.forEach(function (chip) {
    chip.addEventListener("click", function () {
      var val = Number(chip.getAttribute("data-amount"));
      if (!val || val <= 0) return;
      selectedAmount = val;
      if (customAmtInput) customAmtInput.value = "";
      if (amtError) amtError.textContent = "";
      amtChips.forEach(function (c) {
        c.classList.toggle("active", c === chip);
        c.setAttribute("aria-pressed", String(c === chip));
      });
      updateUpiUi(selectedAmount);
    });
  });

  if (customAmtInput) {
    customAmtInput.addEventListener("input", function () {
      var raw = customAmtInput.value.trim();
      if (!raw) {
        if (amtError) amtError.textContent = "";
        return;
      }
      var num = Number(raw);
      if (isNaN(num) || num < 1 || num > 100000) {
        if (amtError) amtError.textContent = "Enter a valid amount between ₹1 and ₹1,00,000.";
        return;
      }
      if (amtError) amtError.textContent = "";
      selectedAmount = Math.round(num * 100) / 100;
      amtChips.forEach(function (c) {
        c.classList.remove("active");
        c.setAttribute("aria-pressed", "false");
      });
      updateUpiUi(selectedAmount);
    });
  }

  if (prefillToggle) {
    prefillToggle.addEventListener("change", function () {
      updateUpiUi(selectedAmount);
    });
  }

  if (copyUpiBtn) {
    copyUpiBtn.addEventListener("click", function () {
      copyText(UPI_ID).then(function () {
        showToast(upiStatus, "UPI ID copied: " + UPI_ID + " — paste it in your UPI app to pay ₹" + selectedAmount + ".");
      }).catch(function () {
        showToast(upiStatus, "Please copy manually: " + UPI_ID);
      });
    });
  }

  if (confirmDoneBtn && confirmThanks) {
    confirmDoneBtn.addEventListener("click", function () {
      confirmThanks.classList.add("show");
      confirmThanks.textContent = "Thank you for supporting Dakhale! Please keep your UPI app receipt for your records (this static website cannot verify payment status automatically).";
    });
  }

  updateUpiUi(selectedAmount);

  // ── Subtle Scroll Reveal ──
  if ("IntersectionObserver" in window && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.remove("pending");
          io.unobserve(entry.target);
        }
      });
    }, { threshold: 0.08 });

    document.querySelectorAll(".reveal").forEach(function (el) {
      if (el.getBoundingClientRect().top > window.innerHeight * 0.92) {
        el.classList.add("pending");
        io.observe(el);
      }
    });
  }
})();
