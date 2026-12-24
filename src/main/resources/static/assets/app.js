import {
  LIST_PAGE_SIZE,
  api,
  getCsrf,
  unwrapList,
  unwrapPage
} from "./js/api.js";
import { formatHeaderToday, formatSyncTime, israelToday } from "./js/dates.js";
import {
  $,
  $$,
  avatar,
  clearPageError,
  clearPageWarning,
  handleForm,
  runButtonAction,
  showPageError,
  showPageWarning,
  wireDialogs
} from "./js/dom.js";
import { formatHomePulse, renderStats, renderViewChrome } from "./js/stats.js";
import {
  canManageTasks,
  canManageVehicles,
  canUseVehicles,
  isAdmin,
  parseHashView,
  state
} from "./js/state.js";
import { initEvents, openEvent, renderEvents } from "./js/views/events.js";
import { initMembers, renderMembers } from "./js/views/members.js";
import { initShopping, openShopping, renderShopping } from "./js/views/shopping.js";
import {
  initTasks,
  openTask,
  renderTasks,
  renderWeeklySchedule,
  renderWeeklyTasks
} from "./js/views/tasks.js";
import {
  initVehicles,
  openVehicleDialog,
  renderVehicles
} from "./js/views/vehicles.js";

let reloadQueued = false;

function setVehicleControlsDisabled(disabled) {
  [
    "#vehicleMonth",
    "#vehiclePrevMonth",
    "#vehicleNextMonth",
    "#vehicleTodayMonth"
  ].forEach(selector => {
    const el = $(selector);
    if (el) el.disabled = disabled;
  });
}

function updateTodayHeader() {
  const todayEl = $("#today");
  if (!todayEl) return;
  const now = new Date();
  todayEl.textContent = formatHeaderToday(now);
  todayEl.dateTime = israelToday(now);
}

function updateTruncationWarning() {
  if (state.view === "vehicles" || !state.truncatedViews?.[state.view]) {
    clearPageWarning();
    return;
  }
  showPageWarning(
    `הרשימה מכילה יותר מ־${LIST_PAGE_SIZE} פריטים — מוצגים ${LIST_PAGE_SIZE} הפריטים הראשונים בלבד.`
  );
}

async function loadVehicleBookings() {
  if (state.loading || !canUseVehicles(state.user)) return;
  state.loading = true;
  $("#refreshButton").disabled = true;
  setVehicleControlsDisabled(true);
  clearPageError();
  try {
    const bookings = await api(`/vehicles/bookings?month=${state.vehicleMonth}`);
    state.bookings = unwrapList(bookings);
    $("#lastSynced").textContent = formatSyncTime();
    render();
  } catch (error) {
    showPageError(error);
  } finally {
    state.loading = false;
    $("#refreshButton").disabled = false;
    setVehicleControlsDisabled(false);
    if (reloadQueued) {
      reloadQueued = false;
      loadData();
    }
  }
}

async function loadData(initial = false) {
  if (state.loading) {
    reloadQueued = true;
    return;
  }
  state.loading = true;
  $("#refreshButton").disabled = true;
  setVehicleControlsDisabled(true);
  clearPageError();

  if (initial || !state.loaded) {
    $("#loadingState").hidden = false;
    $("#emptyState").hidden = true;
    $("#tableContainer").hidden = true;
    $("#shoppingGrid").hidden = true;
    $("#eventsList").hidden = true;
    $("#weeklySchedulePanel").hidden = true;
  }

  try {
    updateTodayHeader();
    const user = await api("/me");
    const [tasksPayload, shoppingPayload, assignees, eventsPayload, weeklyStats] =
      await Promise.all([
        api(`/tasks?size=${LIST_PAGE_SIZE}&sort=id,asc`),
        api(`/shopping-items?size=${LIST_PAGE_SIZE}`),
        api("/members"),
        api(`/events?size=${LIST_PAGE_SIZE}&sort=eventDate,asc`),
        api("/tasks/statistics/weekly")
      ]);

    state.user = user;
    $("#vehicleNavigation").hidden = !canUseVehicles(user);
    if (!canUseVehicles(user) && state.view === "vehicles") {
      state.view = "tasks";
    }

    if (canUseVehicles(user)) {
      const [vehicles, bookings] = await Promise.all([
        api("/vehicles"),
        api(`/vehicles/bookings?month=${state.vehicleMonth}`)
      ]);
      state.vehicles = unwrapList(vehicles);
      state.bookings = unwrapList(bookings);
    } else {
      state.vehicles = [];
      state.bookings = [];
    }

    const tasksPage = unwrapPage(tasksPayload);
    const shoppingPage = unwrapPage(shoppingPayload);
    const eventsPage = unwrapPage(eventsPayload);

    state.weeklyStats = weeklyStats;
    state.tasks = tasksPage.items;
    state.shopping = shoppingPage.items;
    state.assignees = unwrapList(assignees);
    state.events = eventsPage.items;
    state.truncatedViews = {
      tasks: tasksPage.truncated,
      shopping: shoppingPage.truncated,
      events: eventsPage.truncated
    };
    state.loaded = true;

    const roleLabel = isAdmin(user)
      ? "מנהל"
      : canManageTasks(user)
        ? "אחראי משימות"
        : "בן / בת משפחה";
    $("#currentUsername").textContent = user.username;
    $("#currentRole").textContent = roleLabel;
    const accountBlock = $("#accountBlock");
    if (accountBlock) accountBlock.title = `${user.username} · ${roleLabel}`;
    $("#userAvatar").replaceWith(
      Object.assign(avatar(user.username), { id: "userAvatar" })
    );
    $("#adminNavigation").hidden = !isAdmin(user);
    $("#navTaskCount").textContent = state.tasks.filter(
      task => !task.completed
    ).length;
    $("#navTaskCount").title = "משימות פתוחות";
    $("#navShoppingCount").textContent = state.shopping.length;
    $("#navEventCount").textContent = state.events.length;
    $("#lastSynced").textContent = formatSyncTime();
    const homePulse = $("#homePulse");
    if (homePulse) homePulse.textContent = formatHomePulse(state);

    render();
    if ($("#memberDialog")?.open) {
      renderMembers({ onReload: loadData });
    }
  } catch (error) {
    showPageError(error);
    if (!state.loaded) {
      $("#boardCount").textContent = "לא הצלחנו לטעון את הלוח.";
    }
  } finally {
    state.loading = false;
    $("#loadingState").hidden = true;
    $("#refreshButton").disabled = false;
    setVehicleControlsDisabled(false);
    if (reloadQueued) {
      reloadQueued = false;
      loadData();
    }
  }
}

function updateClearFiltersButton() {
  const button = $("#clearFiltersButton");
  if (!button) return;
  const isSchedule = state.view === "tasks" && state.taskViewMode === "schedule";
  const hasQuery = Boolean($("#searchInput").value.trim());
  const hasTaskFilters =
    state.view === "tasks" &&
    !isSchedule &&
    ($("#dayFilter").value !== "all" ||
      $("#taskTypeFilter").value !== "all" ||
      state.filter !== "all");
  button.hidden =
    state.view === "vehicles" || isSchedule || (!hasQuery && !hasTaskFilters);
}

function clearFilters() {
  state.filter = "all";
  $("#searchInput").value = "";
  $("#dayFilter").value = "all";
  $("#taskTypeFilter").value = "all";
  render();
}

function showTableOrEmpty(count, filtered) {
  const shopping = state.view === "shopping";
  const events = state.view === "events";
  const tasksList = state.view === "tasks" && state.taskViewMode === "list";

  $("#tableContainer").hidden = !tasksList || count === 0;
  $("#shoppingGrid").hidden = !shopping || count === 0;
  $("#eventsList").hidden = !events || count === 0;
  $("#emptyState").hidden = count > 0;

  const canCreate = shopping || events || canManageTasks();
  const glyph = events ? "calendar" : shopping ? "shopping" : "tasks";

  $("#emptyIcon").setAttribute("href", `/assets/icons.svg#${glyph}`);
  $("#emptyTitle").textContent = filtered
    ? "לא נמצאו תוצאות מתאימות"
    : events
      ? "עוד אין אירועים בלוח"
      : shopping
        ? "יש מקום למה שחסר"
        : "מתחילים בלוח נקי";

  $("#emptyDescription").textContent = filtered
    ? "נסו חיפוש אחר, או נקו את הסינון."
    : events
      ? "מתכננים מפגש? הוסיפו אירוע ובחרו את המוזמנים."
      : shopping
        ? "חסר משהו בבית? הוסיפו אותו בשורה למעלה."
        : canManageTasks()
          ? "הוסיפו משימה ובחרו מי אחראי עליה."
          : "כשהמנהל יוסיף משימות, הן יופיעו כאן.";

  const button = $("#emptyAction");
  button.hidden = !filtered && !canCreate;
  button.textContent = filtered
    ? "ניקוי הסינון"
    : events
      ? "הוספת אירוע ראשון"
      : shopping
        ? "הוספת מוצר ראשון"
        : "הוספת משימה ראשונה";

  button.onclick = () => {
    if (filtered) {
      clearFilters();
      return;
    }
    if (events) {
      openEvent();
    } else if (shopping) {
      openShopping();
    } else {
      openTask();
    }
  };
}

function render() {
  const isTasks = state.view === "tasks";
  const isSchedule = isTasks && state.taskViewMode === "schedule";
  const isShopping = state.view === "shopping";
  const vehicles = state.view === "vehicles" && canUseVehicles();

  $("#weeklyTaskPanel").hidden = !isTasks || !state.loaded;
  if (isTasks && state.loaded) {
    renderWeeklyTasks();
  }

  $("#vehicleBoard").hidden = !vehicles;
  $("#quickShoppingForm").hidden = !isShopping || !state.loaded;
  $(".board-toolbar").hidden = vehicles || isSchedule;
  $(".stats-grid").hidden = vehicles;
  $("#weeklySchedulePanel").hidden = !isSchedule || !state.loaded;

  if (vehicles) {
    $("#tableContainer").hidden = true;
    $("#shoppingGrid").hidden = true;
    $("#eventsList").hidden = true;
    $("#taskViewToggle").hidden = true;
    updateTruncationWarning();
    renderVehicles({ onReload: loadData });
    return;
  }

  renderViewChrome(state);
  updateClearFiltersButton();
  updateTruncationWarning();
  if (!state.loaded) return;

  renderStats(state);
  if (isSchedule) {
    $("#tableContainer").hidden = true;
    $("#shoppingGrid").hidden = true;
    $("#eventsList").hidden = true;
    $("#emptyState").hidden = true;
    renderWeeklySchedule({ onReload: loadData });
  } else if (state.view === "events") {
    $("#tableContainer").hidden = true;
    $("#shoppingGrid").hidden = true;
    renderEvents({ onReload: loadData, onShowEmpty: showTableOrEmpty });
  } else if (isShopping) {
    $("#tableContainer").hidden = true;
    $("#eventsList").hidden = true;
    renderShopping({ onReload: loadData, onShowEmpty: showTableOrEmpty });
  } else {
    $("#shoppingGrid").hidden = true;
    $("#eventsList").hidden = true;
    renderTasks({ onReload: loadData, onShowEmpty: showTableOrEmpty });
  }
}

function setView(view, { updateHash = true } = {}) {
  if (view === "vehicles" && !canUseVehicles()) return;
  if (state.view !== view) {
    state.filter = "all";
    $("#searchInput").value = "";
    $("#dayFilter").value = "all";
    $("#taskTypeFilter").value = "all";
  }
  state.view = view;
  if (updateHash) {
    history.replaceState(null, "", `#${view}`);
  }
  render();
}

wireDialogs();

handleForm($("#confirmForm"), async () => {
  const action = state.pendingDelete;
  if (!action) return;
  await action();
  $("#confirmDialog").close();
  await loadData();
});

$$("[data-view]").forEach(button =>
  button.addEventListener("click", () => setView(button.dataset.view))
);
$$("[data-filter]").forEach(button =>
  button.addEventListener("click", () => {
    state.filter = button.dataset.filter;
    render();
  })
);
$$("[data-task-mode]").forEach(button =>
  button.addEventListener("click", () => {
    const mode = button.dataset.taskMode === "schedule" ? "schedule" : "list";
    state.taskViewMode = mode;
    render();
  })
);
$("#searchInput").addEventListener("input", render);
$("#dayFilter").addEventListener("change", render);
$("#taskTypeFilter").addEventListener("change", render);
$("#clearFiltersButton")?.addEventListener("click", clearFilters);
$("#refreshButton").addEventListener("click", () => loadData());
$("#primaryAction").addEventListener("click", () => {
  if (state.view === "vehicles") {
    if (canManageVehicles()) openVehicleDialog();
  } else if (state.view === "events") {
    openEvent();
  } else if (state.view === "shopping") {
    openShopping();
  } else {
    openTask();
  }
});
$("#logoutButton").addEventListener("click", event =>
  runButtonAction(event.currentTarget, async () => {
    const csrf = await getCsrf();
    const form = document.createElement("form");
    form.method = "post";
    form.action = "/logout";
    form.hidden = true;
    const input = document.createElement("input");
    input.name = csrf.parameterName;
    input.value = csrf.token;
    form.append(input);
    document.body.append(form);
    form.submit();
  })
);
window.addEventListener("hashchange", () =>
  setView(parseHashView(location.hash), { updateHash: false })
);

initTasks({ onReload: loadData });
initShopping({ onReload: loadData });
initEvents({ onReload: loadData });
initVehicles({
  onReload: loadData,
  onReloadBookings: loadVehicleBookings,
  onRender: render
});
initMembers({ onReload: loadData });

updateTodayHeader();
render();
loadData(true);
