"use strict";

const assert = require("node:assert/strict");
const { loadEsm } = require("./esm-loader.cjs");

async function run() {
  const dates = await loadEsm("src/main/resources/static/assets/js/dates.js");
  const apiMod = await loadEsm("src/main/resources/static/assets/js/api.js");
  const tasksMod = await loadEsm(
    "src/main/resources/static/assets/js/views/tasks.js"
  );
  const shoppingMod = await loadEsm(
    "src/main/resources/static/assets/js/views/shopping.js"
  );
  const eventsMod = await loadEsm(
    "src/main/resources/static/assets/js/views/events.js"
  );

  const domMod = await loadEsm("src/main/resources/static/assets/js/dom.js");
  const statsMod = await loadEsm("src/main/resources/static/assets/js/stats.js");
  const stateMod = await loadEsm("src/main/resources/static/assets/js/state.js");

  // dates.js
  assert.equal(dates.toHebrewNumber(1), "א׳");
  assert.equal(dates.toHebrewNumber(15), "ט״ו");
  assert.equal(dates.toHebrewNumber(16), "ט״ז");
  assert.equal(dates.toHebrewNumber(27), "כ״ז");
  assert.equal(dates.toHebrewNumber(787), "תשפ״ז");

  const hebrewDate = dates.formatHebrewDateFromIso("2026-11-19");
  assert.ok(hebrewDate.includes("ה׳תשפ״ז"), "formats Hebrew year");
  assert.equal(dates.formatHebrewDateFromIso(""), "");

  assert.equal(dates.dayIndex("SUNDAY"), 0);
  assert.equal(dates.dayIndex("friday"), 5);
  assert.equal(dates.dayIndex("יום שלישי"), 2);
  assert.equal(dates.dayIndex("שבת"), 6);
  assert.equal(dates.dayIndex("unknown"), -1);
  assert.equal(dates.dayLabel("MONDAY"), "יום שני");
  assert.equal(dates.dayLabel(""), "לא נקבע יום");

  assert.equal(dates.formatIsoAsDisplayDate("2026-11-19"), "19/11/2026");
  assert.equal(dates.formatIsoAsDisplayDate(""), "");

  assert.equal(dates.shiftYearMonth("2026-12", 1), "2027-01");
  assert.equal(dates.shiftYearMonth("2026-01", -1), "2025-12");
  assert.equal(dates.shiftYearMonth("0001-01", -1), "0001-01");
  assert.equal(dates.shiftYearMonth("9999-12", 1), "9999-12");

  // api.js
  assert.equal(
    apiMod.errorMessage(400, { message: "Current password is incorrect" }),
    "הסיסמה הנוכחית אינה נכונה."
  );
  assert.equal(
    apiMod.errorMessage(400, { detail: "Invalid month" }),
    "החודש שנבחר אינו תקין."
  );
  assert.equal(
    apiMod.errorMessage(400, { name: "Task name is required" }),
    "צריך למלא שם למשימה."
  );
  assert.equal(
    apiMod.errorMessage(400, {
      detail: "Validation failed",
      errors: { description: "Description is required" }
    }),
    "צריך למלא תיאור לאירוע."
  );
  assert.deepEqual(
    apiMod.errorMessage(400, {
      detail: "At least one day of the week is required for weekly tasks"
    }),
    "צריך לבחור לפחות יום אחד בשבוע למשימה השבועית."
  );
  assert.deepEqual(
    apiMod.errorMessage(400, {
      detail: "Exactly one day of the week is required when updating a weekly task"
    }),
    "בעדכון משימה שבועית אפשר לבחור יום אחד בלבד."
  );
  assert.deepEqual(
    apiMod.errorMessage(400, {
      detail: "Days of the week should not be provided for one-time tasks"
    }),
    "למשימה חד־פעמית יש לבחור תאריך בלבד."
  );
  assert.equal(
    apiMod.errorMessage(400, {
      productName: "Product name must be at most 100 characters"
    }),
    "שם המוצר יכול להכיל עד 100 תווים."
  );
  assert.equal(
    apiMod.errorMessage(400, {
      description: "Description must be at most 500 characters"
    }),
    "תיאור האירוע יכול להכיל עד 500 תווים."
  );
  assert.equal(
    apiMod.errorMessage(409, {
      detail: "Could not create member: conflicting account data"
    }),
    "שם המשתמש הזה כבר קיים. בחרו שם אחר."
  );
  assert.equal(
    apiMod.errorMessage(403, {
      detail: "Cannot change the demo account password"
    }),
    "אי אפשר לשנות את הסיסמה של חשבון ההדגמה."
  );
  assert.equal(
    apiMod.errorMessage(403, {
      detail: "Cannot delete the demo account"
    }),
    "אי אפשר למחוק את חשבון ההדגמה."
  );
  assert.equal(
    apiMod.errorMessage(403, {
      detail: "Only the assigned member can complete this task"
    }),
    "רק בן או בת המשפחה שהמשימה משויכת אליהם יכולים לסמן אותה כבוצעה."
  );

  // getCsrf() redirects to login when session expired (401)
  const originalFetch = globalThis.fetch;
  const originalLocation = globalThis.location;
  let redirectedTo = null;
  try {
    globalThis.fetch = async () => ({
      status: 401,
      ok: false,
      redirected: false,
      url: "http://localhost/csrf"
    });
    globalThis.location = {
      assign(url) {
        redirectedTo = url;
      }
    };
    await assert.rejects(() => apiMod.getCsrf(), /ההתחברות הסתיימה/);
    assert.equal(redirectedTo, "/login.html?expired");
  } finally {
    globalThis.fetch = originalFetch;
    globalThis.location = originalLocation;
  }

  for (const status of [400, 401, 403, 404, 409, 500]) {
    assert.ok(apiMod.errorMessage(status, null).length > 0);
  }

  assert.deepEqual(apiMod.unwrapList([1, 2]), [1, 2]);
  assert.deepEqual(apiMod.unwrapList({ content: [3, 4] }), [3, 4]);
  assert.deepEqual(apiMod.unwrapList(null), []);

  assert.deepEqual(apiMod.unwrapPage({ content: [1, 2], totalPages: 1, totalElements: 2 }), {
    items: [1, 2],
    totalPages: 1,
    totalElements: 2,
    truncated: false
  });
  assert.deepEqual(apiMod.unwrapPage({ content: [1], totalPages: 3, totalElements: 1200 }), {
    items: [1],
    totalPages: 3,
    totalElements: 1200,
    truncated: true
  });
  assert.deepEqual(
    apiMod.unwrapPage({ content: [1], page: { totalPages: 2, totalElements: 600 } }),
    {
      items: [1],
      totalPages: 2,
      totalElements: 600,
      truncated: true
    }
  );

  // tasks.js
  const user = { id: 10, username: "dvir", role: "ADMIN" };
  const assignees = [
    { id: 10, username: "dvir" },
    { id: 20, username: "dana" }
  ];
  const sampleTasks = [
    {
      id: 1,
      name: "שטיפת רצפה",
      description: "בסלון",
      type: "ONETIME",
      taskDate: "2026-11-20",
      assigneeId: 10,
      completed: true
    },
    {
      id: 2,
      name: "הוצאת אשפה",
      description: "",
      type: "WEEKLY",
      day: "FRIDAY",
      assigneeId: 20,
      completed: false
    },
    {
      id: 3,
      name: "קניית לחם",
      description: "מאפייה",
      type: "ONETIME",
      taskDate: "2026-11-19",
      assigneeId: 10,
      completed: false
    }
  ];

  assert.equal(tasksMod.taskType(sampleTasks[0]), "ONETIME");
  assert.equal(tasksMod.taskType(sampleTasks[1]), "WEEKLY");
  assert.equal(tasksMod.taskDayIndex(sampleTasks[1]), 5);
  assert.equal(
    tasksMod.taskSortDate(sampleTasks[1], "2026-11-19"),
    "2026-11-20"
  );

  const openFirst = tasksMod.filterAndSortTasks(sampleTasks, {
    today: "2026-11-19",
    user,
    assignees
  });
  assert.deepEqual(
    openFirst.map(t => t.id),
    [3, 2, 1],
    "sorts open tasks before completed and by due date"
  );

  assert.deepEqual(
    tasksMod
      .filterAndSortTasks(sampleTasks, {
        filter: "mine",
        today: "2026-11-19",
        user,
        assignees
      })
      .map(t => t.id),
    [3, 1]
  );
  assert.deepEqual(
    tasksMod
      .filterAndSortTasks(sampleTasks, {
        type: "WEEKLY",
        day: "5",
        today: "2026-11-19",
        user,
        assignees
      })
      .map(t => t.id),
    [2]
  );
  assert.deepEqual(
    tasksMod
      .filterAndSortTasks(sampleTasks, {
        query: "מאפייה",
        filter: "open",
        today: "2026-11-19",
        user,
        assignees
      })
      .map(t => t.id),
    [3]
  );

  // shopping.js
  const nowMs = Date.parse("2026-11-19T12:00:00Z");
  assert.equal(
    shoppingMod.isStaleShoppingItem(
      { updatedAt: "2026-11-10T12:00:00Z" },
      nowMs
    ),
    true
  );
  assert.equal(
    shoppingMod.isStaleShoppingItem(
      { updatedAt: "2026-11-18T12:00:00Z" },
      nowMs
    ),
    false
  );
  assert.equal(
    shoppingMod.isStaleShoppingItem({ updatedAt: "invalid" }, nowMs),
    false
  );

  const filteredShopping = shoppingMod.filterShoppingItems(
    [
      { id: 1, productName: "חלב שקדים" },
      { id: 2, productName: "לחם" }
    ],
    "חלב"
  );
  assert.deepEqual(
    filteredShopping.map(item => item.id),
    [1]
  );

  // events.js
  const sortedEvents = eventsMod.filterAndSortEvents(
    [
      { id: 2, description: "יומולדת", eventDate: "2026-12-01" },
      { id: 1, description: "ארוחת ערב", eventDate: "2026-11-21" }
    ],
    ""
  );
  assert.deepEqual(
    sortedEvents.map(event => event.id),
    [1, 2]
  );
  assert.deepEqual(
    eventsMod.filterAndSortEvents(sortedEvents, "יומולדת").map(e => e.id),
    [2]
  );

  assert.deepEqual(
    eventsMod.resolveInviteeNames([10, 99], assignees),
    ["dvir", "משתמש 99"]
  );
  assert.deepEqual(eventsMod.resolveInviteeNames(null, assignees), []);

  // dates.getWeekDays & tasks.buildWeeklySchedule
  const weekDays = dates.getWeekDays("2026-11-25"); // Wednesday -> Sunday 22..Saturday 28
  assert.equal(weekDays.length, 7);
  assert.equal(weekDays[0].isoDate, "2026-11-22");
  assert.equal(weekDays[0].dayValue, "SUNDAY");
  assert.equal(weekDays[3].isToday, true);
  assert.equal(weekDays[6].isoDate, "2026-11-28");

  const scheduleTasks = [
    {
      id: 1,
      name: "כביסה",
      type: "WEEKLY",
      day: "SUNDAY",
      assigneeId: 10,
      completed: false
    },
    {
      id: 2,
      name: "קנייה לבית",
      type: "ONETIME",
      taskDate: "2026-11-25",
      assigneeId: 10,
      completed: true
    },
    {
      id: 3,
      name: "שבוע הבא",
      type: "ONETIME",
      taskDate: "2026-11-29",
      assigneeId: 20,
      completed: false
    },
    {
      id: 4,
      name: "משימה יתומה",
      type: "WEEKLY",
      day: "TUESDAY",
      assigneeId: null,
      completed: false
    }
  ];

  const schedule = tasksMod.buildWeeklySchedule(scheduleTasks, assignees, {
    today: "2026-11-25",
    currentUserId: 10
  });
  assert.equal(schedule.totalScheduled, 3, "excludes next-week one-time task");
  assert.equal(schedule.rows.length, 3, "dana, dvir, and unassigned");
  const dvirRow = schedule.rows.find(r => r.username === "dvir");
  assert.equal(dvirRow.isCurrentUser, true);
  assert.equal(dvirRow.cells[0][0].id, 1, "weekly task on Sunday");
  assert.equal(dvirRow.cells[3][0].id, 2, "one-time task on Wednesday");
  const danaRow = schedule.rows.find(r => r.username === "dana");
  assert.equal(danaRow.totalCount, 0);
  const unassignedRow = schedule.rows.find(r => r.isUnassigned);
  assert.equal(unassignedRow.cells[2][0].id, 4);

  // tasks.buildTaskPayload (multi-day weekly create vs single-day weekly update)
  assert.deepEqual(
    tasksMod.buildTaskPayload({
      name: "  שטיפה  ",
      description: "  בסלון ",
      assigneeId: "10",
      type: "ONETIME",
      taskDate: "2026-11-25"
    }),
    {
      name: "שטיפה",
      description: "בסלון",
      assigneeId: 10,
      type: "ONETIME",
      taskDate: "2026-11-25",
      days: null
    }
  );

  assert.deepEqual(
    tasksMod.buildTaskPayload({
      name: "כביסה",
      description: "",
      assigneeId: "10",
      type: "WEEKLY",
      selectedDays: ["SUNDAY", "WEDNESDAY", "SUNDAY"]
    }),
    {
      name: "כביסה",
      description: "",
      assigneeId: 10,
      type: "WEEKLY",
      taskDate: null,
      days: ["SUNDAY", "WEDNESDAY"]
    }
  );

  assert.throws(
    () =>
      tasksMod.buildTaskPayload({
        name: "כביסה",
        assigneeId: "10",
        type: "WEEKLY",
        selectedDays: []
      }),
    /לפחות יום אחד/
  );

  assert.deepEqual(
    tasksMod.buildTaskPayload({
      id: "42",
      name: "כביסה",
      description: "",
      assigneeId: "10",
      type: "WEEKLY",
      singleDay: "FRIDAY",
      selectedDays: ["SUNDAY", "WEDNESDAY"]
    }),
    {
      name: "כביסה",
      description: "",
      assigneeId: 10,
      type: "WEEKLY",
      taskDate: null,
      days: ["FRIDAY"]
    }
  );

  // dates.js: greetings, short month parts, event countdowns, weekStart sync
  assert.equal(dates.getIsraelGreeting(new Date("2026-11-19T06:00:00Z")), "בוקר טוב"); // 08:00 IST
  assert.equal(dates.getIsraelGreeting(new Date("2026-11-19T11:00:00Z")), "צהריים טובים"); // 13:00 IST
  assert.equal(
    dates.getIsraelGreeting(new Date("2026-11-19T16:00:00Z")),
    "אחר הצהריים נעימים"
  ); // 18:00 IST
  assert.equal(dates.getIsraelGreeting(new Date("2026-11-19T19:00:00Z")), "ערב טוב"); // 21:00 IST
  assert.equal(dates.getIsraelGreeting(new Date("2026-11-19T00:00:00Z")), "לילה שקט"); // 02:00 IST

  const novParts = dates.formatShortMonthParts("2026-11-05");
  assert.equal(novParts.day, "5");
  assert.ok(novParts.month.length > 0, "returns short Hebrew month name");
  assert.deepEqual(dates.formatShortMonthParts(""), { day: "—", month: "" });

  assert.deepEqual(dates.formatEventCountdown("2026-11-19", "2026-11-19"), {
    label: "היום",
    kind: "today"
  });
  assert.deepEqual(dates.formatEventCountdown("2026-11-20", "2026-11-19"), {
    label: "מחר",
    kind: "soon"
  });
  assert.deepEqual(dates.formatEventCountdown("2026-11-24", "2026-11-19"), {
    label: "בעוד 5 ימים",
    kind: "soon"
  });
  assert.deepEqual(dates.formatEventCountdown("2026-12-01", "2026-11-19"), {
    label: "בעוד 12 ימים",
    kind: "upcoming"
  });
  assert.deepEqual(dates.formatEventCountdown("2026-11-18", "2026-11-19"), {
    label: "עבר",
    kind: "past"
  });
  assert.equal(dates.formatEventCountdown("invalid", "2026-11-19"), null);

  const syncedDays = dates.getWeekDays("2026-11-15", "2026-11-19");
  assert.equal(syncedDays[0].isoDate, "2026-11-15");
  assert.equal(syncedDays[4].isToday, true);
  assert.equal(syncedDays[6].isoDate, "2026-11-21");

  // api.js: expanded domain translations, dynamic regex, Jakarta defaults
  assert.equal(
    apiMod.errorMessage(400, { detail: "Cannot book past dates" }),
    "אי אפשר להזמין רכב לתאריכים שכבר עברו."
  );
  assert.equal(
    apiMod.errorMessage(403, { detail: "Cannot cancel booking" }),
    "אין לך הרשאה לבטל את ההזמנה הזאת."
  );
  assert.equal(
    apiMod.errorMessage(400, { detail: "Invalid year" }),
    "השנה שנבחרה אינה תקינה."
  );
  assert.equal(
    apiMod.errorMessage(400, { detail: "Invited user does not exist" }),
    "אחד המוזמנים שנבחרו כבר אינו קיים. רעננו את הרשימה."
  );
  assert.equal(
    apiMod.errorMessage(404, { detail: "Task not found among your assignments" }),
    "המשימה לא נמצאה בין המשימות שבאחריותך."
  );
  assert.equal(
    apiMod.errorMessage(404, { detail: "Booking not found" }),
    "ההזמנה כבר לא קיימת. רעננו את הלוח."
  );
  assert.equal(
    apiMod.errorMessage(400, { detail: "Invited user with ID 99 does not exist" }),
    "אחד המוזמנים שנבחרו כבר אינו קיים במערכת. רעננו ונסו שוב."
  );

  assert.equal(
    apiMod.translateFieldError("name", "must not be blank"),
    "שדה השם הוא שדה חובה."
  );
  assert.equal(
    apiMod.translateFieldError("quantity", "must be greater than 0"),
    "הכמות חייב להיות גדול מאפס."
  );
  assert.equal(
    apiMod.translateFieldError("name", "size must be between 0 and 100"),
    "השם יכול להכיל עד 100 תווים."
  );
  assert.equal(
    apiMod.translateFieldError("newPassword", "size must be between 8 and 72"),
    "הסיסמה החדשה חייב להכיל בין 8 ל־72 תווים."
  );
  assert.ok(
    !/[A-Za-z]/.test(apiMod.translateFieldError("username", "some unknown english message")),
    "unknown English field errors do not leak"
  );
  assert.ok(
    !/[A-Za-z]/.test(
      apiMod.errorMessage(400, {
        detail: "Validation failed",
        errors: { name: "unexpected validator error" }
      })
    ),
    "errorMessage never leaks unknown English validation messages"
  );

  // dom.js: memberTheme produces valid, deterministic palettes
  const dvirTheme = domMod.memberTheme("dvir");
  assert.equal(dvirTheme, domMod.memberTheme("dvir"), "memberTheme is deterministic");
  assert.ok(domMod.MEMBER_PALETTES.includes(dvirTheme));
  const distinctThemes = new Set(
    ["dvir", "dana", "noam", "maya", "omer", "tamar", "eli"].map(
      name => domMod.memberTheme(name).bg
    )
  );
  assert.ok(distinctThemes.size >= 3, "assigns varied palettes across household members");

  // tasks.buildWeeklySchedule respects explicit weekStart while marking real today
  const explicitWeekSchedule = tasksMod.buildWeeklySchedule(
    [
      {
        id: 50,
        name: "סידור חדר",
        type: "ONETIME",
        taskDate: "2026-11-18",
        assigneeId: 10,
        completed: false
      }
    ],
    assignees,
    {
      today: "2026-11-19",
      weekStart: "2026-11-15",
      currentUserId: 10
    }
  );
  assert.equal(explicitWeekSchedule.weekDays[0].isoDate, "2026-11-15");
  assert.equal(explicitWeekSchedule.weekDays[4].isToday, true);
  assert.equal(explicitWeekSchedule.totalScheduled, 1);
  assert.equal(
    explicitWeekSchedule.rows.find(r => r.username === "dvir").cells[3][0].id,
    50
  );

  // Minimal DOM mock for dom.notify, stats.renderStats, renderWeeklySchedule, renderShopping, renderEvents
  class MockElement {
    constructor(tagName = "div") {
      this.tagName = tagName;
      this.children = [];
      this.dataset = {};
      this.style = {};
      this.className = "";
      this.textContent = "";
      this.hidden = false;
      this.disabled = false;
      this.value = "";
      this.attributes = {};
      this.listeners = {};
      this._popoverOpen = false;
      this.showPopoverCalls = 0;
      this.hidePopoverCalls = 0;
      this.classList = {
        add: (...names) => {
          const current = new Set(this.className.split(/\s+/).filter(Boolean));
          names.forEach(n => current.add(n));
          this.className = [...current].join(" ");
        },
        toggle: (name, force) => {
          const current = new Set(this.className.split(/\s+/).filter(Boolean));
          const shouldAdd = force === undefined ? !current.has(name) : Boolean(force);
          if (shouldAdd) current.add(name);
          else current.delete(name);
          this.className = [...current].join(" ");
          return shouldAdd;
        },
        contains: name => this.className.split(/\s+/).includes(name)
      };
    }

    append(...items) {
      this.children.push(...items);
    }

    replaceChildren(...items) {
      this.children = items;
    }

    setAttribute(name, value) {
      this.attributes[name] = String(value);
    }

    removeAttribute(name) {
      delete this.attributes[name];
    }

    addEventListener(name, fn) {
      this.listeners[name] = fn;
    }

    matches(selector) {
      return selector === ":popover-open" ? this._popoverOpen : false;
    }

    showPopover() {
      this.showPopoverCalls += 1;
      this._popoverOpen = true;
    }

    hidePopover() {
      this.hidePopoverCalls += 1;
      this._popoverOpen = false;
    }
  }

  const originalDocument = globalThis.document;
  const mockElements = new Map();
  globalThis.document = {
    querySelector(selector) {
      if (!mockElements.has(selector)) {
        mockElements.set(selector, new MockElement());
      }
      return mockElements.get(selector);
    },
    querySelectorAll() {
      return [];
    },
    createElement(tag) {
      return new MockElement(tag);
    }
  };

  try {
    // dom.notify uses Popover API when available
    const originalSetTimeout = globalThis.setTimeout;
    const originalClearTimeout = globalThis.clearTimeout;
    globalThis.setTimeout = () => 1;
    globalThis.clearTimeout = () => {};
    try {
      domMod.notify("הודעת בדיקה");
      const toast = mockElements.get("#toast");
      assert.equal(toast.showPopoverCalls, 1, "notify calls showPopover()");
      assert.equal(toast.textContent, "הודעת בדיקה");
      assert.equal(toast.hidden, false);
    } finally {
      globalThis.setTimeout = originalSetTimeout;
      globalThis.clearTimeout = originalClearTimeout;
    }

    // stats.renderStats counts "באחריותי" even when an unassigned open task exists (Finding #5)
    stateMod.state.view = "tasks";
    stateMod.state.user = user;
    stateMod.state.assignees = assignees;
    stateMod.state.tasks = [
      { id: 1, name: "שלי", type: "ONETIME", taskDate: "2026-11-19", assigneeId: 10, completed: false },
      { id: 2, name: "ללא אחראי", type: "WEEKLY", day: "SUNDAY", assigneeId: null, completed: false },
      { id: 3, name: "בוצעה", type: "ONETIME", taskDate: "2026-11-19", assigneeId: 10, completed: true }
    ];
    statsMod.renderStats(stateMod.state);
    assert.equal(mockElements.get("#statLabel2").textContent, "באחריותי");
    assert.equal(
      mockElements.get("#statValue2").textContent,
      "1",
      "counts current user's open tasks even when unassigned tasks exist"
    );

    // tasks.renderWeeklySchedule adds .is-empty-day to empty day cells
    stateMod.state.weeklyStats = { weekStart: "2026-11-15", weekEnd: "2026-11-21", members: [] };
    tasksMod.renderWeeklySchedule({});
    const scheduleRows = mockElements.get("#weeklyScheduleBody").children;
    assert.equal(scheduleRows.length, 3, "renders dana, dvir, and unassigned rows");
    const dvirScheduleCells = scheduleRows[1].children.slice(1);
    const emptyCells = dvirScheduleCells.filter(td => td.classList.contains("is-empty-day"));
    assert.ok(emptyCells.length >= 1, "marks empty schedule day cells with .is-empty-day");

    // shopping.renderShopping populates #shoppingGrid with .shopping-card elements
    stateMod.state.shopping = [
      { id: 101, productName: "חלב", quantity: 2, updatedAt: new Date().toISOString() },
      { id: 102, productName: "קפה", quantity: 1, updatedAt: "2020-01-01T00:00:00Z" }
    ];
    globalThis.document.querySelector("#searchInput").value = "";
    shoppingMod.renderShopping({ onReload: async () => {}, onShowEmpty: () => {} });
    const shoppingCards = mockElements.get("#shoppingGrid").children;
    assert.equal(shoppingCards.length, 2, "renders 2 shopping cards into #shoppingGrid");
    assert.ok(shoppingCards[0].classList.contains("shopping-card"));
    assert.ok(shoppingCards[1].classList.contains("is-stale"), "marks old shopping item stale");

    // events.renderEvents populates #eventsList with .event-card elements
    stateMod.state.events = [
      { id: 201, description: "ארוחת שישי", eventDate: "2026-11-20", invitedUserIds: [10, 20] },
      { id: 202, description: "פיקניק", eventDate: "2026-11-25", invitedUserIds: [] }
    ];
    eventsMod.renderEvents({ onReload: async () => {}, onShowEmpty: () => {} });
    const eventCards = mockElements.get("#eventsList").children;
    assert.equal(eventCards.length, 2, "renders 2 event cards into #eventsList");
    assert.ok(eventCards[0].classList.contains("event-card"));
    assert.ok(eventCards[1].classList.contains("event-card"));
  } finally {
    globalThis.document = originalDocument;
  }

  console.log("Frontend unit checks passed");
}

run().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
