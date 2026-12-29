import { initializeApp } from "https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  GoogleAuthProvider,
  signInWithPopup,
  signOut
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  addDoc,
  updateDoc,
  writeBatch,
  query,
  orderBy,
  limit,
  serverTimestamp,
  Timestamp
} from "https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js";

const DEFAULT_GAMES = [
  { id: "pop_the_balloon", title: "Pop the Balloon", defaultTag: "1v1 LIVE" },
  { id: "block_puzzle", title: "Block Puzzle", defaultTag: "1v1 LIVE" },
  { id: "sky_climber", title: "Climber", defaultTag: "1v1 LIVE" },
  { id: "type_rush", title: "Type Rush", defaultTag: "1v1 LIVE" },
  { id: "runner_shooter", title: "Runner Shooter", defaultTag: "1v1 LIVE" },
  { id: "cannon_blocks", title: "Cannon Blocks", defaultTag: "SOLO" },
  { id: "screw_puzzle", title: "Screw Puzzle", defaultTag: "SOLO" },
  { id: "hole_rush", title: "Hole Rush", defaultTag: "SOLO" },
  { id: "color_tap", title: "Color Tap", defaultTag: "SOLO" },
  { id: "memory_match", title: "Memory Match", defaultTag: "SOLO" }
];

const STREAK_SCHEDULE = [
  { day: 1, coins: 25, xp: 40 },
  { day: 2, coins: 35, xp: 55 },
  { day: 3, coins: 50, xp: 75 },
  { day: 4, coins: 65, xp: 95 },
  { day: 5, coins: 80, xp: 120 },
  { day: 6, coins: 100, xp: 150 },
  { day: 7, coins: 150, xp: 250, jackpot: true }
];

const state = {
  auth: null,
  db: null,
  config: null,
  user: null,
  actorOyaId: "ADMIN",
  appConfig: {
    matchDurationSec: 180,
    enabledGameIds: [],
    featuredGameId: "block_puzzle",
    featuredTournamentId: "",
    announcementText: "",
    announcementActive: false,
    gameOrder: DEFAULT_GAMES.map((g) => g.id),
    gameTags: {},
    maintenanceMode: false,
    maintenanceMessage: ""
  },
  tournaments: [],
  users: [],
  matches: [],
  logs: [],
  gameOrderDraft: DEFAULT_GAMES.map((g) => g.id),
  enabledSetDraft: new Set(DEFAULT_GAMES.map((g) => g.id)),
  gameTagsDraft: {}
};

// Safe DOM helpers — never use innerHTML with dynamic data
function el(tag, props = {}, children = []) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (key === "className") node.className = value;
    else if (key === "textContent") node.textContent = value;
    else if (key.startsWith("on") && typeof value === "function") {
      node.addEventListener(key.slice(2).toLowerCase(), value);
    } else if (value !== undefined && value !== null) {
      node.setAttribute(key, String(value));
    }
  }
  for (const child of children) {
    if (child == null) continue;
    node.appendChild(typeof child === "string" ? document.createTextNode(child) : child);
  }
  return node;
}

function clear(node) {
  while (node.firstChild) node.removeChild(node.firstChild);
}

function isSafeHttpUrl(url) {
  if (!url) return true;
  try {
    const parsed = new URL(url);
    return parsed.protocol === "https:" || parsed.protocol === "http:";
  } catch {
    return false;
  }
}

function formatDateTime(ts) {
  if (!ts) return "—";
  const d = typeof ts.toDate === "function" ? ts.toDate() : new Date(ts);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit"
  });
}

function toDatetimeLocalValue(ts) {
  const d = ts && typeof ts.toDate === "function" ? ts.toDate() : new Date(Date.now() + 3600_000);
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

function showToast(msg) {
  const toast = document.getElementById("status-toast");
  toast.textContent = msg;
  toast.classList.remove("hidden");
  clearTimeout(showToast._timer);
  showToast._timer = setTimeout(() => toast.classList.add("hidden"), 3200);
}

function showError(msg) {
  const box = document.getElementById("auth-error");
  box.textContent = msg;
  box.classList.remove("hidden");
}

function hideError() {
  document.getElementById("auth-error").classList.add("hidden");
}

async function writeAuditLog(action, targetType, targetId, details) {
  await addDoc(collection(state.db, "adminLogs"), {
    actorUid: state.user.uid,
    actorOyaId: (state.actorOyaId || "ADMIN").slice(0, 20),
    action: String(action).slice(0, 80),
    targetType: String(targetType).slice(0, 40),
    targetId: String(targetId).slice(0, 128),
    details: String(details || "").slice(0, 300),
    createdAt: serverTimestamp()
  });
}

async function loadConfigModule() {
  try {
    const mod = await import("./config.js");
    return mod.OYA_ADMIN_CONFIG;
  } catch {
    document.getElementById("config-warning").classList.remove("hidden");
    return null;
  }
}

async function verifyServerAdmin(user) {
  // Server-enforced check: rules require bootstrapped verified email, /adminEmails/{emailLower}, or /admins/{uid}.
  const emailLower = (user.email || "").trim().toLowerCase();
  if (
    user.emailVerified &&
    state.config?.bootstrappedAdminEmail &&
    emailLower === state.config.bootstrappedAdminEmail.toLowerCase()
  ) {
    return true;
  }
  if (user.emailVerified && emailLower) {
    try {
      const emailSnap = await getDoc(doc(state.db, "adminEmails", emailLower));
      if (emailSnap.exists()) return true;
    } catch {
      // Fall through to uid registry check
    }
  }
  try {
    const snap = await getDoc(doc(state.db, "admins", user.uid));
    return snap.exists();
  } catch {
    return false;
  }
}

function switchSection(name) {
  document.querySelectorAll(".nav-item").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.section === name);
  });
  document.querySelectorAll(".page-section").forEach((sec) => {
    sec.classList.toggle("hidden", sec.id !== `section-${name}`);
  });
  const titles = {
    dashboard: ["Dashboard", "Live metrics from shared Firestore backend"],
    tournaments: ["Tournaments", "Create, schedule, feature, and manage brackets"],
    games: ["Games", "Control order, mode tags, featured game, and availability"],
    users: ["Users", "Search players, inspect balances, and ban or unban"],
    rewards: ["Rewards", "Daily streak payouts and offers metadata"],
    announcements: ["Announcements", "Publish a live banner to every player's Home screen"],
    logs: ["Audit Log", "Immutable record of admin actions"]
  };
  const [title, sub] = titles[name] || titles.dashboard;
  document.getElementById("section-title").textContent = title;
  document.getElementById("section-subtitle").textContent = sub;
}

async function refreshAllData() {
  const [cfgSnap, tourneySnap, usersSnap, matchesSnap, logsSnap, rewardsSnap] = await Promise.all([
    getDoc(doc(state.db, "appConfig", "global")),
    getDocs(collection(state.db, "tournaments")),
    getDocs(collection(state.db, "users")),
    getDocs(query(collection(state.db, "matches"), limit(500))),
    getDocs(query(collection(state.db, "adminLogs"), orderBy("createdAt", "desc"), limit(100))),
    getDoc(doc(state.db, "rewardsConfig", "global")).catch(() => null)
  ]);

  if (cfgSnap.exists()) {
    const d = cfgSnap.data();
    state.appConfig = {
      matchDurationSec: Number(d.matchDurationSec || 180),
      enabledGameIds: Array.isArray(d.enabledGameIds) ? d.enabledGameIds : [],
      featuredGameId: d.featuredGameId || "block_puzzle",
      featuredTournamentId: d.featuredTournamentId || "",
      announcementText: d.announcementText || "",
      announcementActive: Boolean(d.announcementActive),
      gameOrder: Array.isArray(d.gameOrder) && d.gameOrder.length ? d.gameOrder : DEFAULT_GAMES.map((g) => g.id),
      gameTags: d.gameTags && typeof d.gameTags === "object" ? { ...d.gameTags } : {},
      maintenanceMode: Boolean(d.maintenanceMode),
      maintenanceMessage: d.maintenanceMessage || ""
    };
  }

  state.tournaments = tourneySnap.docs
    .map((s) => ({ id: s.id, ...s.data() }))
    .sort((a, b) => (b.createdAt?.toMillis?.() || 0) - (a.createdAt?.toMillis?.() || 0));

  state.users = usersSnap.docs.map((s) => ({ id: s.id, ...s.data() }));
  state.matches = matchesSnap.docs.map((s) => ({ id: s.id, ...s.data() }));
  state.logs = logsSnap.docs.map((s) => ({ id: s.id, ...s.data() }));

  // Sync games draft
  const knownIds = new Set(DEFAULT_GAMES.map((g) => g.id));
  const mergedOrder = state.appConfig.gameOrder.filter((id) => knownIds.has(id));
  for (const g of DEFAULT_GAMES) {
    if (!mergedOrder.includes(g.id)) mergedOrder.push(g.id);
  }
  state.gameOrderDraft = mergedOrder;
  state.enabledSetDraft = new Set(
    state.appConfig.enabledGameIds.length ? state.appConfig.enabledGameIds : DEFAULT_GAMES.map((g) => g.id)
  );
  state.gameTagsDraft = { ...state.appConfig.gameTags };

  // Rewards metadata
  if (rewardsSnap && rewardsSnap.exists()) {
    const r = rewardsSnap.data();
    document.getElementById("rewards-xp-target").value = r.xpTarget || 500;
    document.getElementById("rewards-offer-title").value = r.offerTitle || "";
    document.getElementById("rewards-offer-notes").value = r.offerNotes || "";
  }

  renderDashboard();
  renderTournaments();
  renderGamesConfig();
  renderUsers();
  renderAnnouncements();
  renderLogs();
}

function renderDashboard() {
  const dayAgoMs = Date.now() - 24 * 60 * 60 * 1000;
  const active24h = state.users.filter((u) => (u.updatedAt?.toMillis?.() || 0) >= dayAgoMs).length;
  const totalSignups = state.tournaments.reduce((sum, t) => sum + Number(t.playerCount || 0), 0);

  document.getElementById("stat-dau").textContent = String(active24h);
  document.getElementById("stat-players").textContent = String(state.users.length);
  document.getElementById("stat-matches").textContent = String(state.matches.length);
  document.getElementById("stat-signups").textContent = String(totalSignups);

  const tbody = document.getElementById("dashboard-logs-tbody");
  clear(tbody);
  const recent = state.logs.slice(0, 8);
  if (!recent.length) {
    tbody.appendChild(el("tr", {}, [el("td", { colspan: "5", className: "muted", textContent: "No admin activity logged yet." })]));
    return;
  }
  for (const log of recent) {
    tbody.appendChild(
      el("tr", {}, [
        el("td", { textContent: log.action || "—" }),
        el("td", { textContent: `${log.targetType || ""}: ${log.targetId || ""}` }),
        el("td", { textContent: log.details || "—" }),
        el("td", { textContent: log.actorOyaId || log.actorUid || "—" }),
        el("td", { textContent: formatDateTime(log.createdAt) })
      ])
    );
  }
}

function renderTournaments() {
  const q = document.getElementById("tourney-search").value.trim().toLowerCase();
  const statusFilter = document.getElementById("tourney-status-filter").value;
  const tbody = document.getElementById("tournaments-tbody");
  clear(tbody);

  const filtered = state.tournaments.filter((t) => {
    const matchQ = !q || (t.name || "").toLowerCase().includes(q) || (t.gameName || "").toLowerCase().includes(q);
    const matchStatus = statusFilter === "all" || t.status === statusFilter;
    return matchQ && matchStatus;
  });

  if (!filtered.length) {
    tbody.appendChild(el("tr", {}, [el("td", { colspan: "9", className: "muted", textContent: "No tournaments match your filter." })]));
    return;
  }

  for (const t of filtered) {
    const isFeatured = state.appConfig.featuredTournamentId === t.id || Boolean(t.featured);
    const statusClass =
      t.status === "active" ? "pill-lime" :
      t.status === "upcoming" ? "pill-purple" :
      t.status === "cancelled" ? "pill-danger" : "pill-muted";

    const actions = el("div", { className: "action-group" }, [
      el("button", { type: "button", className: "btn btn-surface btn-sm", textContent: "Edit", onClick: () => openTourneyForm(t) }),
      el("button", { type: "button", className: "btn btn-surface btn-sm", textContent: "Duplicate", onClick: () => duplicateTournament(t) }),
      el("button", { type: "button", className: "btn btn-purple btn-sm", textContent: isFeatured ? "Unfeature" : "Feature", onClick: () => toggleFeaturedTournament(t, !isFeatured) }),
      el("button", { type: "button", className: "btn btn-surface btn-sm", textContent: "Leaderboard", onClick: () => openEntries(t) }),
      t.status !== "cancelled"
        ? el("button", { type: "button", className: "btn btn-danger btn-sm", textContent: "Cancel", onClick: () => cancelTournament(t) })
        : null
    ]);

    tbody.appendChild(
      el("tr", {}, [
        el("td", { textContent: t.name || "—" }),
        el("td", { textContent: t.gameName || t.gameId || "—" }),
        el("td", { textContent: t.prizeDescription || "—" }),
        el("td", { textContent: Number(t.entryFee || 0) > 0 ? `${t.entryFee} OYA` : "Free" }),
        el("td", { textContent: `${t.playerCount || 0} / ${t.maxPlayers || 0}` }),
        el("td", { textContent: formatDateTime(t.startTime) }),
        el("td", {}, [el("span", { className: `pill ${statusClass}`, textContent: t.status || "upcoming" })]),
        el("td", {}, [isFeatured ? el("span", { className: "pill pill-gold", textContent: "HERO" }) : el("span", { className: "muted", textContent: "—" })]),
        el("td", {}, [actions])
      ])
    );
  }
}

function openTourneyForm(tourney = null) {
  document.getElementById("tourney-form-card").classList.remove("hidden");
  document.getElementById("tourney-form-title").textContent = tourney ? "Edit Tournament" : "Create Tournament";
  document.getElementById("tourney-id").value = tourney?.id || "";
  document.getElementById("tourney-name").value = tourney?.name || "";
  document.getElementById("tourney-game").value = tourney?.gameId || "block_puzzle";
  document.getElementById("tourney-prize").value = tourney?.prizeDescription || "";
  document.getElementById("tourney-fee").value = String(tourney?.entryFee ?? 0);
  document.getElementById("tourney-bonus-pool").value = String(tourney?.bonusPoolCoins ?? 0);
  document.getElementById("tourney-fee-pct").value = String(tourney?.platformFeePercent ?? 10);
  document.getElementById("tourney-max").value = String(tourney?.maxPlayers ?? 32);
  document.getElementById("tourney-status").value = tourney?.status || "upcoming";
  document.getElementById("tourney-start").value = toDatetimeLocalValue(tourney?.startTime);
  document.getElementById("tourney-end").value = toDatetimeLocalValue(
    tourney?.endTime || { toDate: () => new Date(Date.now() + 7200_000) }
  );
  document.getElementById("tourney-banner").value = tourney?.bannerUrl || "";
  document.getElementById("tourney-rules").value = tourney?.rules || "";
  document.getElementById("tourney-featured").checked = Boolean(
    tourney?.featured || (tourney?.id && state.appConfig.featuredTournamentId === tourney.id)
  );
  document.getElementById("tourney-form-card").scrollIntoView({ behavior: "smooth" });
}

async function saveTournament(e) {
  e.preventDefault();
  const id = document.getElementById("tourney-id").value.trim();
  const name = document.getElementById("tourney-name").value.trim();
  const gameId = document.getElementById("tourney-game").value;
  const gameName = DEFAULT_GAMES.find((g) => g.id === gameId)?.title || gameId;
  const prizeDescription = document.getElementById("tourney-prize").value.trim();
  const entryFee = Math.max(0, Math.min(10000, Number(document.getElementById("tourney-fee").value || 0)));
  const bonusPoolCoins = Math.max(0, Math.min(1000000, Number(document.getElementById("tourney-bonus-pool").value || 0)));
  const platformFeePercent = Math.max(0, Math.min(30, Number(document.getElementById("tourney-fee-pct").value ?? 10)));
  const maxPlayers = Math.max(2, Math.min(1000, Number(document.getElementById("tourney-max").value || 32)));
  const status = document.getElementById("tourney-status").value;
  const startDate = new Date(document.getElementById("tourney-start").value);
  const endDate = new Date(document.getElementById("tourney-end").value);
  const bannerUrl = document.getElementById("tourney-banner").value.trim();
  const rules = document.getElementById("tourney-rules").value.trim();
  const featured = document.getElementById("tourney-featured").checked;

  if (!isSafeHttpUrl(bannerUrl)) {
    showToast("Banner URL must start with https:// or http://");
    return;
  }
  if (endDate < startDate) {
    showToast("End time must be after start time");
    return;
  }

  const payload = {
    visibility: "public",
    name: name.slice(0, 80),
    gameId,
    gameName,
    prizeDescription: prizeDescription.slice(0, 200),
    entryFee: Math.trunc(entryFee),
    bonusPoolCoins: Math.trunc(bonusPoolCoins),
    platformFeePercent: Math.trunc(platformFeePercent),
    rules: rules.slice(0, 1000),
    bannerUrl: bannerUrl.slice(0, 400),
    featured,
    maxPlayers: Math.trunc(maxPlayers),
    status,
    startTime: Timestamp.fromDate(startDate),
    endTime: Timestamp.fromDate(endDate),
    updatedAt: serverTimestamp()
  };

  let targetId = id;
  if (id) {
    await updateDoc(doc(state.db, "tournaments", id), payload);
    await writeAuditLog("Updated tournament", "tournament", id, `${name} [${status}]`);
  } else {
    const ref = await addDoc(collection(state.db, "tournaments"), {
      ...payload,
      playerCount: 0,
      createdBy: state.user.uid,
      createdAt: serverTimestamp()
    });
    targetId = ref.id;
    await writeAuditLog("Created tournament", "tournament", ref.id, `${name} (${gameName})`);
  }

  if (featured) {
    await setDoc(doc(state.db, "appConfig", "global"), {
      matchDurationSec: state.appConfig.matchDurationSec,
      enabledGameIds: state.appConfig.enabledGameIds,
      featuredGameId: state.appConfig.featuredGameId,
      featuredTournamentId: targetId,
      updatedBy: state.user.uid,
      updatedAt: serverTimestamp()
    }, { merge: true });
  }

  document.getElementById("tourney-form-card").classList.add("hidden");
  showToast(id ? "Tournament updated" : "Tournament created");
  await refreshAllData();
}

async function duplicateTournament(t) {
  const start = new Date(Date.now() + 24 * 3600_000);
  const end = new Date(start.getTime() + 2 * 3600_000);
  const ref = await addDoc(collection(state.db, "tournaments"), {
    visibility: "public",
    name: `${t.name} Copy`.slice(0, 80),
    gameId: t.gameId,
    gameName: t.gameName,
    prizeDescription: t.prizeDescription,
    entryFee: Number(t.entryFee || 0),
    bonusPoolCoins: Number(t.bonusPoolCoins || 0),
    platformFeePercent: Number(t.platformFeePercent ?? 10),
    rules: t.rules || "",
    bannerUrl: isSafeHttpUrl(t.bannerUrl || "") ? (t.bannerUrl || "") : "",
    featured: false,
    maxPlayers: Number(t.maxPlayers || 32),
    playerCount: 0,
    status: "upcoming",
    startTime: Timestamp.fromDate(start),
    endTime: Timestamp.fromDate(end),
    createdBy: state.user.uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  await writeAuditLog("Duplicated tournament", "tournament", ref.id, `From ${t.name}`);
  showToast("Tournament duplicated as upcoming");
  await refreshAllData();
}

async function toggleFeaturedTournament(t, makeFeatured) {
  await updateDoc(doc(state.db, "tournaments", t.id), {
    featured: makeFeatured,
    updatedAt: serverTimestamp()
  });
  await setDoc(doc(state.db, "appConfig", "global"), {
    matchDurationSec: state.appConfig.matchDurationSec,
    enabledGameIds: state.appConfig.enabledGameIds,
    featuredGameId: state.appConfig.featuredGameId,
    featuredTournamentId: makeFeatured ? t.id : "",
    updatedBy: state.user.uid,
    updatedAt: serverTimestamp()
  }, { merge: true });
  await writeAuditLog(makeFeatured ? "Featured tournament" : "Unfeatured tournament", "tournament", t.id, t.name);
  showToast(makeFeatured ? `${t.name} pinned to hero banner` : "Removed from hero banner");
  await refreshAllData();
}

async function cancelTournament(t) {
  if (!window.confirm(`Cancel "${t.name}"?`)) return;
  await updateDoc(doc(state.db, "tournaments", t.id), {
    status: "cancelled",
    featured: false,
    updatedAt: serverTimestamp()
  });
  await writeAuditLog("Cancelled tournament", "tournament", t.id, t.name);
  showToast("Tournament cancelled");
  await refreshAllData();
}

async function openEntries(t) {
  const card = document.getElementById("tourney-entries-card");
  card.classList.remove("hidden");
  document.getElementById("tourney-entries-title").textContent = `${t.name} — Players & Leaderboard`;
  const tbody = document.getElementById("entries-tbody");
  clear(tbody);

  const snap = await getDocs(
    query(collection(state.db, "tournaments", t.id, "entries"), orderBy("score", "desc"), limit(100))
  );
  if (snap.empty) {
    tbody.appendChild(el("tr", {}, [el("td", { colspan: "5", className: "muted", textContent: "No players joined yet." })]));
    return;
  }
  snap.docs.forEach((docSnap, idx) => {
    const entry = docSnap.data();
    const isWinner = t.winnerOyaId && t.winnerOyaId === entry.oyaId;
    tbody.appendChild(
      el("tr", {}, [
        el("td", { textContent: `#${idx + 1}` }),
        el("td", { textContent: `@${entry.oyaId || entry.userId}` }),
        el("td", { textContent: `LVL ${entry.level || 1}` }),
        el("td", { textContent: String(entry.score || 0) }),
        el("td", {}, [
          isWinner
            ? el("span", { className: "pill pill-gold", textContent: "WINNER" })
            : el("button", {
                type: "button",
                className: "btn btn-lime btn-sm",
                textContent: "Mark Winner",
                onClick: async () => {
                  await updateDoc(doc(state.db, "tournaments", t.id), {
                    winnerOyaId: String(entry.oyaId || "").slice(0, 20),
                    status: "completed",
                    updatedAt: serverTimestamp()
                  });
                  await writeAuditLog("Marked tournament winner", "tournament", t.id, `@${entry.oyaId}`);
                  showToast(`@${entry.oyaId} marked as winner`);
                  await refreshAllData();
                }
              })
        ])
      ])
    );
  });
  card.scrollIntoView({ behavior: "smooth" });
}

function renderGamesConfig() {
  const featuredSelect = document.getElementById("config-featured-game");
  clear(featuredSelect);
  for (const g of DEFAULT_GAMES) {
    featuredSelect.appendChild(el("option", { value: g.id, textContent: g.title }));
  }
  featuredSelect.value = state.appConfig.featuredGameId || "block_puzzle";
  document.getElementById("config-duration").value = String(state.appConfig.matchDurationSec || 180);

  const tbody = document.getElementById("games-tbody");
  clear(tbody);
  state.gameOrderDraft.forEach((gameId, idx) => {
    const game = DEFAULT_GAMES.find((g) => g.id === gameId);
    if (!game) return;
    const tagInput = el("input", {
      type: "text",
      maxlength: "16",
      value: state.gameTagsDraft[gameId] || game.defaultTag
    });
    tagInput.addEventListener("input", () => {
      state.gameTagsDraft[gameId] = tagInput.value.trim();
    });

    const toggle = el("input", { type: "checkbox" });
    toggle.checked = state.enabledSetDraft.has(gameId);
    toggle.addEventListener("change", () => {
      if (toggle.checked) state.enabledSetDraft.add(gameId);
      else state.enabledSetDraft.delete(gameId);
    });

    tbody.appendChild(
      el("tr", {}, [
        el("td", { textContent: String(idx + 1) }),
        el("td", { textContent: game.title }),
        el("td", {}, [tagInput]),
        el("td", {}, [toggle]),
        el("td", {}, [
          el("div", { className: "action-group" }, [
            el("button", {
              type: "button",
              className: "btn btn-surface btn-sm",
              textContent: "↑",
              disabled: idx === 0 ? "disabled" : null,
              onClick: () => {
                if (idx === 0) return;
                [state.gameOrderDraft[idx - 1], state.gameOrderDraft[idx]] = [state.gameOrderDraft[idx], state.gameOrderDraft[idx - 1]];
                renderGamesConfig();
              }
            }),
            el("button", {
              type: "button",
              className: "btn btn-surface btn-sm",
              textContent: "↓",
              disabled: idx === state.gameOrderDraft.length - 1 ? "disabled" : null,
              onClick: () => {
                if (idx >= state.gameOrderDraft.length - 1) return;
                [state.gameOrderDraft[idx + 1], state.gameOrderDraft[idx]] = [state.gameOrderDraft[idx], state.gameOrderDraft[idx + 1]];
                renderGamesConfig();
              }
            })
          ])
        ])
      ])
    );
  });
}

async function saveGamesConfig() {
  const featuredGameId = document.getElementById("config-featured-game").value || "block_puzzle";
  const enabledGameIds = state.gameOrderDraft.filter((id) => state.enabledSetDraft.has(id));
  await setDoc(doc(state.db, "appConfig", "global"), {
    matchDurationSec: 180,
    enabledGameIds: enabledGameIds.slice(0, 20),
    featuredGameId,
    featuredTournamentId: state.appConfig.featuredTournamentId || "",
    announcementText: state.appConfig.announcementText || "",
    announcementActive: Boolean(state.appConfig.announcementActive),
    gameOrder: state.gameOrderDraft.slice(0, 20),
    gameTags: state.gameTagsDraft,
    maintenanceMode: Boolean(state.appConfig.maintenanceMode),
    maintenanceMessage: state.appConfig.maintenanceMessage || "",
    updatedBy: state.user.uid,
    updatedAt: serverTimestamp()
  }, { merge: true });
  await writeAuditLog("Updated games config", "appConfig", "global", `Featured=${featuredGameId}, enabled=${enabledGameIds.length}`);
  showToast("Games grid saved");
  await refreshAllData();
}

function renderUsers() {
  const q = document.getElementById("user-search").value.trim().toLowerCase();
  const flaggedOnly = Boolean(document.getElementById("user-flagged-only")?.checked);
  const tbody = document.getElementById("users-tbody");
  clear(tbody);
  const filtered = state.users.filter((u) => {
    if (flaggedOnly && !u.flaggedForReview) return false;
    if (!q) return true;
    return (
      (u.oyaId || "").toLowerCase().includes(q) ||
      (u.displayName || "").toLowerCase().includes(q) ||
      (u.email || "").toLowerCase().includes(q) ||
      (u.flagReason || "").toLowerCase().includes(q)
    );
  });
  const flaggedCount = state.users.filter((u) => Boolean(u.flaggedForReview)).length;
  document.getElementById("users-count-label").textContent =
    flaggedCount > 0 ? `${filtered.length} players • ${flaggedCount} flagged` : `${filtered.length} players`;

  if (!filtered.length) {
    tbody.appendChild(el("tr", {}, [el("td", { colspan: "7", className: "muted", textContent: "No players found." })]));
    return;
  }

  for (const u of filtered) {
    const isBanned = Boolean(u.suspended);
    const isFlagged = Boolean(u.flaggedForReview);
    const statusChildren = [
      el("span", { className: `pill ${isBanned ? "pill-danger" : "pill-lime"}`, textContent: isBanned ? "BANNED" : "ACTIVE" })
    ];
    if (isFlagged) {
      statusChildren.push(
        el("span", {
          className: "pill pill-danger",
          style: "margin-left:6px;",
          title: u.flagReason || "Flagged by anti-cheat verifier",
          textContent: "FLAGGED"
        })
      );
    }

    const actions = [
      el("button", {
        type: "button",
        className: `btn btn-sm ${isBanned ? "btn-lime" : "btn-danger"}`,
        textContent: isBanned ? "Unban" : "Ban",
        onClick: () => toggleUserBan(u, !isBanned)
      })
    ];
    if (isFlagged) {
      actions.push(
        el("button", {
          type: "button",
          className: "btn btn-sm btn-surface",
          textContent: "Clear Flag",
          onClick: () => clearUserFlag(u)
        })
      );
    }

    const playerCell = el("td", {}, [
      el("div", { textContent: `@${u.oyaId || "—"} (${u.displayName || ""})` }),
      isFlagged && u.flagReason
        ? el("div", { className: "muted", style: "font-size:12px;", textContent: `Flag: ${u.flagReason}` })
        : null
    ]);

    tbody.appendChild(
      el("tr", {}, [
        playerCell,
        el("td", { textContent: u.email || "—" }),
        el("td", { textContent: String(u.coins ?? 0) }),
        el("td", { textContent: `${u.xp ?? 0} XP / LVL ${u.level ?? 1}` }),
        el("td", { textContent: `${u.wins ?? 0}W / ${u.gamesPlayed ?? 0}G` }),
        el("td", {}, statusChildren),
        el("td", {}, [el("div", { className: "action-group" }, actions)])
      ])
    );
  }
}

async function clearUserFlag(target) {
  if (!window.confirm(`Clear anti-cheat review flag for @${target.oyaId}?`)) return;
  const batch = writeBatch(state.db);
  batch.update(doc(state.db, "users", target.id), {
    flaggedForReview: false,
    flagReason: "",
    updatedAt: serverTimestamp()
  });
  batch.update(doc(state.db, "players", target.id), {
    flaggedForReview: false,
    flagReason: "",
    updatedAt: serverTimestamp()
  });
  await batch.commit();
  await writeAuditLog("Cleared anti-cheat flag", "user", target.id, `@${target.oyaId}`);
  showToast(`Flag cleared for @${target.oyaId}`);
  await refreshAllData();
}

async function toggleUserBan(target, suspended) {
  const label = suspended ? "Ban" : "Unban";
  if (!window.confirm(`${label} @${target.oyaId}?`)) return;
  const batch = writeBatch(state.db);
  batch.update(doc(state.db, "users", target.id), {
    suspended,
    updatedAt: serverTimestamp()
  });
  batch.update(doc(state.db, "players", target.id), {
    suspended,
    updatedAt: serverTimestamp()
  });
  await batch.commit();
  await writeAuditLog(suspended ? "Banned user" : "Unbanned user", "user", target.id, `@${target.oyaId}`);
  showToast(`@${target.oyaId} ${suspended ? "banned" : "unbanned"}`);
  await refreshAllData();
}

function renderStreakSchedule() {
  const grid = document.getElementById("rewards-streak-grid");
  clear(grid);
  for (const d of STREAK_SCHEDULE) {
    grid.appendChild(
      el("div", { className: `streak-day-card${d.jackpot ? " jackpot" : ""}` }, [
        el("strong", { textContent: d.jackpot ? "DAY 7 JACKPOT" : `DAY ${d.day}` }),
        el("div", { className: "coins", textContent: `+${d.coins} OYA` }),
        el("div", { className: "xp", textContent: `+${d.xp} XP` })
      ])
    );
  }
}

async function saveRewardsMetadata() {
  const xpTarget = Math.max(100, Math.min(5000, Number(document.getElementById("rewards-xp-target").value || 500)));
  const offerTitle = document.getElementById("rewards-offer-title").value.trim().slice(0, 100);
  const offerNotes = document.getElementById("rewards-offer-notes").value.trim().slice(0, 300);
  await setDoc(doc(state.db, "rewardsConfig", "global"), {
    xpTarget: Math.trunc(xpTarget),
    offerTitle,
    offerNotes,
    updatedBy: state.user.uid,
    updatedAt: serverTimestamp()
  }, { merge: true });
  await writeAuditLog("Updated rewards metadata", "rewardsConfig", "global", offerTitle || `XP target ${xpTarget}`);
  showToast("Rewards metadata saved");
  await refreshAllData();
}

function renderAnnouncements() {
  const textEl = document.getElementById("announcement-text");
  const activeEl = document.getElementById("announcement-active");
  const preview = document.getElementById("announcement-preview");
  textEl.value = state.appConfig.announcementText || "";
  activeEl.checked = Boolean(state.appConfig.announcementActive);
  if (state.appConfig.announcementActive && state.appConfig.announcementText) {
    preview.textContent = `Live preview: ${state.appConfig.announcementText}`;
    preview.classList.remove("hidden");
  } else {
    preview.classList.add("hidden");
  }
}

async function saveAnnouncement(active, textOverride = null) {
  const text = (textOverride !== null ? textOverride : document.getElementById("announcement-text").value).trim().slice(0, 240);
  await setDoc(doc(state.db, "appConfig", "global"), {
    matchDurationSec: state.appConfig.matchDurationSec,
    enabledGameIds: state.appConfig.enabledGameIds,
    featuredGameId: state.appConfig.featuredGameId,
    announcementText: text,
    announcementActive: Boolean(active && text.length > 0),
    updatedBy: state.user.uid,
    updatedAt: serverTimestamp()
  }, { merge: true });
  await writeAuditLog(active ? "Published announcement" : "Disabled announcement", "appConfig", "global", text || "Cleared");
  showToast(active ? "Announcement published" : "Announcement disabled");
  await refreshAllData();
}

function renderLogs() {
  const q = document.getElementById("log-search").value.trim().toLowerCase();
  const tbody = document.getElementById("logs-tbody");
  clear(tbody);
  const filtered = state.logs.filter((l) => {
    if (!q) return true;
    return [l.action, l.targetType, l.targetId, l.details, l.actorOyaId]
      .some((v) => String(v || "").toLowerCase().includes(q));
  });
  if (!filtered.length) {
    tbody.appendChild(el("tr", {}, [el("td", { colspan: "6", className: "muted", textContent: "No log entries found." })]));
    return;
  }
  for (const l of filtered) {
    tbody.appendChild(
      el("tr", {}, [
        el("td", { textContent: l.action || "—" }),
        el("td", { textContent: l.targetType || "—" }),
        el("td", { textContent: l.targetId || "—" }),
        el("td", { textContent: l.details || "—" }),
        el("td", { textContent: l.actorOyaId || l.actorUid || "—" }),
        el("td", { textContent: formatDateTime(l.createdAt) })
      ])
    );
  }
}

function wireEvents() {
  // Sidebar navigation
  document.querySelectorAll(".nav-item").forEach((btn) => {
    btn.addEventListener("click", () => switchSection(btn.dataset.section));
  });
  document.querySelectorAll("[data-goto]").forEach((btn) => {
    btn.addEventListener("click", () => switchSection(btn.dataset.goto));
  });

  document.getElementById("refresh-all-btn").addEventListener("click", () => {
    refreshAllData().then(() => showToast("Data refreshed")).catch((err) => showToast(err.message));
  });

  // Auth handlers
  document.getElementById("email-login-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    hideError();
    if (!state.auth) {
      showError("Configure admin-web/config.js first.");
      return;
    }
    const email = document.getElementById("login-email").value.trim();
    const pass = document.getElementById("login-password").value;
    try {
      await signInWithEmailAndPassword(state.auth, email, pass);
    } catch (err) {
      showError(err.message || "Email sign-in failed. Ensure Email/Password is enabled in Firebase Auth.");
    }
  });

  document.getElementById("google-login-btn").addEventListener("click", async () => {
    hideError();
    if (!state.auth) {
      showError("Configure admin-web/config.js first.");
      return;
    }
    try {
      await signInWithPopup(state.auth, new GoogleAuthProvider());
    } catch (err) {
      showError(err.message || "Google sign-in failed.");
    }
  });

  document.getElementById("logout-btn").addEventListener("click", () => signOut(state.auth));
  document.getElementById("denied-signout-btn").addEventListener("click", () => signOut(state.auth));

  // Tournaments
  const gameSelect = document.getElementById("tourney-game");
  for (const g of DEFAULT_GAMES) {
    gameSelect.appendChild(el("option", { value: g.id, textContent: g.title }));
  }
  document.getElementById("new-tourney-btn").addEventListener("click", () => openTourneyForm(null));
  document.getElementById("close-tourney-form-btn").addEventListener("click", () => {
    document.getElementById("tourney-form-card").classList.add("hidden");
  });
  document.getElementById("close-entries-btn").addEventListener("click", () => {
    document.getElementById("tourney-entries-card").classList.add("hidden");
  });
  document.getElementById("tourney-form").addEventListener("submit", (e) => {
    saveTournament(e).catch((err) => showToast(err.message));
  });
  document.getElementById("tourney-search").addEventListener("input", renderTournaments);
  document.getElementById("tourney-status-filter").addEventListener("change", renderTournaments);

  // Games
  document.getElementById("save-games-btn").addEventListener("click", () => {
    saveGamesConfig().catch((err) => showToast(err.message));
  });

  // Users
  document.getElementById("user-search").addEventListener("input", renderUsers);
  document.getElementById("user-flagged-only")?.addEventListener("change", renderUsers);

  // Rewards
  document.getElementById("save-rewards-btn").addEventListener("click", () => {
    saveRewardsMetadata().catch((err) => showToast(err.message));
  });

  // Announcements
  document.getElementById("announcement-form").addEventListener("submit", (e) => {
    e.preventDefault();
    const active = document.getElementById("announcement-active").checked;
    saveAnnouncement(active).catch((err) => showToast(err.message));
  });
  document.getElementById("clear-announcement-btn").addEventListener("click", () => {
    saveAnnouncement(false, "").catch((err) => showToast(err.message));
  });

  // Logs
  document.getElementById("log-search").addEventListener("input", renderLogs);
}

async function bootstrap() {
  renderStreakSchedule();
  wireEvents();

  const cfg = await loadConfigModule();
  if (!cfg || !cfg.firebase?.apiKey || cfg.firebase.apiKey.includes("YOUR_")) {
    document.getElementById("config-warning").classList.remove("hidden");
    return;
  }
  state.config = cfg;

  const app = initializeApp(cfg.firebase);
  state.auth = getAuth(app);
  state.db = getFirestore(app, cfg.databaseId);

  onAuthStateChanged(state.auth, async (user) => {
    const authView = document.getElementById("auth-view");
    const deniedView = document.getElementById("denied-view");
    const shell = document.getElementById("app-shell");

    if (!user) {
      state.user = null;
      authView.classList.remove("hidden");
      deniedView.classList.add("hidden");
      shell.classList.add("hidden");
      return;
    }

    const allowed = await verifyServerAdmin(user);
    if (!allowed) {
      document.getElementById("denied-message").textContent =
        `${user.email || "This account"} is not authorized to access the OYA PLAY admin console.`;
      authView.classList.add("hidden");
      deniedView.classList.remove("hidden");
      shell.classList.add("hidden");
      return;
    }

    state.user = user;
    state.actorOyaId = (user.displayName || user.email?.split("@")[0] || "ADMIN").replace(/[^A-Za-z0-9_]/g, "").slice(0, 20) || "ADMIN";
    document.getElementById("admin-identity").textContent = user.email || user.uid;

    authView.classList.add("hidden");
    deniedView.classList.add("hidden");
    shell.classList.remove("hidden");

    try {
      await refreshAllData();
    } catch (err) {
      showToast(err.message || "Failed to load Firestore data");
    }
  });
}

bootstrap();
