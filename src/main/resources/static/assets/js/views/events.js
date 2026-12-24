import { api } from "../api.js";
import {
  formatEventCountdown,
  formatHebrewDateFromIso,
  formatShortMonthParts,
  israelToday
} from "../dates.js";
import {
  $,
  $$,
  actionButton,
  avatar,
  confirmAction,
  handleForm,
  notify,
  resetForm,
  textElement
} from "../dom.js";
import { state } from "../state.js";

const MAX_STACK_AVATARS = 5;

export function filterAndSortEvents(events, query = "") {
  const normalized = query.trim().toLowerCase();
  return events
    .filter(
      event =>
        !normalized ||
        String(event.description || "").toLowerCase().includes(normalized)
    )
    .sort(
      (a, b) =>
        String(a.eventDate || "").localeCompare(String(b.eventDate || "")) ||
        a.id - b.id
    );
}

export function resolveInviteeNames(
  invitedUserIds,
  assignees = state.assignees
) {
  if (!Array.isArray(invitedUserIds)) return [];
  return invitedUserIds.map(userId => {
    const member = assignees.find(person => person.id === userId);
    return member ? member.username : `משתמש ${userId}`;
  });
}

export function renderEvents({ onReload, onShowEmpty }) {
  const query = $("#searchInput").value;
  const events = filterAndSortEvents(state.events, query);
  const today = israelToday();

  const container = $("#eventsList");
  container.replaceChildren();

  events.forEach(event => {
    const isPast = Boolean(event.eventDate && event.eventDate < today);
    const isToday = event.eventDate === today;
    const card = textElement(
      "article",
      `event-card${isPast ? " event-past-row" : ""}${
        isToday ? " event-today-card" : ""
      }`,
      ""
    );

    const { day, month } = formatShortMonthParts(event.eventDate);
    const leaf = document.createElement("time");
    leaf.className = "event-date-leaf";
    if (event.eventDate) leaf.dateTime = event.eventDate;
    leaf.append(
      textElement("span", "event-leaf-day", day),
      textElement("span", "event-leaf-month", month)
    );

    const body = textElement("div", "event-card-body", "");
    const titleRow = textElement("div", "event-title-row", "");
    titleRow.append(textElement("h3", "event-title", event.description));

    const countdown = formatEventCountdown(event.eventDate, today);
    if (countdown) {
      titleRow.append(
        textElement(
          "span",
          `countdown-pill ${countdown.kind}`,
          countdown.label
        )
      );
    }

    const hebrewText = formatHebrewDateFromIso(event.eventDate);
    const dateLine = textElement(
      "p",
      "event-hebrew-date",
      hebrewText || "ללא תאריך עברי"
    );

    const inviteesWrap = textElement("div", "event-invitees-row", "");
    const names = resolveInviteeNames(event.invitedUserIds, state.assignees);
    if (names.length) {
      const stack = textElement("div", "avatar-stack", "");
      stack.setAttribute("aria-hidden", "true");
      names.slice(0, MAX_STACK_AVATARS).forEach(name => stack.append(avatar(name)));
      if (names.length > MAX_STACK_AVATARS) {
        stack.append(
          textElement("span", "avatar-overflow", `+${names.length - MAX_STACK_AVATARS}`)
        );
      }
      inviteesWrap.append(
        stack,
        textElement("span", "event-invitee-names", names.join(", "))
      );
    } else {
      inviteesWrap.append(textElement("span", "muted", "אין מוזמנים"));
    }

    body.append(titleRow, dateLine, inviteesWrap);

    const actions = textElement("div", "row-actions event-card-actions", "");
    actions.append(
      actionButton("edit", `עריכת האירוע ${event.description}`, () =>
        openEvent(event)
      ),
      actionButton(
        "trash",
        `מחיקת האירוע ${event.description}`,
        () =>
          confirmAction(
            "למחוק את האירוע?",
            `האירוע ״${event.description}״ יוסר מהלוח המשפחתי.`,
            async () => {
              await api(`/events/${event.id}`, "DELETE");
              notify("האירוע נמחק.");
            }
          ),
        true
      )
    );

    card.append(leaf, body, actions);
    container.append(card);
  });

  $("#boardCount").textContent =
    `${events.length} אירועים מוצגים · ${state.events.length} בסך הכול`;
  onShowEmpty(events.length, Boolean(query.trim()));
}

export function openEvent(event) {
  const form = $("#eventForm");
  resetForm(form);

  form.elements.namedItem("id").value = event?.id || "";
  $("#eventDialogTitle").textContent = event ? "עריכת אירוע" : "אירוע חדש";
  $("#eventDescription").value = event?.description || "";
  $("#eventDate").value = event?.eventDate || israelToday();

  const invitedIds = Array.isArray(event?.invitedUserIds)
    ? event.invitedUserIds
    : [];
  const invitees = $("#eventInvitees");
  invitees.replaceChildren();

  state.assignees.forEach(member => {
    const label = document.createElement("label");
    label.className = "invitee-option";

    const checkbox = document.createElement("input");
    checkbox.type = "checkbox";
    checkbox.name = "invitedUserIds";
    checkbox.value = member.id;
    checkbox.checked = invitedIds.includes(member.id);

    label.append(checkbox, textElement("span", "", member.username));
    invitees.append(label);
  });

  $("#eventDialog").showModal();
  $("#eventDescription").focus();
}

export function initEvents({ onReload }) {
  $("#selectAllInvitees")?.addEventListener("click", () => {
    $$('#eventInvitees input[name="invitedUserIds"]').forEach(box => {
      box.checked = true;
    });
  });

  $("#clearAllInvitees")?.addEventListener("click", () => {
    $$('#eventInvitees input[name="invitedUserIds"]').forEach(box => {
      box.checked = false;
    });
  });

  handleForm($("#eventForm"), async form => {
    const id = form.elements.namedItem("id").value;
    const invitedUserIds = $$(
      'input[name="invitedUserIds"]:checked',
      form
    ).map(checkbox => Number(checkbox.value));

    const body = {
      description: $("#eventDescription").value.trim(),
      eventDate: $("#eventDate").value,
      invitedUserIds
    };

    if (!body.description) {
      throw new Error("צריך למלא תיאור לאירוע.");
    }
    if (!body.eventDate) {
      throw new Error("צריך לבחור תאריך לאירוע.");
    }

    await api(id ? `/events/${id}` : "/events", id ? "PUT" : "POST", body);
    $("#eventDialog").close();
    notify(id ? "האירוע עודכן." : "האירוע נוסף ללוח.");
    await onReload();
  });
}
